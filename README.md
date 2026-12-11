# 校园活动预约与电子票核销平台

> 基于 Spring Cloud Alibaba 的微服务课设项目：把「免费活动报名不来、名额浪费」的校园痛点，用 **诚信积分约束 + 电子票核销** 解决。
>
> 技术栈：Spring Boot 2.7 + Spring Cloud Alibaba（Nacos / Sentinel / Seata AT / Gateway / OpenFeign）+ MySQL 8 + MyBatis-Plus + Druid + Redis + RabbitMQ + Spring Security(JWT) + 微信小程序 + Docker + Spring Boot Admin

> **当前验证状态（2026-10-28）**
> 编译打包通过；**95 个离线单元测试 + 20 个 MySQL 集成测试全部通过**（`mvn test` / `mvn test -Dmysql.it=true`）。
> 已在本机用绿色版中间件完成**运行期全链路联调**：Nacos 5 个服务、Seata 回滚、Redis 预扣/降级、RabbitMQ 延迟消息/死信、Sentinel 热点限流、Spring Boot Admin 均验证通过。
> 微信开发者工具已完成 **10 个页面 UI 走查**；真实微信 `code2Session` 已验证；JMeter 单机压测定位到报名写路径的热点行锁瓶颈。
> Docker Compose 与生产级多机压测未执行；环境搭建见 [RUNTIME-ENV.md](docs/RUNTIME-ENV.md)，结果见 [测试报告](docs/TEST-REPORT.md) 与 [运行期证据](docs/evidence/runtime-e2e.md)。

---

## 零、快速开始（Windows 本机 · 绿色版中间件）

### 0.1 启动

> 本节依赖一套「绿色版（免安装）中间件」环境：项目**上一级目录的 `env\`**（Nacos / Seata / RabbitMQ / Erlang / Sentinel）、`C:\redis`、以及本机 MySQL80 服务。新电脑若没有这套环境，请改用下文「五、快速开始（Docker / 通用环境）」（推荐），或按 [RUNTIME-ENV.md](docs/RUNTIME-ENV.md) 逐项搭建。

确认 MySQL80 服务已启动（3306），并在项目根目录准备环境变量文件（首次会自动从模板复制）：

```powershell
Copy-Item .env.example .env   # 可选：按需修改密码；JWT/TICKET 密钥留空时脚本会自动生成
```

然后在项目根目录打开 PowerShell 执行：

```powershell
.\scripts\start-all.ps1
```

首次演示或数据被压测/调试弄乱时，用下面的命令重置为干净数据后再启动：

```powershell
.\scripts\start-all.ps1 -ResetData
```

脚本会自动按顺序启动 Redis、Nacos、Seata、RabbitMQ、Sentinel 和 6 个 Spring Boot 服务，并等待端口就绪；已启动的组件会跳过。停止见 `.\scripts\stop-all.ps1`。

如果 PowerShell 禁止运行脚本：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\start-all.ps1
```

### 0.2 访问地址

| 入口 | 地址 | 账号 |
|---|---|---|
| 业务网关 | http://127.0.0.1:8080 | 见下方演示账号 |
| Nacos | http://127.0.0.1:8848/nacos | nacos / nacos |
| Spring Boot Admin | http://127.0.0.1:8090 | 无 |
| Sentinel Dashboard | http://127.0.0.1:8858 | sentinel / sentinel |
| RabbitMQ 管理台 | http://127.0.0.1:15672 | 见 `.env` 的 `RABBITMQ_USER` / `RABBITMQ_PASSWORD` |
| Seata 控制台 | http://127.0.0.1:7091 | 无 |

演示账号（密码由 `.env` 的 `DEMO_PASSWORD` 决定，模板默认 `123456`）：`student`、`organizer`、`checker`、`admin`。

### 0.3 小程序

用微信开发者工具导入 `miniprogram/` 目录，`project.config.json` 已填当前小程序 AppID（换环境时改成你自己的 AppID 即可）。模拟器里请求 `http://127.0.0.1:8080`，需在 DevTools 中关闭“校验合法域名”（项目已配置 `urlCheck: false`）。

真实微信登录需要先设置环境变量再启动：

```powershell
$env:WX_APPID  = '你的 AppID'
$env:WX_SECRET = '你的 AppSecret'
$env:WX_MOCK   = 'false'
.\scripts\start-all.ps1
```

不设置时自动使用 mock 登录，账号登录不受影响。

### 0.4 环境变量与密钥

项目不再在配置文件中内置任何密钥/密码，统一通过环境变量注入（`application.yml` 只引用 `${...}` 占位符；缺少 JWT / 票码密钥时服务会启动失败并给出明确提示）。

| 变量 | 说明 | `.env.example` 默认值 |
|---|---|---|
| `JWT_SECRET` | JWT HS256 签名密钥，所有服务必须一致，长度 ≥ 32 字节 | 占位值，生产必须改 |
| `TICKET_SECRET` | 电子票码 HMAC 签名密钥 | 占位值，生产必须改 |
| `MYSQL_PASSWORD` | 应用连接 MySQL 的密码 | 123456 |
| `MYSQL_ROOT_PASSWORD` | Docker 中间件 MySQL root 密码 | 123456 |
| `RABBITMQ_USER` / `RABBITMQ_PASSWORD` | RabbitMQ 账号密码 | admin / admin123 |
| `DRUID_PASSWORD` | Druid 监控台密码 | admin |
| `DEMO_PASSWORD` | 自动初始化的演示账号密码 | 123456 |
| `WX_APPID` / `WX_SECRET` / `WX_MOCK` | 微信登录 | 空 / 空 / true |

- 本地演示：`.\scripts\start-all.ps1` 会自动复制 `.env.example` 为 `.env`；`JWT_SECRET` / `TICKET_SECRET` 未设置时会自动生成随机值（重启后旧 token 失效）。
- 生产部署：自行创建 `.env` 并填入强随机密钥；`.env` 已被 `.gitignore` 忽略，不会提交进 Git。
- Docker 部署：在 `docker/` 目录把 `docker/.env.example` 复制为 `docker/.env`。

---

## 一、项目简介

### 1.1 痛点

校园里绝大多数活动是**免费**的，于是出现了典型的三输局面：

| 问题 | 现象 |
|---|---|
| 报名不来 | 200 个名额报满，实际到场 80 人，座位大量空置 |
| 代抢占位 | 一人帮多人报名，真正想参加的同学抢不到 |
| 名额浪费 | 临时有事不退票，名额锁死，主办方无法二次释放 |
| 现场混乱 | 纸质名单核对签到，排队时间长、无法统计 |

### 1.2 解决思路

**免费活动缺的不是支付，而是履约约束。**

- 报名时扣除 **5 分诚信保证金**（不是收费，是信用抵押）
- 现场扫码核销 → 5 分原路返还
- 活动结束仍未核销 → 判定爽约，保证金不退且 **额外扣 5 分**
- 诚信分低于 60 分 **不能报名热门活动**
- 活动开始前 2 小时可自由取消，名额与积分实时返还

### 1.3 角色与功能

| 角色 | 功能 |
|---|---|
| **学生观众 VIEWER** | 浏览/搜索活动、报名、取消报名、出示电子票二维码、查看诚信分与流水、实名认证 |
| **主办方 ORGANIZER** | 发布活动（草稿）→ 提交审核、下架活动、查看报名名单与签到统计 |
| **检票员 CHECKER** | 扫码/输入票号核销、重复核销拦截 |
| **管理员 ADMIN** | 活动审核（通过/驳回）、实名认证审核、角色授予、手动触发爽约判定 |

---

## 二、技术栈落地对照

| 要求 | 本项目实现 |
|---|---|
| SpringBoot | 2.7.18，4 个业务服务 + 网关 + 1 个监控模块 |
| SpringCloud-Alibaba | 2021.0.5.0 |
| **Nacos** | 服务注册与发现（各服务 `spring.cloud.nacos.discovery`） |
| **Sentinel** | ① 网关 QPS 限流（核心 API，按一级路径）② 活动详情**热点参数限流**（按 activityId）③ 报名接口 QPS 限流 + **慢调用比例熔断** ④ Feign 熔断降级（`fallbackFactory`） |
| **Seata AT** | order-service 作为 **TM** 发起全局事务；activity / credit 作为 **RM** 参与；自定义 XID 透传 + `undo_log` 回滚 |
| **Gateway** | 路由、Spring Security + JWT 统一鉴权、身份请求头透传、CORS、Sentinel 限流 |
| **OpenFeign** | order → activity / credit 内部调用，带 Sentinel 降级工厂与 XID 透传拦截器 |
| MySQL 8.0 | 4 个独立库（按服务拆分），InnoDB + utf8mb4 |
| MyBatis-Plus | 3.5.5，分页插件、逻辑删除、公共字段自动填充、防全表更新 |
| **Druid** | Druid 数据源 + 连接池监控页 `/druid/*` |
| **Redis** | ① 活动名额 **Lua 原子预扣**（防超卖）② 报名 **分布式锁**（防重复提交）③ 活动详情缓存 ④ 角色缓存 |
| **RabbitMQ** | **延迟消息**：活动前 30 分钟提醒、活动结束后 1 小时爽约判定；死信队列；定时任务兜底扫描 |
| **权限框架** | Spring Security：网关用 `SecurityWebFilterChain` 做 JWT 认证，各业务服务用 `SecurityFilterChain` + 方法级 `@PreAuthorize("hasRole('ADMIN')")` 做 RBAC 授权 |
| 微信小程序 | 10 个页面：活动列表/详情/票夹/电子票二维码/诚信分/检票核销/活动审核/主办方发布/我的/登录 |
| Linux + Docker（加分） | `docker/docker-compose.yml` 一键起中间件，`--profile app` 连服务一起容器化 |
| SLF4J + Logback（加分） | 全模块 SLF4J 门面 + Logback 默认实现，分级日志 |
| Spring Boot Admin（加分） | `admin-server` 模块 + 各服务 SBA Client，集中查看健康/JVM/日志 |

---

## 三、系统架构

```mermaid
flowchart LR
    MP[微信小程序] -->|HTTPS/JSON| GW[gateway :8080<br/>Spring Security + JWT<br/>Sentinel 限流]

    GW --> US[user-service :8081<br/>登录/角色/实名认证]
    GW --> AS[activity-service :8082<br/>活动/名额]
    GW --> OS[order-service :8084<br/>报名/电子票/核销]
    GW --> CS[credit-service :8083<br/>诚信积分]

    OS -.Seata TM.-> AS
    OS -.Seata TM.-> CS

    AS --> RDS_A[(campus_activity)]
    US --> RDS_U[(campus_user)]
    OS --> RDS_O[(campus_order)]
    CS --> RDS_C[(campus_credit)]

    AS --> REDIS[(Redis)]
    OS --> REDIS
    US --> REDIS
    OS --> MQ[(RabbitMQ<br/>延迟消息)]
    OS --> SEATA[Seata Server :8091]
    AS --> SEATA
    CS --> SEATA
    NACOS[Nacos :8848] --- GW
    NACOS --- US
    NACOS --- AS
    NACOS --- OS
    NACOS --- CS
```

**端口一览**

| 组件 | 端口 | 账号 |
|---|---|---|
| gateway | 8080 | - |
| user-service | 8081 | - |
| activity-service | 8082 | - |
| credit-service | 8083 | - |
| order-service | 8084 | - |
| admin-server | 8090 | - |
| Nacos | 8848 | nacos/nacos |
| Sentinel Dashboard | 8858 | sentinel/sentinel |
| Seata Server | 8091 | - |
| RabbitMQ | 5672 / 15672 | admin/admin123 |
| MySQL | 3306 | root/123456 |
| Redis | 6379 | 无密码 |

---

## 四、核心设计

### 4.1 服务拆分与职责边界

| 服务 | 数据 | 为什么独立 |
|---|---|---|
| gateway | 无 | 统一入口，鉴权与限流不应污染业务 |
| user-service | `campus_user` | 身份与角色是所有服务的前置依赖 |
| activity-service | `campus_activity` | 名额是**最热的数据**，需要独立限流与缓存 |
| order-service | `campus_order` | 报名/核销是事务发起方（TM） |
| credit-service | `campus_credit` | 积分流水需要独立记账与审计 |

**电子票不单独建服务**：票是报名订单的凭证字段（`ticket_code`），独立服务只会增加分布式事务分支却没有业务价值。

### 4.2 三条 Seata AT 链路（答辩核心）

**链路 1：报名（三分支）**

```
@GlobalTransactional  campus-enroll-tx
├─ 分支1 order-service      INSERT enrollment_order          (campus_order)
├─ 分支2 activity-service   UPDATE activity SET remaining=remaining-1
│                            WHERE id=? AND remaining>0       (campus_activity)
└─ 分支3 credit-service     UPDATE credit_account SET score=score-5
                             WHERE user_id=? AND score>=5      (campus_credit)
任一步抛异常 → Seata 依据 undo_log 反向补偿前序分支
```

演示场景：**把某个账号的诚信分扣到 4 分以下 → 报名失败 → 订单没有落库、名额没有被扣**。

**链路 2：取消报名（三分支）**

```
状态 PENDING_CHECKIN → CANCELLED → 名额 +1 → 积分 +5
```

**链路 3：现场核销（两分支）**

```
状态 PENDING_CHECKIN → CHECKED_IN（记录 checked_at / checkin_by）→ 积分 +5
同一张票并发扫码时，UPDATE ... WHERE status='PENDING_CHECKIN' 只有一条能成功
```

**为什么爽约不走 Seata**：爽约是活动结束后的**补偿动作**，不涉及多库强一致，用 RabbitMQ 延迟消息 + 本地事务 + 重试即可。这一点答辩时主动说明，能体现「知道什么时候不该用分布式事务」。

### 4.3 防超卖：三层防线

| 层 | 手段 | 作用 |
|---|---|---|
| 1 | Redis + Lua 预扣（`stock_deduct.lua`） | 在开启全局事务之前快速失败，挡住绝大多数无效请求 |
| 2 | 数据库条件更新 `remaining > 0` | 最终防线，即使 Redis 失效也不会超卖 |
| 3 | 唯一索引 `uk_activity_user (activity_id, user_id)` | 同一人同一活动只能有一条报名记录 |

### 4.4 防重复提交

- Redis 分布式锁 `lock:enroll:{activityId}:{userId}`（10s TTL，Lua 脚本校验持有者后释放）
- 数据库唯一索引兜底（Redis 挂掉也不会产生脏数据）

### 4.5 状态机

```
报名订单：PENDING_CHECKIN ──核销──> CHECKED_IN
              │  └────取消(开始前2h)──> CANCELLED
              └────活动结束后未核销────> NO_SHOW
```

所有状态流转都用 `UPDATE ... WHERE status = 原状态` 实现，天然幂等、天然防并发。

### 4.6 诚信积分规则

| 规则 | 分值 |
|---|---|
| 初始分 | 100 |
| 报名扣履约保证金 | -5 |
| 现场核销返还 | +5 |
| 取消报名返还 | +5 |
| 爽约（不退保证金 + 额外扣罚） | -10（净损失） |
| 热门活动门槛 | < 60 分禁止报名 |
| 账户上限 | 200（防退款刷分） |

每一笔变动都写 `credit_log`（变动值、变动后余额、业务类型、关联订单），可追溯、可申诉。

### 4.7 消息与补偿

| 场景 | 机制 |
|---|---|
| 活动开始前 30 分钟提醒 | RabbitMQ 延迟消息（`x-delayed-message` + `x-delay`） |
| 活动结束后 1 小时爽约判定 | RabbitMQ 延迟消息 + 单订单判定 |
| 消息丢失 / 未装插件 | `@Scheduled` 每 10 分钟兜底扫描已结束活动 |
| 消费失败 | 死信队列 `campus.order.dlq` + 监听重试 3 次 |

> 延迟交换机声明失败不会导致服务启动失败（自定义 `RabbitAdmin#setIgnoreDeclarationExceptions(true)`），此时由定时任务兜底，功能不缺失。

---

## 五、快速开始（Docker / 通用环境）

### 5.1 环境要求

| 软件 | 版本 |
|---|---|
| JDK | 17+ |
| Maven | 3.8+ |
| Docker / Docker Compose | 20.10+（推荐） |
| 微信开发者工具 | 最新稳定版 |

内存建议 ≥ 8G（Nacos + MySQL + RabbitMQ + Seata + 6 个 Spring Boot 进程）。

### 5.2 第一步：启动中间件

```bash
cd docker
Copy-Item .env.example .env   # 首次需复制环境变量模板并按需修改

docker compose up -d
```

包含 MySQL（自动执行 `sql/` 下的建库建表脚本）、Redis、Nacos、RabbitMQ（已内置延迟消息插件）、Seata Server、Sentinel Dashboard。

检查：

```bash
docker compose ps
# Nacos        http://localhost:8848/nacos
# RabbitMQ     http://localhost:15672  admin/admin123
# Sentinel     http://localhost:8858   sentinel/sentinel
```

> 如果不用 Docker：自行安装 MySQL 8 / Redis / Nacos / RabbitMQ / Seata 1.7，然后手动执行 `sql/00-databases.sql` ~ `sql/04-campus-credit.sql`。
> RabbitMQ 需启用插件：`rabbitmq-plugins enable rabbitmq_delayed_message_exchange`（未启用时爽约判定由定时任务兜底）。

### 5.3 第二步：编译

```bash
mvn clean package -DskipTests
```

产物：`*/target/*-1.0.0.jar`（共 6 个可执行 jar：`gateway` + 4 个业务服务 + `admin-server`；`common` 是公共库，非可执行 jar）。

### 5.4 第三步：启动服务

按依赖顺序启动（IDEA 里直接运行各 `*Application` 主类即可，或用命令行）：

```bash
java -jar user-service/target/user-service-1.0.0.jar
java -jar activity-service/target/activity-service-1.0.0.jar
java -jar credit-service/target/credit-service-1.0.0.jar
java -jar order-service/target/order-service-1.0.0.jar
java -jar gateway/target/gateway-1.0.0.jar
java -jar admin-server/target/admin-server-1.0.0.jar
```

在 Nacos 控制台「服务管理 → 服务列表」应看到 `user-service`、`activity-service`、`credit-service`、`order-service`、`gateway`。

也可以全部容器化：

```bash
cd docker
docker compose --profile app up -d --build
```

### 5.5 第四步：验证接口

```bash
# 1) 登录（学生账号）
curl.exe -X POST http://127.0.0.1:8080/api/user/login/account \
  -H "Content-Type: application/json" \
  -d "{\"username\":\"student\",\"password\":\"123456\"}"

# 2) 活动列表（公开接口，无需 token）
curl.exe "http://127.0.0.1:8080/api/activity/list?page=1&size=10"

# 3) 报名（把 TOKEN 换成上一步返回的 token）
curl.exe -X POST http://127.0.0.1:8080/api/order/enroll \
  -H "Authorization: Bearer TOKEN" \
  -H "Content-Type: application/json" \
  -d "{\"activityId\":1}"

# 4) 我的票夹
curl.exe "http://127.0.0.1:8080/api/order/my?page=1&size=10" -H "Authorization: Bearer TOKEN"

# 5) 我的诚信分
curl.exe "http://127.0.0.1:8080/api/credit/my" -H "Authorization: Bearer TOKEN"
```

> Windows PowerShell 里 `curl` 是 `Invoke-WebRequest` 的别名，请用 `curl.exe`，或直接用 Postman / Apifox。

### 5.6 第五步：运行小程序

1. 微信开发者工具 → 导入项目 → 目录选择 `miniprogram/`
2. AppID 使用 `project.config.json` 中已填的真实 AppID（换环境时改成自己的）
3. 右上角「详情 → 本地设置」勾选 **不校验合法域名**
4. 若真机调试，把 `miniprogram/utils/config.js` 里的 `BASE_URL` 改成电脑局域网 IP

### 5.7 演示账号

| 账号 | 密码 | 角色 |
|---|---|---|
| `student` | 123456 | 学生观众 |
| `organizer` | 123456 | 主办方 |
| `checker` | 123456 | 检票员 |
| `admin` | 123456 | 管理员（兼主办方/检票员） |

> 账号由 `user-service` 启动时自动初始化（BCrypt 加密），无需手工插数据；密码由环境变量 `DEMO_PASSWORD` 决定（模板默认 `123456`）。
> 微信登录支持真实 `code2Session`：配置 `WX_APPID` / `WX_SECRET` 且 `WX_MOCK=false` 时走微信接口；未配置时自动回退 mock，方便纯离线演示。

### 5.8 离线验证与测试

即使没有 Docker / Nacos / Redis / Seata，也可以完成两层验证：

```bash
# 1) 编译打包 + 95 个离线单元测试（不依赖任何中间件）
mvn clean package

# 2) 追加 20 个 MySQL 集成测试（需要本机 MySQL 8.0，账号默认 root/123456）
mvn test -Dmysql.it=true

# 3) 一键执行（可选脚本）
pwsh scripts/verify-offline.ps1            # 只跑离线用例
pwsh scripts/verify-offline.ps1 -MySql     # 追加 MySQL 集成用例
```

| 层级 | 用例数 | 覆盖内容 |
|---|---:|---|
| 离线单元测试 | 95 | JWT、网关身份头、报名/取消/核销、积分规则、票码、Redis 降级、缓存失效 |
| MySQL 集成测试 | 20 | 建库脚本、utf8mb4、唯一索引、防超卖、状态机幂等、真实登录与 RBAC |
| 运行期联调 | 25 | Nacos 注册、Seata 回滚、Redis 降级、MQ 延迟/死信、Sentinel 限流、监控 |
| 小程序 UI | 10 页 | 登录、列表、详情、票夹、电子票、核销、活动审核、诚信分、发布、我的 |
| JMeter 压测 | 260 样本 | 读路径 P95 83ms；报名 30 并发 P95 7.5s，定位热点行锁 |

> `-Dmysql.it=true` 会重建 `campus_*` 数据库，请勿指向有真实数据的实例。
> 运行期联调已使用绿色版中间件完成，启动步骤见 [RUNTIME-ENV.md](docs/RUNTIME-ENV.md)；
> 完整结论、运行期 25 项检查与缺陷记录见 [测试报告](docs/TEST-REPORT.md)。

---

## 六、目录结构

```
.
├── pom.xml                     Maven 聚合 POM（版本统一管理）
├── .env.example                环境变量模板（复制为 .env，已被 git 忽略）
├── common/                     公共模块：Result / 异常 / JWT / Spring Security 装配 / MP 配置 / Seata XID 透传
├── gateway/                    网关：路由 + Spring Security JWT + 身份透传 + Sentinel 限流
├── user-service/               用户服务 8081
├── activity-service/           活动服务 8082（含 Lua 脚本）
├── credit-service/             积分服务 8083
├── order-service/              订单服务 8084（Seata TM / MQ / 二维码）
├── admin-server/               Spring Boot Admin 8090
├── sql/                        建库建表脚本（Docker 自动执行）
├── docker/                     docker-compose + 镜像构建文件
├── miniprogram/                微信小程序
├── scripts/                    离线验收脚本
└── docs/                       报告 / 测试 / 接口 / 部署 / 演示 / 答辩材料 / 示意图
```

各服务 `src/test/java` 下是对应测试（单元测试 + 可选 MySQL 集成测试）。

### 关键类索引

| 关注点 | 文件 |
|---|---|
| 全局事务入口 | `order-service/.../service/OrderTxService.java` |
| 报名编排（锁/预扣/消息） | `order-service/.../service/OrderService.java` |
| Seata XID 透传（上游） | `order-service/.../config/FeignConfig.java` |
| Seata XID 绑定（下游） | `common/.../seata/XidFilter.java` |
| 名额预扣 Lua | `activity-service/src/main/resources/lua/stock_deduct.lua` |
| 热点参数限流 | `activity-service/.../controller/ActivityController.java#detail` |
| 熔断降级规则 | `order-service/.../config/SentinelRuleConfig.java` |
| 网关鉴权 | `gateway/.../config/SecurityConfig.java` |
| 角色校验 | `common/.../config/WebSecurityAutoConfiguration.java` + `common/.../security/HeaderAuthenticationFilter.java` |
| 延迟消息 | `order-service/.../mq/*` |

---

## 七、已知取舍（答辩主动说明）

1. **不做选座、多票档、候补队列** —— 与「诚信约束」主线无关，收益低。
2. **Seata 只用 AT 模式**，不混用 TCC/Saga：三条链路都是短事务，AT 侵入最小。
3. **`/inner/**` 内部接口不经过网关**，仅通过服务发现调用；生产环境应加内网隔离或签名校验。
4. **微信登录已接入真实 `code2Session`**；AppID/Secret 通过 `WX_APPID` / `WX_SECRET` 环境变量注入，不写入仓库，未配置时自动回退 mock。
5. **爽约判定最终一致性**：MQ 延迟消息为主，定时扫描兜底，允许分钟级延迟。
6. **积分账户上限 200**、**爽约扣到 0 为止**，避免负分与刷分。
7. **密钥与密码不入库**：`JWT_SECRET`、`TICKET_SECRET` 以及 MySQL / RabbitMQ / Druid / 演示账号密码均通过环境变量注入，`.env` 已被忽略，模板见 `.env.example`。

---

## 八、文档与汇报材料

- [接口文档](docs/API.md)
- [部署文档（含非 Docker 部署与排错）](docs/DEPLOY.md)
- [运行环境搭建（无 Docker / 绿色版中间件）](docs/RUNTIME-ENV.md)
- [6 分钟演示脚本与答辩问答](docs/DEMO.md)
- [6 分钟视频讲解脚本（PPT + 项目演示）](docs/VIDEO-SCRIPT.md)
- [项目演示分镜前置准备清单](docs/VIDEO-DEMO-PREP.md)
- [测试报告（115 个用例、25 项运行期检查、10 个缺陷）](docs/TEST-REPORT.md)
- [项目体积优化与源码包说明](docs/PACKAGE.md)
- [源码压缩包生成脚本](scripts/build_source_zip.py)（运行后在 `dist/` 生成约 4.22 MB 的 `校园活动预约与电子票核销平台-源码.zip`；当前副本未附带 `dist/`，分发前请先执行该脚本）
- [运行期联调证据](docs/evidence/runtime-e2e.md)
- [JMeter 压测报告](docs/loadtest/summary.md)
- 小程序 UI 截图：[活动列表](docs/evidence/miniprogram-index.png) / [电子票](docs/evidence/miniprogram-ticket.png) / [核销成功](docs/evidence/miniprogram-verify.png)
- [课程实践报告（Markdown 源）](docs/REPORT.md) / [Word 版](docs/课程实践报告.docx) / [PDF 版](docs/课程实践报告.pdf)
- [答辩汇报 PPT](docs/答辩汇报.pptx)
- 示意图：[总体架构](docs/assets/architecture.png) / [报名时序](docs/assets/enroll-sequence.png) / [ER 图](docs/assets/er.png)
