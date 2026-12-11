---
title: "校园活动预约与电子票核销平台"
subtitle: "——基于 Spring Cloud Alibaba 的微服务课程实践报告"
---

# 摘要

校园里的免费活动普遍存在「报名不来、代抢占位、名额浪费、现场排队」的问题。其根源不是缺少支付手段，而是缺少对「报名后是否履约」的约束。本项目设计并实现了一个校园活动预约与电子票核销平台：报名时扣除 5 分诚信保证金，现场扫码核销后原路返还；活动结束仍未核销则判定爽约，保证金不退并额外扣分；诚信分低于 60 分不能报名热门活动。

系统采用 Spring Cloud Alibaba 微服务架构，按业务边界拆分为网关、用户、活动、积分、订单 5 个服务，每个服务独占一个数据库。报名、取消、核销三条写链路都跨越 2～3 个数据库，使用 **Seata AT** 全局事务保证一致性；名额访问使用 **Redis Lua 预扣 + 数据库条件更新 + 唯一索引** 三层防线；爽约判定使用 **RabbitMQ 延迟消息 + 定时任务兜底**；热点接口使用 **Sentinel** 做参数级限流与熔断降级；认证采用 **Spring Security + JWT + 网关身份透传 + 方法级 RBAC**。前端为 10 个页面的微信小程序，后端配套 Docker Compose、接口文档、部署文档和演示脚本。

在 Windows 上以绿色版中间件（Nacos 2.2.3 / Redis 5.0.14.1 / Seata 1.7.0 / RabbitMQ 3.12.12 / Sentinel 1.8.6）完成了运行期联调：Nacos 5 个服务注册、Seata 全局回滚、Redis 预扣与宕机降级、RabbitMQ 延迟消息与死信、Sentinel 热点参数限流均验证通过。项目同时包含 **95 个单元测试**与 **20 个 MySQL 集成测试**，全部通过；联调与测试过程中共发现并修复 10 个缺陷，其中 2 个会导致「所有接口 403」「取消后无法再报名」的严重问题。JMeter 单机压测进一步定位到报名写路径的「同一热门活动行锁竞争」瓶颈。小程序 10 个页面已完成 DevTools UI 走查，真实微信 `code2Session` 已用 AppID/Secret 验证；生产级多机压测仍未执行，报告最后给出了后续验证建议。

**关键词：** 微服务；Spring Cloud Alibaba；Seata AT；Redis；RabbitMQ；诚信积分；电子票核销


# 第 1 章 绪论

## 1.1 项目背景

高校每年组织大量讲座、晚会、体育比赛、志愿服务等校园活动。与商业演出不同，这些活动绝大多数是**免费**的，名额由学校补贴。免费带来一个典型的三输局面：

- **报名不来**：200 个名额很快报满，实际到场可能只有 80 人，座位与物料大量浪费；
- **代抢占位**：一个人帮室友、同学一起报名，真正想参加的人抢不到；
- **名额浪费**：临时有事不取消，名额被锁死，主办方无法二次释放；
- **现场混乱**：纸质名单逐一核对，排队时间长，无法实时统计到场率。

现有教务系统或活动报名小程序通常只解决「收集名单」，没有解决「报名之后」的履约问题。本项目认为：**免费活动缺的不是支付，而是履约约束**。把商业场景中的「押金」抽象为「诚信积分」，把「验票入场」抽象为「扫码核销」，就可以用很低的成本显著提升到场率。

## 1.2 问题分析

将上述痛点拆解为可被系统解决的技术问题：

| 业务问题 | 技术问题 | 本项目对策 |
|---|---|---|
| 报名不来 | 缺少履约凭证与违约成本 | 报名扣 5 分诚信保证金，核销返还，爽约扣罚 |
| 代抢占位 | 缺少「一人一活动一票」约束 | 数据库唯一索引 `uk_activity_user` |
| 名额浪费 | 取消后名额不能释放 | 取消链路：改状态 → 名额 +1 → 积分 +5 |
| 超卖 | 高并发下「判断 + 扣减」不是原子操作 | Redis Lua 预扣 + 数据库条件更新 |
| 现场排队 | 纸质名单核对慢 | 电子票二维码 + 扫码核销 + 幂等状态机 |
| 统计困难 | 数据分散、无实时口径 | 主办方报名名单与签到率统计接口 |
| 跨库一致性 | 订单、名额、积分在 3 个库 | Seata AT 全局事务 + XID 透传 |

## 1.3 建设目标

1. **业务目标**：覆盖「发布活动 → 审核 → 报名 → 取消 → 核销 → 爽约判定」完整闭环，支持学生、主办方、检票员、管理员四类角色。
2. **技术目标**：完整落地 Spring Cloud Alibaba 技术栈，包括 Nacos 注册发现、OpenFeign、Gateway、Sentinel、Seata AT、RabbitMQ、Redis、MySQL、Docker。
3. **工程目标**：代码可编译、可打包、可测试；文档覆盖接口、部署、演示与答辩；在没有完整中间件环境时，仍能通过自动化测试证明核心逻辑正确。

## 1.4 主要工作

- 完成 7 个 Maven 模块（common / gateway / 4 个业务服务 / admin）、约 80 个 Java 类、10 个小程序页面的设计与实现；
- 设计 4 个独立数据库、8 张业务表、3 张 Seata `undo_log` 表；
- 实现报名、取消、核销三条 Seata AT 全局事务链路，以及 Redis 预扣、分布式锁、延迟消息、限流熔断等治理能力；
- 编写 17 个测试类、115 个测试用例，其中 20 个为真实 MySQL 集成测试；
- 使用微信开发者工具 + `miniprogram-automator` 完成 10 个页面 UI 走查；
- 使用 JMeter 完成单机压测：读路径 P95 6ms（直连）/83ms（网关），报名 30 并发 28 成功、P95 7.5s，定位到热点行锁瓶颈；
- 修复 10 个在静态审查、自动化测试与运行期联调中发现的缺陷；
- 输出接口文档、部署文档、演示脚本、测试报告与答辩材料。


# 第 2 章 需求分析

## 2.1 角色与权限

| 角色 | 说明 | 核心权限 |
|---|---|---|
| 学生观众 `VIEWER` | 所有登录用户的默认角色 | 浏览/搜索活动、报名、取消、出示电子票、查看诚信分与流水、实名认证 |
| 主办方 `ORGANIZER` | 社团、院系、校学生会 | 发布活动（草稿）→ 提交审核、下架活动、查看报名名单与签到统计 |
| 检票员 `CHECKER` | 活动现场工作人员 | 扫码/输入票号核销、重复核销拦截 |
| 管理员 `ADMIN` | 平台运营 | 活动审核、实名认证审核、角色授予、手动触发爽约判定 |

一个用户可以拥有多个角色，例如演示账号 `admin` 同时具备 `VIEWER + ADMIN + ORGANIZER + CHECKER`。角色存放在 `sys_user_role` 表，登录时写入 JWT，网关解析后通过请求头传给下游。

## 2.2 功能需求

| 模块 | 用例 | 说明 |
|---|---|---|
| 用户 | 账号登录 / 微信登录 | 支持 mock；已用真实 AppID/Secret 验证 `code2Session` |
| 用户 | 实名认证 | 学生提交姓名、学号、手机号，管理员审核 |
| 用户 | 角色授予 | 管理员为学生授予主办方/检票员角色 |
| 活动 | 活动列表 / 详情 / 分类 | 公开接口，支持关键字、分类、热门筛选 |
| 活动 | 发布 / 编辑 / 提交审核 / 下架 | 主办方只能操作自己发布的活动 |
| 活动 | 审核通过 / 驳回 | 通过后状态变为已发布，名额同步到 Redis |
| 报名 | 报名 | 校验活动状态、名额、诚信分门槛、重复报名 |
| 报名 | 取消 | 活动开始前 2 小时可取消，名额与积分返还 |
| 报名 | 我的票夹 / 订单详情 | 按状态筛选 |
| 票据 | 电子票二维码 | 后端生成 base64 PNG，前端直接展示 |
| 核销 | 扫码核销 | 检票员扫码，状态 `PENDING_CHECKIN → CHECKED_IN`，积分返还 |
| 核销 | 重复核销拦截 | 条件更新 + 状态判断，第二次扫码提示已核销 |
| 积分 | 我的诚信分 / 流水 / 规则 | 分值、等级、变动明细 |
| 统计 | 报名名单 / 签到率 | 主办方查看自己活动的数据 |
| 运维 | 爽约判定 | MQ 延迟消息为主，管理端可手动触发，定时任务兜底 |
| 运维 | 服务监控 | Spring Boot Admin、Druid、Actuator、Sentinel Dashboard |

## 2.3 核心业务规则

1. **初始诚信分 100**，账户上限 200，最低 0。
2. **报名扣 5 分**作为履约保证金；**核销返还 5 分**；**取消报名返还 5 分**。
3. **爽约**：活动结束后 1 小时仍未核销，状态改为 `NO_SHOW`，保证金不退，并额外扣 5 分，净损失 10 分。
4. **热门活动门槛**：`is_hot=1` 的活动要求诚信分不低于 `min_credit`（默认 60）。
5. **取消截止**：活动开始前 2 小时；超过截止时间返回 `4004`。
6. **重复报名**：同一用户同一活动只能有一条报名记录；取消后再次报名复用原记录（新票码）。
7. **名额**：数据库 `remaining > 0` 条件更新是最终防线；Redis 预扣用于快速失败。
8. **票据**：格式为 `CT + 10 位随机码 + 6 位 HMAC 签名`，共 18 位，签名防止手工伪造。

## 2.4 非功能需求

| 维度 | 要求 | 实现 |
|---|---|---|
| 性能 | 活动列表/详情可承受校园热点流量 | 详情 Cache-Aside 60s；Sentinel 热点参数限流 50 QPS |
| 一致性 | 报名跨 3 库强一致 | Seata AT，失败自动回滚 |
| 最终一致 | 爽约判定允许分钟级延迟 | RabbitMQ 延迟消息 + 每 10 分钟兜底扫描 |
| 可用性 | Redis / MQ 故障不阻断主链路 | 锁与预扣降级放行；MQ 发送失败只记日志 |
| 安全 | 身份不可伪造、权限最小化 | JWT 签名、网关清除伪造头、方法级 `@PreAuthorize` |
| 可维护性 | 统一响应、统一异常、统一日志 | `Result` / `GlobalExceptionHandler` / Logback |
| 可部署性 | 一条命令拉起中间件 | Docker Compose，含 MySQL 初始化脚本 |


# 第 3 章 系统设计

## 3.1 总体架构

![图 3-1 系统总体架构](assets/architecture.png){width=16cm}

系统分为五层：

1. **客户端层**：微信小程序，负责活动浏览、报名、票夹、二维码、核销、诚信分等交互。
2. **接入层**：Spring Cloud Gateway，统一路由、JWT 认证、身份透传、CORS、一级路径限流。
3. **业务层**：user / activity / credit / order 四个业务服务，按业务能力拆分。
4. **基础设施层**：Nacos、Sentinel、Seata TC、Redis、RabbitMQ。
5. **数据层**：4 个独立数据库，服务之间不跨库直连。

## 3.2 服务拆分与边界

| 服务 | 端口 | 数据 | 拆分理由 |
|---|---|---|---|
| gateway | 8080 | 无 | 认证与限流不应污染业务服务 |
| user-service | 8081 | `campus_user` | 身份与角色是所有服务的前置依赖 |
| activity-service | 8082 | `campus_activity` | 名额是最热的数据，需要独立缓存与限流 |
| credit-service | 8083 | `campus_credit` | 积分是高频写入 + 需要流水审计 |
| order-service | 8084 | `campus_order` | 报名/核销是事务发起方（TM） |
| admin-server | 8090 | 无 | Spring Boot Admin 监控聚合 |

**电子票为什么不单独建服务**：票是报名订单的凭证字段 `ticket_code`，独立成服务只会增加一个分布式事务分支，却没有独立的业务价值。

**积分为什么不放在 user-service**：积分的访问模式是「高频写 + 按用户查流水」，与用户资料「低频写 + 强读」完全不同；独立后可以单独限流、单独扩容，也正好构成 Seata 的第三个分支。

## 3.3 数据库设计

![图 3-2 数据库设计](assets/er.png){width=16cm}

| 库 | 表 | 关键字段 / 索引 |
|---|---|---|
| campus_user | `sys_user` | `uk_username`、`uk_open_id`、`cert_status` |
| campus_user | `sys_user_role` | `uk_user_role(user_id, role_code)` |
| campus_activity | `activity` | `remaining`、`capacity`、`is_hot`、`min_credit`、`idx_status_start` |
| campus_order | `enrollment_order` | `uk_activity_user`、`uk_ticket_code`、`idx_status_end` |
| campus_credit | `credit_account` | 主键 `user_id`、`score`（0～200） |
| campus_credit | `credit_log` | `user_id`、`change_amount`、`balance`、`biz_type` |
| 三个库 | `undo_log` | Seata AT 回滚日志，`ux_undo_log(xid, branch_id)` |

设计要点：

- **按服务拆库**：服务之间不跨库 JOIN，跨库关联只用于业务查询与对账，不建物理外键；
- **活动快照**：报名表保存活动标题、时间、地点快照，活动改期不影响已发出的电子票；
- **逻辑删除**：报名记录是凭证，不物理删除；MyBatis-Plus 自动拼接 `deleted = 0`；
- **唯一索引兜底**：即使 Redis 锁失效，数据库仍能保证「一人一活动一票」；
- **状态机**：所有状态流转都写成 `UPDATE ... WHERE status = 原状态`，天然幂等、天然防并发。

## 3.4 核心流程设计

![图 3-3 报名链路时序图](assets/enroll-sequence.png){width=16cm}

**报名链路（三分支）**：

```
@GlobalTransactional  campus-enroll-tx
├─ 分支 1  order-service     INSERT enrollment_order
├─ 分支 2  activity-service  UPDATE activity SET remaining=remaining-1
│                            WHERE id=? AND remaining>0
└─ 分支 3  credit-service    UPDATE credit_account SET score=score-5
                             WHERE user_id=? AND score>=5
任一步失败 → Seata 依据 undo_log 反向补偿前序分支
```

**取消链路**：`PENDING_CHECKIN → CANCELLED` → 名额 +1 → 积分 +5。
**核销链路**：`PENDING_CHECKIN → CHECKED_IN` → 记录 `checked_at/checkin_by` → 积分 +5。
**爽约链路**：活动结束后 1 小时，MQ 延迟消息触发 `PENDING_CHECKIN → NO_SHOW`，不再回补名额，扣罚 5 分。

**为什么爽约不走 Seata**：爽约是活动结束后的补偿动作，只涉及订单与积分，允许重试与最终一致，用 MQ + 本地事务即可；这也体现了「知道什么时候不该用分布式事务」。

## 3.5 接口设计

- 统一前缀：网关 `/api/**`；服务间内部接口 `/inner/**`，网关不路由。
- 统一响应：

```json
{
  "code": 0,
  "message": "成功",
  "data": {},
  "timestamp": 1761540000000
}
```

- `code=0` 表示成功；业务失败通过 `code` 区分（如 2006 名额已满、3001 积分不足、4002 重复报名）。
- HTTP 状态码：业务异常仍返回 200；网关未认证返回 401；服务内权限不足返回 403。
- `Long` 序列化为字符串，避免 JavaScript 大整数精度丢失。
- 完整接口清单见 `docs/API.md`。

## 3.6 技术选型

| 技术 | 版本 | 选型理由 |
|---|---|---|
| Spring Boot | 2.7.18 | 与 Spring Cloud Alibaba 2021.0.5.0 兼容，生态成熟 |
| Spring Cloud Alibaba | 2021.0.5.0 | 课程要求；Nacos/Sentinel/Seata 一体化 |
| MyBatis-Plus | 3.5.5 | 分页、逻辑删除、自动填充，减少样板代码 |
| Druid | 1.2.20 | 连接池 + SQL 监控 |
| Seata | 1.7.0 | AT 模式对业务侵入最小，适合短事务 |
| Redis | 6.2+ | Lua 原子预扣、分布式锁、缓存 |
| RabbitMQ | 3.12 | 延迟消息插件，语义比「TTL + 死信」直观 |
| JWT | jjwt 0.11.5 | 无状态认证，网关统一校验 |
| ZXing | 3.5.2 | 服务端生成电子票二维码 |


# 第 4 章 关键技术与实现

## 4.1 认证与鉴权

系统采用「网关认证 + 服务授权」两层模型：

1. 用户在 user-service 登录，签发 HS256 JWT，载荷包含 `userId / username / nickname / roles`；
2. 网关的 `SecurityWebFilterChain` 校验 JWT，解析出 `LoginUser`；
3. `IdentityRelayFilter` **先删除客户端可能伪造的 `X-User-Id` / `X-User-Roles`，再写入 JWT 中的真实身份**；
4. 业务服务的 `HeaderAuthenticationFilter` 把请求头还原为 Spring Security `Authentication`，权限加 `ROLE_` 前缀；
5. Controller 用 `@PreAuthorize("hasRole('ADMIN')")` 做方法级鉴权。

这里有一个容易踩的坑：`ServerHttpRequest.Builder.headers(Consumer)` 的回调是在 `build()` 时统一执行的，如果先 `headers(remove)` 再 `header(set)`，最终 `remove` 会覆盖刚写入的身份头。项目把「删除 + 写入」合并进同一个回调，并加了回归测试。

## 4.2 Seata AT 全局事务

order-service 作为 TM，通过 `@GlobalTransactional` 发起全局事务；activity / credit 作为 RM 参与。

- **XID 透传**：order 的 Feign 拦截器把 `RootContext.getXID()` 写入请求头 `TX_XID`；下游 `XidFilter` 绑定到 `RootContext`，之后的 SQL 才会被 DataSourceProxy 拦截并注册为分支事务；
- **一阶段**：RM 拦截业务 SQL，记录 before/after image 到 `undo_log`，申请全局锁，提交本地事务；
- **二阶段**：TM 通知提交则异步删除 `undo_log`；通知回滚则按 before image 生成补偿 SQL，并做脏写校验；
- **失败传播**：Feign 的 fallback 不能返回「默认成功」，否则全局事务会误提交；项目用 `RemoteResults.unwrap()` 把失败的 `Result` 转成 `BizException`，确保 `@GlobalTransactional` 能感知并回滚。

## 4.3 防超卖与防重复

| 层 | 手段 | 作用 |
|---|---|---|
| 1 | Redis + Lua 预扣 | 判断与扣减原子完成，在开启全局事务前快速失败 |
| 2 | 数据库条件更新 `remaining > 0` | 最终防线，Redis 失效也不会超卖 |
| 3 | 唯一索引 `uk_activity_user` | 同一人同一活动只能有一条记录 |

Redis 预扣的 Lua 脚本约定：返回 `-1` 表示缓存未初始化（放行给数据库），`0` 表示名额不足，`>0` 表示扣减后的剩余名额。Redis 宕机时，`tryDeduct` 返回 `-1`，报名继续走数据库；锁获取失败也直接放行，由唯一索引兜底。

**取消报名必须同时回补数据库与 Redis**。项目早期只回补了数据库，反复「报名→取消」会把 Redis 缓存耗到 0，出现「数据库有名额但报名提示已满」的 bug，已在 `InnerActivityController.restoreStock` 中修复。

## 4.4 缓存与一致性

- 活动详情使用 Cache-Aside：读缓存 → 未命中查库 → 回写 60s；
- 活动审核通过时把 `remaining` 同步到 Redis，作为预扣初始值；
- 扣减/回补名额、下架、编辑、审核后主动删除详情缓存，避免详情页在 TTL 内显示旧名额；
- 缓存读写与失效都包在 try/catch 中，Redis 故障不影响主流程。

## 4.5 消息与最终一致

| 场景 | 机制 |
|---|---|
| 活动开始前 30 分钟提醒 | RabbitMQ 延迟消息（`x-delayed-message` + `x-delay`） |
| 活动结束后 1 小时爽约判定 | 延迟消息 + 单订单判定 |
| 消息丢失 / 未装插件 | `@Scheduled` 每 10 分钟扫描已结束活动 |
| 消费失败 | 死信队列 `campus.order.dlq` + 监听重试 3 次 |

延迟交换机声明失败不会导致服务启动失败（`RabbitAdmin#setIgnoreDeclarationExceptions(true)`），此时由定时任务兜底，功能不缺失。

## 4.6 限流与熔断

| 位置 | 规则 | 效果 |
|---|---|---|
| 网关 | 按一级路径 QPS：activity 500、order 300、user 300、credit 300 | 超限 HTTP 429 |
| 活动详情 | 热点参数限流，参数 `activityId`，50 QPS | 单个热门活动被刷不影响其他活动 |
| 报名接口 | QPS 100 + 慢调用比例熔断（RT>2s 且比例>50%，熔断 10s） | 保护下游 |
| Feign | `fallbackFactory` 返回带错误码的 `Result` | 降级不误提交事务 |

规则在启动时用代码装载，答辩环境不依赖 Dashboard 也能生效。

## 4.7 电子票

- 票码：`CT + 10 位随机码 + 6 位 HMAC-SHA256 签名`，随机码去掉易混淆的 `I/O/0/1`；
- 二维码：ZXing 生成 PNG，Base64 编码为 data URI，小程序 `image` 组件直接渲染；
- 核销：先校验 HMAC，再查库；`UPDATE ... WHERE status='PENDING_CHECKIN'` 保证并发扫码只有一次成功；
- 防伪边界：签名只用于拦截随手伪造，最终以数据库记录为准。

## 4.8 小程序端

10 个页面：登录、活动列表、活动详情、票夹、电子票二维码、诚信分、检票核销、活动审核、主办方发布、我的。请求封装统一附带 `Authorization: Bearer`，401 自动清理登录态并跳转登录页；`BASE_URL` 支持改成局域网 IP 做真机调试。


# 第 5 章 测试与验证

## 5.1 测试策略与环境

本次测试环境为 Windows 11 + JDK 17.0.2 + Maven 3.9.11 + **MySQL 8.0.42**。本机没有 Docker，也没有管理员权限，因此使用**绿色版中间件**完成运行期联调：

| 组件 | 版本 | 端口 |
|---|---|---|
| Nacos | 2.2.3 standalone | 8848 / 9848 |
| Redis | 5.0.14.1（Windows） | 6379 |
| Seata Server | 1.7.0（file 模式） | 8091 / 7091 |
| RabbitMQ | 3.12.12 + Erlang 26 | 5672 / 15672 |
| Sentinel Dashboard | 1.8.6 | 8858 |

测试分三层：

- **离线单元测试**：JUnit 5 + Mockito，不依赖任何中间件；
- **MySQL 集成测试**：真实 MySQL + 真实 Spring Boot 上下文，验证建库脚本、Mapper SQL、登录鉴权；
- **运行期联调**：6 个服务 + 5 个中间件，验证网关、注册发现、分布式事务、缓存、消息、限流与监控。

环境搭建与启动顺序见 `docs/RUNTIME-ENV.md`，运行期证据见 `docs/evidence/`。

## 5.2 测试结果

| 类别 | 数量 | 通过 | 失败 |
|---|---:|---:|---:|
| 离线单元测试 | 95 | 95 | 0 |
| MySQL 集成测试 | 20 | 20 | 0 |
| **自动化测试合计** | **115** | **115** | **0** |
| 运行期检查 | 25 | 25 | 0 |

运行期重点结果：

| 场景 | 实际结果 |
|---|---|
| Nacos 服务注册 | gateway / user / activity / credit / order 共 5 个 |
| 报名 | `code=0`，积分 100→95，名额 200→199，订单与票码落库 |
| 重复报名 | `code=4002` |
| 取消 | 积分 95→90→95，Redis 与数据库名额同步 50→49→50 |
| 核销 | 状态 `CHECKED_IN`，积分 +5；重复扫码 `code=4008` |
| Seata 回滚 | 积分不足时 `code=3001`，订单数 0，名额与 Redis 均不变，TC 日志 `Rollback global transaction successfully` |
| Redis 宕机 | 停 Redis 后报名仍成功（数据库兜底），重启后健康恢复 |
| MQ 延迟消息 | 3 秒延迟消息按时消费；非 JSON 消息进入 `campus.order.dlq` |
| Sentinel 热点限流 | 200 并发请求详情，196 成功、4 个 `code=5001` |
| 并发报名 | 10 并发仅 1 单成功，9 个提示「报名处理中」，库存只减 1 |
| 快速爽约 | admin `force=true` 仅把待核销订单改为 `NO_SHOW`，积分再扣 5 |

## 5.3 性能压测

使用 JMeter 5.6.3 对读路径、登录与报名写路径做单机压测（计划与报告见 `docs/loadtest/`）：

| 请求 | 样本 | 失败 | 平均 | P95 | 吞吐 |
|---|---:|---:|---:|---:|---:|
| 活动详情直连 8082 | 100 | 0 | 3.8ms | 6ms | 54.4 req/s |
| 微信 mock 登录（压测） | 30 | 0 | 47.1ms | 75ms | 10.2 req/s |
| 报名（30 并发同一活动） | 30 | 2 | 6.2s | 7.5s | 3.5 req/s |
| 活动详情经网关（100 并发） | 100 | 0 | 38.5ms | 83ms | 202.4 req/s |

读路径表现稳定，网关只增加约 30ms；报名写路径是明显瓶颈：30 个不同用户并发报名同一热门活动时，Seata 全局锁把对 `activity` 同一行的更新串行化，出现 2 次 `Global lock wait timeout`，吞吐仅 3.5 req/s。这不是业务逻辑错误，而是**热点行 + 全局事务**的容量问题。改进方向：调大 Seata 锁重试、按活动分片名额行、Redis 预扣 + 异步落库、报名队列削峰。

## 5.4 缺陷修复

| 编号 | 级别 | 问题 | 修复 |
|---|---|---|---|
| D-01 | 严重 | 网关过滤器删除身份头时把刚写入的真实身份也删掉，下游全部 403 | 删除与写入合并进同一个 headers 回调 |
| D-02 | 严重 | 取消报名未回补 Redis 名额，反复取消后「有库存却报满」 | 数据库回补成功后同步回补 Redis |
| D-03 | 中 | 方法级鉴权异常被全局异常处理器吞成 200 / 9999 | 增加 403 / 401 专用处理器 |
| D-04 | 中 | 积分流水记录请求值，封顶/下限时与余额不一致 | 记录实际差额 |
| D-05 | 低 | 扣/回补名额后详情缓存未失效 | 主动删除详情缓存 |
| D-06 | 低 | 分页响应的 size 与真实查询条数不一致 | 使用归一化后的分页参数 |
| D-07 | 低 | 订单缺少时间快照时发送延迟消息 NPE | 增加空值判断 |
| D-08 | 中 | RabbitMQ 启动报 `no exchange 'campus.order.dlx.exchange'`，死信无法路由 | 显式声明 `DirectExchange` Bean |
| D-09 | 中 | 演示脚本要求「先报名两天前结束的活动」，实际返回 2003 | 管理端爽约判定增加 `force` 参数，仍只更新待核销订单 |
| D-10 | 中 | 配置真实微信后一键登录失败，前端停在登录页，后端 401 | 微信接口返回 `text/plain`，`RestTemplate` 以 `Map` 接收抛 `UnknownContentTypeException`；改为 `String` + `ObjectMapper` 解析，异常日志不打印 URL |

## 5.5 未执行项

Docker Compose 部署、生产级分布式压测与 Seata TC 高可用未执行。微信开发者工具已安装并扫码登录，10 个页面已通过 `miniprogram-automator` 完成 UI 走查；真实微信 `code2Session` 已用 AppID/Secret 验证通过，`open_id` 已落库。单机 JMeter 基线已完成，但未做多机与多活动分散流量的压测。

## 5.6 测试结论

核心业务规则、数据库约束与分布式治理能力均已在真实运行环境中验证：115 个自动化测试全部通过，报名/取消/核销/爽约闭环可用，Seata 回滚、Redis 降级、MQ 延迟/死信、Sentinel 限流都有可复核的日志或数据证据；小程序 10 个页面已用 DevTools 走查，真实微信登录已换码成功；JMeter 压测进一步定位到「同一热门活动行锁竞争」这一写路径瓶颈。两个严重缺陷（D-01、D-02）说明：**即使环境受限，静态审查 + 针对性测试 + 运行期联调的组合仍然必要**；本项目的测试体系在联调阶段确实提前拦住了会卡住演示的问题。


# 第 6 章 部署与运行

## 6.1 Docker 部署

```bash
cd docker
docker compose up -d          # MySQL / Redis / Nacos / RabbitMQ / Seata / Sentinel
docker compose ps
```

MySQL 首次启动会自动执行 `sql/` 下的建库建表脚本；RabbitMQ 镜像已内置延迟消息插件。

> 本机实际没有安装 Docker，运行期联调使用绿色版中间件完成，步骤见 `docs/RUNTIME-ENV.md`；
> Docker Compose 文件保留给有 Docker 的环境使用。

## 6.2 服务启动

```bash
mvn clean package -DskipTests

java -jar user-service/target/user-service-1.0.0.jar
java -jar activity-service/target/activity-service-1.0.0.jar
java -jar credit-service/target/credit-service-1.0.0.jar
java -jar order-service/target/order-service-1.0.0.jar
java -jar gateway/target/gateway-1.0.0.jar
java -jar admin-server/target/admin-server-1.0.0.jar
```

也可以在 IDEA 中直接运行各模块的 `*Application` 主类。启动顺序：MySQL/Redis/Nacos/RabbitMQ/Seata → user → activity → credit → order → gateway → admin。

## 6.3 验证

```bash
# 登录
curl.exe -X POST http://127.0.0.1:8080/api/user/login/account \
  -H "Content-Type: application/json" \
  -d "{\"username\":\"student\",\"password\":\"123456\"}"

# 活动列表（公开）
curl.exe "http://127.0.0.1:8080/api/activity/list?page=1&size=10"

# 报名
curl.exe -X POST http://127.0.0.1:8080/api/order/enroll \
  -H "Authorization: Bearer TOKEN" \
  -H "Content-Type: application/json" \
  -d "{\"activityId\":1}"
```

完整的部署拓扑、环境变量、常见问题见 `docs/DEPLOY.md`；演示脚本与答辩问答见 `docs/DEMO.md`。

## 6.4 测试命令

```bash
mvn test                    # 95 个离线用例
mvn test -Dmysql.it=true    # 追加 20 个 MySQL 集成用例
```

> `-Dmysql.it=true` 会重建 `campus_*` 数据库，请勿指向有真实数据的 MySQL 实例。


# 第 7 章 总结与展望

## 7.1 完成情况

- 完成 7 个 Maven 模块、4 个业务服务、1 个网关、1 个监控服务，约 80 个 Java 类；
- 完成 10 个页面微信小程序，覆盖学生、主办方、检票员、管理员四类角色；
- 完成 4 库 8 表设计，3 条 Seata AT 链路，Redis 预扣/锁/缓存，RabbitMQ 延迟消息，Sentinel 限流熔断；
- 完成 Docker Compose、接口文档、部署文档、演示脚本、测试报告；
- 使用绿色版中间件完成运行期联调：Nacos 注册、Seata 回滚、Redis 降级、MQ 延迟/死信、Sentinel 限流均验证通过；
- 使用微信开发者工具 + `miniprogram-automator` 完成 10 个页面 UI 走查：登录、列表、详情、票夹、电子票、核销、活动审核、诚信分、发布、我的；
- 使用真实 AppID/Secret 打通微信 `wx.login` → `code2Session` → `open_id` 落库；
- 115 个自动化测试全部通过，联调与测试过程中共修复 10 个缺陷；
- 完成 JMeter 单机压测，读路径 P95 83ms（网关）、报名 30 并发 P95 7.5s，识别出热点行锁瓶颈并给出改进方向。

## 7.2 不足

1. **未做真机验证**：当前只在微信开发者工具模拟器走查，真机网络、微信版本差异仍需回归；
2. **内部接口隔离不足**：`/inner/**` 目前只靠「网关不路由」隔离，生产环境需要内网 ACL 或服务间签名；
3. **爽约判定是最终一致**，允许分钟级延迟；
4. **未做候补队列、选座、多票档**，这是有意的范围取舍；
5. **缺少生产级多机压测与容量数据**：单机 JMeter 已定位热点行锁瓶颈，连接池、Seata、Redis 参数仍需多机实测；
6. **Seata TC 高可用未验证**：当前为单机 file 模式，生产应使用 db 存储 + 集群。

## 7.3 展望

- 候补递补：名额释放时发消息，自动通知候补用户；
- 消息表 + 定时补偿：解决 MQ 消息丢失后的可追踪问题；
- 积分申诉流程：学生可对爽约判定发起申诉，管理员复核；
- 可观测性：接入 SkyWalking/Micrometer，补齐链路追踪与指标看板；
- 压力测试：用 JMeter 对报名接口做 100/500 并发，输出 TPS、P99、错误率；
- 生产化：内部接口签名、配置中心、Seata `store.mode=db` 集群、MySQL 主从。


# 参考文献

1. Spring Cloud Alibaba 官方文档. https://github.com/alibaba/spring-cloud-alibaba
2. Seata 官方文档（AT 模式）. https://seata.io/zh-cn/docs/dev/mode/at-mode.html
3. Spring Cloud Gateway 官方文档. https://docs.spring.io/spring-cloud-gateway/docs/current/reference/html/
4. RabbitMQ Delayed Message Plugin. https://github.com/rabbitmq/rabbitmq-delayed-message-exchange
5. Redis Lua 脚本编程. https://redis.io/docs/manual/programmability/eval-intro/
6. Alibaba Sentinel 官方文档. https://sentinelguard.io/zh-cn/docs/introduction.html
7. MyBatis-Plus 官方文档. https://baomidou.com/
8. 微信小程序开发文档. https://developers.weixin.qq.com/miniprogram/dev/framework/


# 附录

## 附录 A 演示账号与端口

| 账号 | 密码 | 角色 |
|---|---|---|
| student | 123456 | VIEWER |
| organizer | 123456 | VIEWER + ORGANIZER |
| checker | 123456 | VIEWER + CHECKER |
| admin | 123456 | VIEWER + ADMIN + ORGANIZER + CHECKER |

| 组件 | 端口 |
|---|---|
| gateway / user / activity / credit / order / admin | 8080 / 8081 / 8082 / 8083 / 8084 / 8090 |
| Nacos / Sentinel / Seata | 8848 / 8858 / 8091 |
| MySQL / Redis / RabbitMQ | 3306 / 6379 / 5672（控制台 15672） |

## 附录 B 项目结构

```
.
├── pom.xml                     Maven 聚合 POM
├── common/                     公共模块：Result / 异常 / JWT / Security / MP / Seata XID
├── gateway/                    网关：路由 + JWT + 身份透传 + Sentinel
├── user-service/               用户服务
├── activity-service/           活动服务（含 Lua 脚本）
├── credit-service/             积分服务
├── order-service/              订单服务（Seata TM / MQ / 二维码）
├── admin-server/               Spring Boot Admin
├── sql/                        建库建表脚本
├── docker/                     Docker Compose
├── miniprogram/                微信小程序
└── docs/                       接口 / 部署 / 演示 / 测试 / 报告
```

## 附录 C 小组成员分工

> 请按实际情况填写。

| 成员 | 负责内容 |
|---|---|
| （姓名 / 学号） | 需求分析、架构设计、Seata 链路 |
| （姓名 / 学号） | 活动与订单服务、Redis/消息 |
| （姓名 / 学号） | 用户与积分服务、小程序 |
| （姓名 / 学号） | 测试、文档、部署与演示 |
