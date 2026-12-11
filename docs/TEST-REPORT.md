# 测试报告

> 项目：校园活动预约与电子票核销平台（Spring Cloud Alibaba 微服务）
> 测试日期：2026-10-27
> 结论：**代码可编译、可打包；115 个自动化测试全部通过；已在 Windows 上以绿色版中间件完成运行期全链路联调（Nacos / Redis / Seata / RabbitMQ / Sentinel / MySQL），核心链路与异常回滚均验证通过；微信小程序 10 个页面已用微信开发者工具 + miniprogram-automator 完成 UI 走查，真实微信 code2Session 已用 AppID/Secret 验证通过。**

---

## 一、测试环境

| 项 | 实际值 | 说明 |
|---|---|---|
| 操作系统 | Windows 11（10.0.22631） | 开发机 |
| JDK | OpenJDK 17.0.2 | `java -version` |
| Maven | 3.9.11 | `mvn -v` |
| MySQL | **8.0.42** | 本机 MySQL80 服务，3306 |
| Redis | **5.0.14.1（Windows 绿色版）** | 监听 6379；放在 `C:\redis`（路径含 `\u` 会触发 Lettuce INFO 解析异常） |
| Nacos | **2.2.3 standalone** | 8848 / 9848，嵌入式存储 |
| Seata Server | **1.7.0 file 模式** | 8091 / 7091 |
| RabbitMQ | **3.12.12 + Erlang 26.2.5.2** | 5672 / 15672，已启用 `rabbitmq_delayed_message_exchange` 3.12.0 与 management |
| Sentinel Dashboard | **1.8.6** | 8858 |
| JMeter | **5.6.3（绿色版）** | 压测计划与报告见 `docs/loadtest/` |
| Docker | 未安装 | 因此使用绿色版中间件，部署方式见 `docs/RUNTIME-ENV.md` |
| 微信开发者工具 | 已安装 2.02，已扫码登录 | 当前版本不接受 `touristappid`，本次用登录账号下的有效 AppID 打开项目完成 UI 走查 |

> 运行环境目录：`C:\Users\ASUS\Desktop\项目000\env`（下载包、Redis/Nacos/Seata/RabbitMQ/Erlang、日志）。
> 服务日志：`env\logs\apps\*.log`；Seata 日志：`C:\Users\ASUS\logs\seata\seata-server.8091.all.log`。

---

## 二、测试策略

| 层级 | 目的 | 手段 | 状态 |
|---|---|---|---|
| L1 单元测试 | 业务规则、状态机、鉴权、工具类 | JUnit 5 + Mockito + AssertJ | ✅ 95 个 |
| L2 数据库集成测试 | 建库脚本、索引、条件更新、真实 Mapper | JDBC + `@SpringBootTest` + 真实 MySQL | ✅ 20 个 |
| L3 运行期联调 | 网关 → 服务 → 服务 → DB / 中间件 | 6 个服务 + Nacos/Redis/Seata/RabbitMQ/Sentinel | ✅ 25 项检查 |
| L4 端到端演示 | 小程序 → 网关 → 全链路 | 微信开发者工具 + miniprogram-automator | ✅ 10 个页面 |

自动化测试代码位于各模块 `src/test/java`；运行期证据见 `docs/evidence/` 与本文第五节。

---

## 三、自动化测试结果

### 3.1 命令与结果

```bash
# 1) 编译打包（7 个可执行 jar）
mvn clean package -DskipTests          # BUILD SUCCESS

# 2) 离线单元测试（不需要任何中间件）
mvn test                               # 95 个执行，20 个 MySQL 用例跳过

# 3) 追加 MySQL 集成测试（需要本机 MySQL 8.0）
mvn test -Dmysql.it=true               # 115 tests, 0 failures, 0 errors
```

### 3.2 用例分布

| 模块 | 测试类 | 用例数 | 结果 |
|---|---|---:|---|
| common | `JwtUtilTest` | 6 | ✅ |
| common | `HeaderAuthenticationFilterTest` | 4 | ✅ |
| common | `ResultTest` | 2 | ✅ |
| common | `RoleEnumTest` | 2 | ✅ |
| gateway | `IdentityRelayFilterTest` | 4 | ✅ |
| gateway | `JwtServerAuthenticationConverterTest` | 4 | ✅ |
| user-service | `UserServiceTest` | 11 | ✅ |
| user-service | `UserLoginMySqlTest`（MySQL） | 6 | ✅ |
| activity-service | `ActivityServiceTest` | 13 | ✅ |
| activity-service | `StockRedisServiceTest` | 7 | ✅ |
| credit-service | `CreditServiceTest` | 8 | ✅ |
| credit-service | `CreditServiceMySqlTest`（MySQL） | 5 | ✅ |
| order-service | `OrderTxServiceTest` | 14 | ✅ |
| order-service | `OrderServiceTest` | 11 | ✅ |
| order-service | `TicketCodeUtilTest` | 7 | ✅ |
| order-service | `QrCodeUtilTest` | 2 | ✅ |
| order-service | `DatabaseAcceptanceMySqlTest`（MySQL） | 9 | ✅ |
| **合计** | **17 个测试类** | **115** | **0 失败** |

### 3.3 关键验证点

| 验证点 | 对应用例 | 结论 |
|---|---|---|
| JWT 签发/解析闭环、篡改与过期拒绝 | `JwtUtilTest` | ✅ |
| 网关删除伪造身份头并正确写入 JWT 身份 | `IdentityRelayFilterTest` | ✅ |
| 服务内 `ROLE_` 前缀与方法级鉴权 | `HeaderAuthenticationFilterTest`、`UserLoginMySqlTest` | ✅ 401/403 语义正确 |
| 报名三分支调用顺序、失败上抛触发回滚 | `OrderTxServiceTest` | ✅ |
| 重复报名 / 已爽约 / 低诚信分 / 名额已满 | `OrderServiceTest` | ✅ 4002/4006/3001/2006 |
| 取消截止 2 小时、非本人、非待核销状态 | `OrderTxServiceTest` | ✅ 4004/4005/4003 |
| 核销并发幂等、重复扫码、活动结束 | `OrderTxServiceTest` | ✅ 4008/2003 |
| 票码 HMAC 防篡改、唯一性、二维码 PNG | `TicketCodeUtilTest`、`QrCodeUtilTest` | ✅ |
| 积分扣减/返还/扣罚、封顶 200、下限 0、流水一致 | `CreditServiceTest`、`CreditServiceMySqlTest` | ✅ |
| Redis 不可用时报名降级放行（DB 兜底） | `StockRedisServiceTest`、`OrderServiceTest` | ✅ |
| 活动审核发布同步名额、详情缓存失效 | `ActivityServiceTest` | ✅ |
| 建库脚本、utf8mb4、唯一索引、undo_log | `DatabaseAcceptanceMySqlTest` | ✅ |
| 条件更新防超卖、状态机天然幂等 | `DatabaseAcceptanceMySqlTest` | ✅ |

---

## 四、MySQL 集成测试明细

### 4.1 建库脚本验收（`DatabaseAcceptanceMySqlTest`）

执行 `sql/00-databases.sql` ~ `sql/04-campus-credit.sql`，在真实 MySQL 8.0.42 上验证：

| # | 用例 | 预期 | 结果 |
|---|---|---|---|
| 1 | 4 个库、8 张业务表、3 张 undo_log | 全部存在 | ✅ |
| 2 | 表字符集 | 均为 `utf8mb4` | ✅ |
| 3 | 关键唯一索引 | `uk_username`、`uk_activity_user`、`uk_ticket_code`、`ux_undo_log` | ✅ |
| 4 | 防超卖 | `remaining=1` 时条件更新第 1 次成功、第 2 次影响 0 行 | ✅ |
| 5 | 名额回补封顶 | `remaining=capacity` 时回补影响 0 行 | ✅ |
| 6 | 重复报名 | 同一 `(activity_id,user_id)` 第二次插入抛唯一键冲突 | ✅ |
| 7 | 票码唯一 | 复用同一 `ticket_code` 抛唯一键冲突 | ✅ |
| 8 | 状态机幂等 | `WHERE status='PENDING_CHECKIN'` 的核销只有第一次生效 | ✅ |
| 9 | 积分上下限 | 爽约扣到 0 为止、返还封顶 200 | ✅ |

### 4.2 登录与鉴权链路（`UserLoginMySqlTest`）

启动真实 Spring Boot 应用上下文（随机端口、关闭 Nacos 注册），使用真实 MySQL 与演示账号初始化器：

| # | 用例 | 预期 | 结果 |
|---|---|---|---|
| 1 | `student/123456` 登录 | `code=0`，JWT 可解析，有效期 604800s | ✅ |
| 2 | 密码错误 | `code=1002` | ✅ |
| 3 | 网关身份头 → `/api/user/me` | 返回当前用户，角色包含 VIEWER | ✅ |
| 4 | 无身份头访问 `/api/user/me` | HTTP 403 | ✅ |
| 5 | 学生访问管理员接口 | HTTP 403 | ✅ |
| 6 | 管理员访问管理员接口 | HTTP 200，`code=0` | ✅ |
| 7 | `admin` 多角色 | VIEWER + ADMIN + ORGANIZER + CHECKER | ✅ |

### 4.3 积分服务真实 Mapper（`CreditServiceMySqlTest`）

| # | 用例 | 预期 | 结果 |
|---|---|---|---|
| 1 | 首次扣分自动开户 | 100→95；INIT + ENROLL 两条流水；余额=95 | ✅ |
| 2 | 余额不足 | 抛 3001；余额仍为 4；无扣分流水 | ✅ |
| 3 | 返还封顶 | 199+5 → 200；流水记录实际 +1 | ✅ |
| 4 | 爽约下限 | 3-10 → 0；流水记录实际 -3 | ✅ |
| 5 | 等级实时计算 | 59 → LIMITED；100 → EXCELLENT | ✅ |

---

## 五、运行期联调结果（25 项检查）

启动顺序：MySQL → Redis → Nacos → Seata → RabbitMQ → Sentinel → user → activity → credit → order → gateway → admin。

### 5.1 基础设施与服务发现

| # | 检查项 | 实际结果 |
|---|---|---|
| 1 | 端口 | 3306 / 6379 / 8848 / 8091 / 5672 / 15672 / 8858 / 8080–8084 / 8090 全部监听 |
| 2 | Nacos 服务列表 | `gateway`、`user-service`、`activity-service`、`credit-service`、`order-service` 共 5 个 |
| 3 | 健康检查 | 6 个服务 `/actuator/health` 全部 `UP`（DB / Redis / Rabbit / Nacos / Sentinel 均 UP） |
| 4 | Spring Boot Admin | `http://127.0.0.1:8090/instances` 返回 5 个实例 |
| 5 | Druid / Sentinel 控制台 | `http://127.0.0.1:8082/druid/`、`http://127.0.0.1:8858` 均 200 |

### 5.2 核心业务链路

| # | 场景 | 操作 | 实际结果 |
|---|---|---|---|
| 6 | 登录 / 个人信息 | `POST /api/user/login/account` → `GET /api/user/me` | `code=0`，token 248 字符，昵称/角色正确 |
| 7 | 活动列表 | `GET /api/activity/list` | 4 条演示活动，公开访问无需 token |
| 8 | 报名 | student 报名 activity 1 | `code=0`，订单 1，票码 `CT...`，积分 100→95，名额 200→199 |
| 9 | 重复报名 | 再次报名 activity 1 | `code=4002` 请勿重复报名 |
| 10 | 取消报名 | 报名 activity 2 → 取消 | 积分 95→90→95；Redis 50→49→50；数据库名额同步回补 |
| 11 | 核销 | checker 扫票 → 再扫一次 | 第一次 `code=0`、状态「已核销」、积分 95→100；第二次 `code=4008` |
| 12 | 电子票二维码 | `GET /api/order/{id}/ticket/qrcode` | 返回 `data:image/png;base64,...`，PNG 可解码 |
| 13 | Seata 回滚 | 新用户积分压到 4，报名 activity 2 | `code=3001`；订单数 0；名额仍 50；Redis 仍 50；Seata 日志 `GlobalRollbackResponse` / `Rollback branch transaction successfully` |
| 14 | 强制爽约 | admin `POST /api/order/noshow/judge?activityId=1&force=true` | 仅 `PENDING_CHECKIN` 订单 → `NO_SHOW`；已核销订单不变；积分再 -5 |
| 15 | MQ 爽约 | 向延迟交换机发 `NO_SHOW`（1.5s） | 消费端调用判定，订单 5 → `NO_SHOW`，积分 85→80 |
| 16 | 并发报名 | 同一用户 10 个并发请求 | 1 个成功、9 个 `5001 报名处理中`；数据库仅 1 条订单；库存只减 1 |
| 17 | Redis 宕机降级 | 停 Redis 后报名 activity 1 | 报名仍成功（`code=0`），DB 名额 199→198，订单 1 条；重启 Redis 后恢复 `UP` |
| 18 | 延迟消息 | 向延迟交换机发 `REMIND`（3s） | 3 秒后消费端日志 `收到延迟消息: type=REMIND` + 签到提醒 |
| 19 | 死信队列 | 向延迟交换机发非 JSON 消息 | 消费重试 3 次后进入 `campus.order.dlq`，队列消息数 1 |
| 20 | Sentinel 热点限流 | 200 并发请求 activity 详情 | 198 成功、2 个 `code=5001`，证明 `activityId` 参数限流生效 |
| 21 | 主办方发布 → 审核 | organizer 创建并提交，admin 审核通过 | 活动 id=5，Redis 名额同步为 30；student 报名成功，名额 29 |

### 5.3 用户与权限

| # | 场景 | 实际结果 |
|---|---|---|
| 22 | 未登录访问 `/api/order/my` | HTTP 401，空响应体由网关 EntryPoint 返回 |
| 23 | 学生访问 `/api/user/certify/list` | HTTP 403 + `code=403` |
| 24 | 管理员访问同上 | HTTP 200 + `code=0` |
| 25 | 实名认证 | 提交 → 待审核 → 管理员通过 → `certStatus=2` |

> 运行期证据：`docs/evidence/` 下保存了 Nacos 服务列表、健康检查、Seata 回滚日志、RabbitMQ 插件/队列、Sentinel 限流结果等摘录。

### 5.4 性能压测（JMeter 5.6.3）

压测计划：`docs/loadtest/campus-load-test.jmx`；完整数据与 HTML 报告：`docs/loadtest/summary.md`、`docs/loadtest/results.jtl`（HTML 报告可按 summary 中的 JMeter 命令本地生成）。

| 请求 | 样本 | 失败 | 平均 | P95 | P99 | 吞吐 |
|---|---:|---:|---:|---:|---:|---:|
| 活动详情直连 8082（20×5） | 100 | 0 | 3.8ms | 6ms | 9ms | 54.4 req/s |
| 微信 mock 登录（压测） | 30 | 0 | 47.1ms | 75ms | 104ms | 10.2 req/s |
| 报名（30 并发同一活动） | 30 | 2 | 6231.9ms | 7536ms | 7766ms | 3.5 req/s |
| 活动详情经网关（100 并发） | 100 | 0 | 38.5ms | 83ms | 105ms | 202.4 req/s |

结论：

- **读路径稳定**：详情直连 P95 6ms；经网关 100 并发 P95 83ms、0 失败。
- **登录可接受**：30 并发平均 47ms。
- **报名写路径是瓶颈**：30 个不同用户并发报名同一热门活动，28 成功、2 失败；失败日志为 Seata `Global lock wait timeout`。原因是所有报名都要更新同一条 `activity` 行，Seata 全局锁把并发串行化，吞吐仅 3.5 req/s、P95 7.5s。
- 这是**热点行 + 全局事务**的容量问题，不是业务逻辑错误；改进方向：调大 Seata 锁重试、按活动分片名额行、Redis 预扣 + 异步落库、报名队列削峰。

### 5.5 小程序 UI 验证

工具链：微信开发者工具 2.02 + `miniprogram-automator` 0.13；通过 CLI 打开 `miniprogram/`，用自动化脚本完成登录、切页、输入、点击与截图。

| 页面 / 场景 | 验证内容 | 结果 |
|---|---|---|
| 登录 | 账号登录 student / checker、微信一键登录（真实 `wx.login` + `code2Session`） | ✅ |
| 活动列表 | 4 条演示活动、分类筛选、下拉刷新、跳详情 | ✅ |
| 活动详情 | 时间/地点/剩余名额/报名须知、立即报名按钮 | ✅ |
| 我的票夹 | 待核销列表、状态标签、查看票据 | ✅ |
| 电子票 | 服务端二维码渲染、票号/时间/地点/订单号、取消入口 | ✅ |
| 检票核销 | 输入票号核销成功、返还 5 分、显示核销时间 | ✅ |
| 重复核销 | 第二次核销显示「核销失败 / 票据已核销」 | ✅ |
| 诚信分 | 100 分、优秀、积分规则、+100/-5/+5 流水 | ✅ |
| 主办方发布 | 登录 organizer 进入发布页，表单字段完整 | ✅ |
| 活动审核 | admin 登录 → 活动审核，查看待审核列表、通过/驳回 | ✅ |
| 我的 | 角色标签、票夹/诚信分/实名认证/检票等菜单 | ✅ |

关键截图：

![活动列表](evidence/miniprogram-index.png)

![我的票夹](evidence/miniprogram-orders.png)

![电子票二维码](evidence/miniprogram-ticket.png)

![核销成功](evidence/miniprogram-verify.png)

![真实微信一键登录](evidence/miniprogram-wechat-login.png)

> 「微信一键登录」已走通前端 `wx.login` → 后端 `/api/user/login/wx` → 微信 `jscode2session` → `sys_user.open_id` 落库；真实登录用户 `open_id` 以 `oMPIVx...` 开头，不再是 `mock_` 前缀。
> `WX_APPID` / `WX_SECRET` 通过启动进程的环境变量注入，不写入仓库；DevTools 项目配置使用同一 AppID，真实登录换码成功后 `sys_user.open_id` 以 `oMPIVx...` 开头。

---

## 六、测试中发现并修复的缺陷

| 编号 | 级别 | 现象 | 根因 | 修复 | 回归 |
|---|---|---|---|---|---|
| D-01 | **严重** | 网关转发丢失身份头，下游全部 403 | `headers(remove)` 回调在 `header(set)` 之后执行 | 删除+写入合并到同一 headers 回调 | 单元 + 运行期登录/报名 |
| D-02 | **严重** | 反复取消后「数据库有名额却提示已满」 | 取消只回补数据库名额，未回补 Redis | `restoreStock` 同步回补 Redis | 运行期取消 50→49→50 |
| D-03 | 中 | 方法级鉴权异常被吞成 200/9999 | 兜底 `@ExceptionHandler(Exception)` 先命中 | 增加 403/401 专用处理器 | 运行期 403 |
| D-04 | 中 | 积分流水与余额不一致 | 流水记录请求值而非实际增减 | 记录实际差额 | 单元 + MySQL 集成 |
| D-05 | 低 | 报名后详情页 60s 内仍显示旧名额 | 扣/回补名额未失效详情缓存 | 主动删除详情缓存 | 单元 |
| D-06 | 低 | 分页响应 size 与查询条数不一致 | 查询用归一化值、返回用原值 | 统一归一化 | 单元 |
| D-07 | 低 | 时间快照为空时延迟消息 NPE | 未做空值判断 | 增加空值判断 | 代码审查 |
| D-08 | 中 | RabbitMQ 启动报 `no exchange 'campus.order.dlx.exchange'`，死信无法路由 | 只声明了 DLQ Binding，未声明 DLX 交换机 Bean | 增加 `DirectExchange` Bean | 运行期非 JSON 消息进入 DLQ |
| D-09 | 中 | 演示脚本要求「先报名两天前结束的活动」，实际返回 2003 | 活动已结束不允许报名 | 管理端爽约判定增加 `force` 参数（仍只更新待核销订单） | 运行期 force 判定成功 |
| D-10 | 中 | 配置真实微信后一键登录失败，前端停在登录页，后端返回 401 | 微信 `jscode2session` 返回 `text/plain`，`RestTemplate` 以 `Map` 接收时抛 `UnknownContentTypeException` | 改用 `String` 接收原始响应，再用 `ObjectMapper` 解析；异常日志不打印 URL，避免 secret 泄漏 | 真实 `wx.login` 换码成功，`open_id` 落库 |

---

## 七、未覆盖项

| # | 未覆盖内容 | 原因 | 风险 / 建议 |
|---|---|---|---|
| 1 | 真机/不同微信版本验证 | 只在微信开发者工具模拟器走查 | 建议用真机预览走一遍登录、报名、扫码 |
| 2 | Docker Compose 部署 | 本机未安装 Docker | 已用绿色版中间件替代验证；Docker 路径需再跑一次 |
| 3 | 网关 500 QPS 限流饱和 | 本地压测并发不足以在 1s 内超过 500 | 规则已装载；建议用 JMeter 多机压测 |
| 4 | Seata TC 宕机/HA、MQ 消息丢失 | 单机演示环境 | 生产需 `store.mode=db` + 集群 + 消息表补偿 |
| 5 | 生产级多机压测/容量 | 已完成单机 JMeter 基线 | 多活动分散流量、100/500 并发需独立压测机 |

---

## 八、运行期验收清单

| # | 检查项 | 通过标准 | 状态 |
|---|---|---|---|
| 1 | 中间件健康 | 6 个端口/控制台可用 | ✅ |
| 2 | 服务注册 | Nacos 5 个服务在线 | ✅ |
| 3 | 网关健康 | `{"status":"UP"}` | ✅ |
| 4 | 未登录拦截 | HTTP 401 | ✅ |
| 5 | 白名单 | 活动列表公开可访问 | ✅ |
| 6 | 登录 | 返回 token | ✅ |
| 7 | 报名 | `code=0`，票码非空 | ✅ |
| 8 | 积分联动 | 100 → 95 | ✅ |
| 9 | 取消返还 | 名额 +1、积分 +5 | ✅ |
| 10 | 核销 | 状态 `CHECKED_IN`、积分 +5 | ✅ |
| 11 | 重复核销 | `code=4008` | ✅ |
| 12 | Seata 回滚 | 订单不落库、名额不减 | ✅ |
| 13 | 延迟消息 | 队列/交换机存在，3s 消息可消费 | ✅ |
| 14 | 限流 | 热点参数超限返回 5001 | ✅ |
| 15 | 监控 | SBA 5 实例、Druid/Sentinel 可访问 | ✅ |
| 16 | 小程序 | 登录/列表/详情/票夹/电子票/核销/诚信分/发布 | ✅ |

---

## 九、结论

1. **可交付性**：`mvn clean package -Dmysql.it=true` 成功产出 7 个可执行 jar，115 个自动化测试 0 失败。
2. **业务闭环**：登录、活动浏览、报名、取消、核销、爽约、发布审核、实名认证均已在实际运行的服务上跑通。
3. **分布式能力**：Nacos 注册发现、Seata AT 回滚、Redis 预扣/锁/降级、RabbitMQ 延迟消息/死信、Sentinel 热点限流均已在运行期验证；其中 Seata 回滚与 Redis 降级有明确日志/数据证据。
4. **剩余风险**：真机验证、Docker Compose 部署、生产级多机压测与 Seata TC 高可用未覆盖；单机 JMeter 压测已定位到热门活动行锁瓶颈。上线前应补齐这些项。

