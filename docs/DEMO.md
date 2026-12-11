# 演示脚本与答辩问答

> 本机没有 Docker 时，中间件启动方式见 [RUNTIME-ENV.md](RUNTIME-ENV.md)（本次联调使用的绿色版方案）。

## 一、演示前准备（提前 10 分钟）

```bash
# 1. 起中间件
cd docker && docker compose up -d

# 2. 重置演示数据（可选，保证每次演示状态一致）
docker compose down -v && docker compose up -d

# 3. 启动 5 个服务 + admin
#    IDEA 中依次运行 user / activity / credit / order / gateway / admin

# 4. 确认
#   Nacos      http://localhost:8848/nacos       5 个服务在线
#   Sentinel   http://localhost:8858             能连上
#   RabbitMQ   http://localhost:15672            有 campus.order.delay.queue
#   Admin      http://localhost:8090             5 个实例 UP
```

**演示账号**（密码都是 `123456`）：

| 账号 | 角色 | 演示用途 |
|---|---|---|
| student | 学生 | 报名、核销、取消 |
| organizer | 主办方 | 发布活动 |
| checker | 检票员 | 扫码核销 |
| admin | 管理员 | 审核活动、爽约判定 |

**建议先准备的账号**：`student` 的诚信分初始 100 分，可演示 4 次报名失败场景（每次扣 5 分，扣到 < 5 分即可触发回滚）。

---

## 二、6 分钟视频脚本

| 时间 | 画面 | 台词要点 |
|---|---|---|
| 0:00–0:40 | 首页活动列表（4 个演示活动） | 校园活动免费报名，最大的问题不是没名额，而是报了不来：一个 200 人的晚会，实际到场可能只有 80 人；还有人一次帮好几个同学占位。我们的方案是「诚信积分约束 + 电子票核销」 |
| 0:40–1:10 | 架构图（README 里的 mermaid 图）+ Nacos 服务列表 | 5 个后端服务按业务边界拆分，网关统一鉴权，Nacos 注册发现，服务之间用 OpenFeign 调用 |
| 1:10–2:20 | student 登录 → 活动详情 → 报名 | 报名一次，扣 5 分保证金；名额和积分同时变动，这是三个库的写操作，靠 Seata 全局事务保证 |
| 2:20–3:20 | **异常演示**：把 student 的分扣到 4 分以下 → 再报名 → 失败 | Seata 回滚：订单没有落库、名额没有被扣。切到 order 日志展示 `campus-enroll-tx` 与 `Rollback`；切到数据库展示 `enrollment_order` 没有多出记录 |
| 3:20–3:50 | 重复点击报名 | Redis 分布式锁 + 唯一索引，两次连点只有一条记录 |
| 3:50–4:30 | 我的票夹 → 电子票二维码 | 票码是 `CT + 随机码 + HMAC 签名`，后端生成二维码，前端只展示 |
| 4:30–5:10 | checker 登录 → 扫码核销 → 我的诚信分 | 核销后状态变「已核销」，5 分返还；同一张票再扫一次提示「已核销」 |
| 5:10–5:40 | admin 手动爽约判定 → 学生诚信分下降 | 活动结束未核销 → 爽约，保证金不退并额外扣 5 分；正常由 RabbitMQ 延迟消息触发 |
| 5:40–6:00 | Sentinel 控制台 + Spring Boot Admin + Docker Compose | 限流熔断规则可视化、服务健康监控、一条命令拉起全部中间件 |

---

## 三、核心演示操作（含预期结果）

### 演示 1：正常报名（成功链路）

1. 小程序用 `student` 登录
2. 首页点第一个活动「2025 校园迎新晚会」→ 立即报名
3. 预期：`报名成功，已扣除 5 分诚信保证金`

验证：

```bash
# 我的票夹
GET /api/order/my                     -> 一条 PENDING_CHECKIN
# 诚信分
GET /api/credit/my                    -> 95
# 活动剩余名额（详情页刷新）
GET /api/activity/detail/1            -> remaining 从 200 变 199
```

### 演示 2：积分不足 → Seata 回滚（**最重要**）

先把分数扣到 5 分以下：

```bash
# 连续报名 19 次不同活动不现实，直接调用内部接口扣分即可
curl.exe -X POST http://127.0.0.1:8083/inner/credit/deduct ^
  -H "Content-Type: application/json" ^
  -d "{\"userId\":\"4\",\"amount\":95,\"bizType\":\"ENROLL\",\"remark\":\"演示扣分\"}"
```

> `userId` 用 student 的真实 id（`GET /api/user/me`）。也可以反复「报名→取消」，但取消会返还，所以用内部接口最快。

再报名一个活动，预期：

- 小程序提示：`扣减诚信积分失败：诚信积分不足` 或 `诚信积分不足，当前需要 5 分`（code 3001）
- `enrollment_order` 表**没有新增记录**
- `activity.remaining` **没有减少**
- order-service 日志出现 `campus-enroll-tx` 的 rollback 记录

答辩话术：三个库分别在不同服务里，本地事务管不住，所以用 Seata AT；失败时依据 undo_log 自动反向补偿，业务代码只需要 `@GlobalTransactional`。

### 演示 3：重复报名拦截

快速连点「立即报名」两次：

- 预期第二次提示「请勿重复报名」（code 4002）
- 数据库只有一条记录（唯一索引 `uk_activity_user` 兜底）

### 演示 4：取消报名

活动开始前 2 小时外取消：

- 名额 +1，诚信分 +5，状态变「已取消」
- 再次报名同一活动 → 允许，复用原订单行（新的票码）

超过 2 小时：提示「已超过取消截止时间」（code 4004）。

### 演示 5：核销

1. `checker` 登录 → 我的 → 检票核销
2. 扫描 student 的二维码（或手动输入票号）
3. 预期：`核销成功，诚信保证金 5 分已返还`
4. 再扫一次：`票据已被核销，请勿重复扫码`（code 4008）
5. student 侧：票夹状态「已核销」，诚信分 +5

### 演示 6：管理员活动审核

1. `organizer` 登录 → 我的 → 主办方中心，创建活动并点「保存并提交审核」；
2. 退出，切换 `admin / 123456` → 我的 → **活动审核（管理员）**；
3. 待审核列表出现该活动，显示标题、分类、主办方、时间、地点、名额；
4. 点「通过并发布」→ 确认 → 活动立即出现在首页；
5. 也可以点「驳回」，填写驳回原因，organizer 在发布页能看到 `auditRemark`。

> 审核接口：`GET /api/activity/audit/list`、`POST /api/activity/{id}/audit?pass=true|false&remark=...`，仅 `ADMIN` 可访问。

### 演示 7：爽约判定（不用等到活动结束）

1. student 先报名一个**进行中**的活动（例如 `activityId=2`），记下当前诚信分
2. 管理员强制判定（`force=true` 跳过「活动已结束」校验，仅用于演示/异常补判）：

```bash
curl.exe -X POST "http://127.0.0.1:8080/api/order/noshow/judge?activityId=2&force=true" ^
  -H "Authorization: Bearer {ADMIN_TOKEN}"
```

预期：

- 订单状态 → `NO_SHOW`
- 保证金不退，并额外扣 5 分 → 净损失 10 分
- 该活动不能再报名（code 4006）

> 正常链路不带 `force`，由 RabbitMQ 延迟消息在「活动结束 + 1 小时」触发；
> `force` 只用于现场演示或运营异常补判，仍然要求订单处于 `PENDING_CHECKIN` 状态，天然幂等。

### 演示 8：限流 / 熔断 / 降级

| 技术点 | 操作 | 现象 |
|---|---|---|
| 热点参数限流 | 用 `wrk`/`ab` 压 `/api/activity/detail/1` | 超过 50 QPS 返回 `code 5001`，详情页提示"访问人数过多" |
| 报名接口限流 | 压 `/api/order/enroll` | 超过 100 QPS 被限流 |
| 熔断降级 | 停掉 credit-service 再报名 | Feign fallback 返回「积分服务暂不可用」，报名失败且**全局事务回滚**（名额不扣、订单不落库） |
| 网关限流 | 压 `/api/activity` 一级路径 | 超过 500 QPS 返回 429 |

熔断演示是最能说明「微服务容错」的一段，建议现场做：`docker stop campus-credit` → 报名 → 提示失败 → `docker start campus-credit`。

---

## 四、答辩问答

**Q1：为什么用微服务？这不是一个单体就能做完的功能吗？**
A：功能上确实可以单体实现，但项目的技术栈要求覆盖注册发现、限流熔断、分布式事务、消息队列。拆成 5 个服务后，每个技术点都有真实落点：名额在 activity、积分在 credit、报名在 order，跨三个库的写操作必须用分布式事务解决，这正是单体项目演示不出来的。

**Q2：为什么用 Seata AT 而不是 TCC / Saga？**
A：三条链路（报名、取消、核销）都是短事务、同步调用，参与方都是自己的服务、都用的 MySQL。AT 对业务零侵入（只需 `@GlobalTransactional` + `undo_log`），回滚由框架根据 before/after image 自动生成。TCC 要为每个服务写 try/confirm/cancel 三套逻辑，Saga 要自己写补偿，收益和成本不匹配。如果涉及第三方支付这种不能回滚的资源，才应该用 TCC。

**Q3：AT 模式的原理？**
A：一阶段：RM 拦截业务 SQL，解析出 before image / after image 存到 `undo_log`，同时用全局锁保护被修改的行，然后提交本地事务。二阶段：TM 通知提交 → 异步删 undo_log；通知回滚 → 按 undo_log 反向生成补偿 SQL 并校验数据是否被外部改过（脏写校验）。

**Q4：回滚会不会出现「名额回补了但积分没退」？**
A：不会。两条 SQL 都是分支事务，任一步失败 TM 会通知所有已完成的分支回滚；`undo_log` 里存了 before image，回补是幂等的。另外取消链路是先改状态、再回补名额、再退积分，状态机用 `WHERE status='PENDING_CHECKIN'` 保证只成功一次。

**Q5：并发报名怎么保证不超卖？**
A：三层：① Redis Lua 预扣（判断+扣减原子完成，快速失败）② 数据库 `UPDATE ... WHERE remaining > 0` 条件更新（最终防线）③ 唯一索引 `(activity_id, user_id)` 防重复。即使 Redis 整个挂掉，第 2、3 层仍然保证不超卖。

**Q6：为什么 Redis 预扣还要数据库再扣一次？**
A：Redis 是为了「快速失败 + 抗热点」，避免大量无效请求都去开全局事务；数据库是「最终事实」。两者都在减 1，语义一致，Redis 丢失时可以按数据库重建，不会产生超卖。

**Q7：分布式锁为什么不用 Redisson？**
A：本项目锁的粒度是「同一用户同一活动」，冲突概率极低，用 `SET NX PX` + Lua 校验持有者释放已经足够；而且锁只是防连点，即使锁失效还有唯一索引兜底。引入 Redisson 会增加依赖和 watch dog 复杂度。

**Q8：Swagger/Sentinel 的限流规则怎么配的？**
A：三处：① 网关用 Sentinel 核心 API 按一级路径做 QPS 限流；② activity 详情用 `@SentinelResource` + `ParamFlowRule`，参数下标 0（activityId），同一个热门活动单独限流 50 QPS，不影响其他活动；③ order 报名接口 QPS 100 + 慢调用比例熔断（RT>2s 且慢调用比例>50%，熔断 10s）。规则在启动时用代码装载，答辩环境不依赖 Dashboard 也能生效。

**Q9：Feign 熔断降级后事务怎么处理？**
A：`feign.sentinel.enabled=true` + `fallbackFactory`，远程异常时返回带错误码的 `Result` 而不是抛异常。order-service 里统一用 `RemoteResults.unwrap()` 把失败的 Result 转成 `BizException`，`@GlobalTransactional` 捕获后触发全局回滚。如果直接在 fallback 里返回默认值（比如 0 分），事务就会「成功」，那才是真正的坑。

**Q10：Seata 的 XID 是怎么传到下游的？**
A：order-service 是 TM，`RootContext` 里有 XID；自定义 Feign `RequestInterceptor` 把 XID 放进请求头 `TX_XID`；下游（activity/credit）的 `XidFilter` 从请求头绑定到 `RootContext`，之后被 DataSourceProxy 拦截的 SQL 才会注册成分支事务。不用 SCA 自带实现是为了显式可控、便于答辩讲清楚。

**Q11：活动结束后怎么判定爽约？为什么用 MQ？**
A：报名成功后发一条延迟消息（`x-delayed-message` + `x-delay`），延迟到「活动结束 + 1 小时」投递，消费者把仍是 `PENDING_CHECKIN` 的订单改成 `NO_SHOW` 并扣分。用 MQ 而不是定时扫全表，是为了避免每分钟扫一遍大表；但 MQ 有丢失风险，所以加了 `@Scheduled` 每 10 分钟兜底扫描，双保险。

**Q12：消息重复消费怎么办？**
A：爽约判定用 `UPDATE ... WHERE status='PENDING_CHECKIN' AND activity_end_time < NOW()`，改成功（影响行数=1）才扣分，天然幂等；扣分接口本身也是幂等的业务语义（同一条订单只会被判定一次）。

**Q13：JWT 和权限框架怎么分工？**
A：网关用 Spring Security 的 `SecurityWebFilterChain` + JWT 解决「有没有登录」，解析出 userId/roles 后**先删除客户端伪造的身份头**再写入 `X-User-Id` / `X-User-Roles`；各业务服务用 Spring Security 的 `SecurityFilterChain`（无状态、放行）配合 `HeaderAuthenticationFilter` 把请求头还原成 `Authentication`，再用方法级 `@PreAuthorize("hasRole('ADMIN')")` 解决「有没有权限」。这样认证只做一次，下游不用重复解析 token，授权也是框架在管而不是手写 if。

**Q14：为什么积分不放在 user-service？**
A：积分是高频写入 + 需要流水审计的数据，和用户资料（低频写、强读）的访问模式完全不同；独立成服务后可以单独扩缩容、单独限流，也正好构成 Seata 的第三个分支。如果合进 user-service，报名就只有两个分支，分布式事务的必要性会被削弱。

**Q15：这个项目有什么不足？如果继续做会怎么改？**
A：① `/inner/**` 内部接口目前只靠「网关不路由」隔离，生产环境要加内网 ACL 或服务间签名；② 爽约判定是最终一致，允许分钟级延迟；③ 微信登录已接入真实 `code2Session`，真机与不同微信版本仍需回归；④ 没有做候补队列和选座（刻意取舍）；⑤ 积分流水没有做对账任务。下一步会加：候补递补（名额释放消息 → 通知候补）、消息表 + 定时补偿、积分申诉流程、压测报告。

---

## 五、评委可能追问的「细节坑」

| 追问 | 回答要点 |
|---|---|
| 事务超时了怎么办？ | `@GlobalTransactional(timeoutMills=60000)`，超时 TC 会主动回滚；业务上报名是短事务，60s 足够 |
| TC 挂了怎么办？ | 一阶段本地事务已提交，二阶段未决；TC 重启后从 `file`/`db` 恢复未完成事务继续补偿。生产建议 `store.mode=db` + 集群 |
| Redis 和数据库不一致怎么办？ | 名额以数据库为准，Redis 只是预扣缓存；不一致时删 key 让请求走数据库兜底 |
| 为什么用逻辑删除？ | 报名记录是凭证，不能物理删除；`deleted` 字段 + MyBatis-Plus 自动拼接条件 |
| 唯一索引和逻辑删除冲突吗？ | 本项目取消报名**复用原订单行**（reactivate），不新增行，所以唯一索引不会冲突 |
| 时间字段为什么存快照？ | 票据是凭证，活动改时间不能影响已发出的票；同时避免"我的票夹"每次跨服务查活动 |
