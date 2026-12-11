# 运行期联调证据（2026-10-27）

> 说明：以下结果来自 Windows 11 + JDK 17 + 绿色版中间件（Nacos 2.2.3 / Redis 5.0.14.1 / Seata 1.7.0 / RabbitMQ 3.12.12 + Erlang 26 / Sentinel 1.8.6）实际运行，不是单元测试推断。
> 联调完成后已重置数据库、Redis 与 MQ，保留干净的演示初始状态。

## 1. 基础设施

| 检查 | 结果 |
|---|---|
| Nacos 服务列表 | gateway / user-service / activity-service / credit-service / order-service（5 个） |
| 健康检查 | 8080–8084、8090 全部 UP；DB / Redis / Rabbit / Nacos / Sentinel 组件 UP |
| Spring Boot Admin | 5 个实例 |
| RabbitMQ 插件 | `rabbitmq_delayed_message_exchange` + `rabbitmq_management` 已启用 |
| RabbitMQ 交换机 | `campus.order.delay.exchange`（x-delayed-message）、`campus.order.dlx.exchange`（direct） |
| RabbitMQ 队列 | `campus.order.delay.queue`（1 个消费者）、`campus.order.dlq` |

## 2. 核心业务链路

| # | 操作 | 实际结果 |
|---|---|---|
| 1 | student 账号登录 | `code=0`，JWT 248 字符，角色 VIEWER |
| 2 | `GET /api/activity/list` | 4 条演示活动，公开接口无需 token |
| 3 | student 报名 activity 1 | `code=0`，订单 id=1，票码 `CT...`，积分 100→95，名额 200→199 |
| 4 | 重复报名 activity 1 | `code=4002` 请勿重复报名 |
| 5 | 报名 activity 2 后取消 | 积分 95→90→95；Redis 名额 50→49→50 |
| 6 | checker 核销订单 1 | 第一次 `code=0`，状态「已核销」，积分 95→100 |
| 7 | 再次核销同一票 | `code=4008` 票据已核销 |
| 8 | 获取电子票二维码 | `data:image/png;base64,iVBORw0K...`，PNG 可解码 |
| 9 | 新用户积分压到 4 后报名 activity 2 | `code=3001`；订单数 0；名额仍 50；Redis 仍 50 |
| 10 | admin 强制爽约 `force=true` | 仅 PENDING 订单 → NO_SHOW，已核销订单不变，积分再 -5 |
| 11 | 同一用户 10 并发报名 | 1 个成功 + 9 个 `5001 报名处理中`；数据库 1 条订单；库存仅 -1 |
| 12 | 停 Redis 后报名 activity 1 | 报名成功（DB 兜底），名额 199→198；重启 Redis 后健康恢复 |
| 13 | 发 3 秒延迟 REMIND 消息 | 3 秒后消费者日志 `收到延迟消息: type=REMIND` + 签到提醒 |
| 14 | 发非 JSON 消息到延迟交换机 | 重试 3 次后进入 `campus.order.dlq`（消息数 1） |
| 15 | 200 并发 GET activity 详情 | 196 成功、4 个 `code=5001`（热点参数限流生效） |
| 16 | organizer 创建 → submit → admin 审核 | 活动 id=5，Redis 名额同步 30；student 报名成功，名额 29 |
| 17 | 学生访问管理员接口 | HTTP 403 + `code=403`；管理员访问 200 |
| 18 | 实名认证提交 → 管理员审核 | `certStatus` 0→1→2 |

## 3. Seata 回滚证据

新用户初始 100 分，先扣到 4 分，再报名 activity 2（分支 1 订单、分支 2 名额已执行，分支 3 积分扣 5 失败）：

```text
enroll code=3001 扣减诚信积分失败：诚信积分不足，当前需要 5 分
SELECT COUNT(*) FROM enrollment_order WHERE user_id=5;  -> 0
SELECT remaining FROM activity WHERE id=2;              -> 50
redis-cli GET activity:stock:2                          -> 50
```

Seata Server 日志：

```text
GlobalBeginRequest{transactionName='campus-enroll-tx', timeout=60000}
GlobalRollbackRequest{xid='192.168.75.1:8091:9845505689243665'}
BranchRollbackResponse{... branchStatus=PhaseTwo_Rollbacked ...}
Rollback branch transaction successfully, xid = ... branchId = ...
Rollback global transaction successfully, xid = ...
GlobalRollbackResponse{globalStatus=Rollbacked, resultCode=Success}
```

## 4. Redis 降级与恢复

```text
stop redis
POST /api/order/enroll {"activityId":1} -> code=0 报名成功
SELECT remaining FROM activity WHERE id=1 -> 198
restart redis -> service health redis=UP
```

说明：Redis 不可用时 `tryLock` 跳过锁、`tryDeduct` 返回 -1，报名继续走数据库条件更新与唯一索引，符合设计降级策略。

## 5. MQ 延迟与死信

```text
publish x-delay=3000 REMIND -> 3 秒后消费者日志：
收到延迟消息: type=REMIND, orderId=1, activityId=1
【签到提醒】用户 4 报名的《...》即将开始

publish not-a-json -> 重试 3 次 -> campus.order.dlq messages=1
```

## 6. Sentinel 热点参数限流

```text
200 concurrent GET /api/activity/detail/1
ok(code=0): 196
limited(code=5001): 4
error: 0
```

## 7. 并发报名（分布式锁 + 唯一索引）

```text
10 concurrent POST /api/order/enroll (same user, activityId=2)
200 code=0   : 1
200 code=5001: 9  (报名处理中，请勿重复提交)
DB orders for user: 1
Redis stock: 50 -> 49
DB remaining: 50 -> 49
```

## 8. 截图/日志位置

- 服务日志：`C:\Users\ASUS\Desktop\项目000\env\logs\apps\*.log`
- Seata：`C:\Users\ASUS\logs\seata\seata-server.8091.all.log`
- RabbitMQ：`http://127.0.0.1:15672`（admin/admin123）
- Sentinel：`http://127.0.0.1:8858`（sentinel/sentinel）
- Nacos：`http://127.0.0.1:8848/nacos`（nacos/nacos）

## 小程序 UI 与性能压测

- 小程序 9 个页面 UI 走查：[ui-walkthrough.md](ui-walkthrough.md)
- JMeter 压测数据与分析：[../loadtest/summary.md](../loadtest/summary.md)


- 真实微信登录：[wechat-real-login.md](wechat-real-login.md)

