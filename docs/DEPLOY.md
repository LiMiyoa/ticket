# 部署文档

> 有 Docker 的环境按本文第二节执行；本机没有 Docker / 管理员权限时，使用
> [RUNTIME-ENV.md](RUNTIME-ENV.md) 中的绿色版中间件方案（本次联调即采用该方案）。

## 一、部署拓扑

单机部署（课设 / 答辩环境）：

```
同一台机器（建议 8G 内存以上）
├── 中间件（Docker）：MySQL / Redis / Nacos / RabbitMQ / Seata / Sentinel
├── 应用：gateway、user、activity、credit、order、admin-server
└── 小程序：微信开发者工具（模拟器或真机）
```

生产/多机部署时：中间件独立部署，应用无状态水平扩容，网关前加 Nginx。

---

## 二、Docker 部署（推荐）

### 2.1 只启动中间件

```bash
cd docker
docker compose up -d
docker compose ps
```

| 容器 | 端口 | 说明 |
|---|---|---|
| campus-mysql | 3306 | 首次启动自动执行 `sql/*.sql` 建库建表 |
| campus-redis | 6379 | AOF 持久化 |
| campus-nacos | 8848 / 9848 | standalone 模式 |
| campus-rabbitmq | 5672 / 15672 | 已内置 `rabbitmq_delayed_message_exchange` |
| campus-seata | 8091 / 7091 | file 存储模式 |
| campus-sentinel | 8858 | 控制台 sentinel/sentinel |

> MySQL 初始化脚本只在**数据卷为空时**执行一次。若已启动过又改了 SQL，需要：
> `docker compose down -v && docker compose up -d`（会清空数据）。

### 2.2 服务也一起容器化

先打包（容器镜像复用本地产物）：

```bash
mvn clean package -DskipTests
cd docker
docker compose --profile app up -d --build
```

6 个服务容器通过服务名访问中间件（`mysql:3306`、`nacos:8848` 等），环境变量已在 compose 中配置好。

查看日志：

```bash
docker logs -f campus-order
docker logs -f campus-gateway
```

---

## 三、非 Docker 部署

### 3.1 依赖版本

| 组件 | 版本 | 备注 |
|---|---|---|
| JDK | 17 | `java -version` |
| MySQL | 8.0+ | 需支持 `utf8mb4` |
| Redis | 6.2+ | 用到了 Lua 脚本 |
| Nacos | 2.2.x | standalone 即可 |
| RabbitMQ | 3.12 | 需装 `rabbitmq_delayed_message_exchange` |
| Seata Server | 1.7.0 | `store.mode=file` |
| Sentinel Dashboard | 1.8.6 | 可选，不启也不影响运行 |

### 3.2 初始化数据库

```bash
mysql -uroot -p < sql/00-databases.sql
mysql -uroot -p < sql/01-campus-user.sql
mysql -uroot -p < sql/02-campus-activity.sql
mysql -uroot -p < sql/03-campus-order.sql
mysql -uroot -p < sql/04-campus-credit.sql
```

校验：

```sql
SHOW DATABASES LIKE 'campus_%';
USE campus_activity; SHOW TABLES;   -- activity / undo_log
```

`undo_log` 是 Seata AT 模式的回滚日志表，**activity / order / credit 三个库都必须有**。

### 3.3 启用 RabbitMQ 延迟插件

```bash
rabbitmq-plugins enable rabbitmq_delayed_message_exchange
rabbitmqctl add_user admin <你的密码>   # 与 .env 中的 RABBITMQ_USER / RABBITMQ_PASSWORD 保持一致
rabbitmqctl set_user_tags admin administrator
rabbitmqctl set_permissions -p / admin ".*" ".*" ".*"
```

未启用插件时：应用仍可正常启动、报名主链路不受影响，只是「提醒/爽约」延迟消息发不出去，爽约判定由 `NoShowSweepTask` 每 10 分钟兜底。

### 3.4 启动顺序

```
MySQL / Redis / Nacos / RabbitMQ / Seata
        ↓
user-service → activity-service → credit-service → order-service
        ↓
gateway → admin-server
```

IDEA 中直接运行各模块主类：

| 模块 | 主类 |
|---|---|
| 网关 | `com.campus.ticket.gateway.GatewayApplication` |
| 用户 | `com.campus.ticket.user.UserApplication` |
| 活动 | `com.campus.ticket.activity.ActivityApplication` |
| 积分 | `com.campus.ticket.credit.CreditApplication` |
| 订单 | `com.campus.ticket.order.OrderApplication` |
| 监控 | `com.campus.ticket.admin.AdminServerApplication` |

### 3.5 环境变量

所有配置都通过环境变量注入（项目不再内置任何密钥/密码）。本地可复制 `.env.example` 为 `.env`；Docker 部署则在 `docker/` 目录复制 `docker/.env.example` 为 `docker/.env`。

| 变量 | 默认值 | 说明 |
|---|---|---|
| `MYSQL_HOST` / `MYSQL_PORT` | 127.0.0.1 / 3306 | |
| `MYSQL_USER` | root | |
| `MYSQL_PASSWORD` | 无（必填） | 应用连接 MySQL 的密码，`.env.example` 模板为 123456 |
| `REDIS_HOST` / `REDIS_PORT` / `REDIS_PASSWORD` | 127.0.0.1 / 6379 / 空 | |
| `NACOS_ADDR` | 127.0.0.1:8848 | |
| `SEATA_ADDR` | 127.0.0.1:8091 | Seata TC 地址 |
| `RABBITMQ_HOST` / `RABBITMQ_PORT` | 127.0.0.1 / 5672 | |
| `RABBITMQ_USER` | admin | |
| `RABBITMQ_PASSWORD` | 无（必填） | `.env.example` 模板为 admin123 |
| `SENTINEL_DASHBOARD` | 127.0.0.1:8858 | 可不填 |
| `JWT_SECRET` | 无（必填） | JWT HS256 密钥，长度 ≥ 32；生产必须改为强随机值 |
| `TICKET_SECRET` | 无（必填） | 票码 HMAC 密钥 |
| `DRUID_PASSWORD` | 无（必填） | Druid 监控台密码，`.env.example` 模板为 admin |
| `DEMO_PASSWORD` | 无（必填） | 演示账号密码，`.env.example` 模板为 123456 |
| `WX_APPID` / `WX_SECRET` | 空 | 为空或 `WX_MOCK=true` 时走 mock；填入真实凭据并设 `WX_MOCK=false` 走真实 `code2Session` |
| `DEMO_DATA_ENABLED` | true | 是否初始化演示账号/活动 |
| `SBA_URL` | http://127.0.0.1:8090 | Spring Boot Admin 地址 |
| `LOG_HOME` | logs | 日志目录 |

> 说明：`.\scripts\start-all.ps1` 在缺少 `JWT_SECRET` / `TICKET_SECRET` 时会自动生成随机值；缺少 `MYSQL_PASSWORD` / `RABBITMQ_PASSWORD` / `DRUID_PASSWORD` / `DEMO_PASSWORD` 时会报错并提示复制 `.env.example`。

---

## 四、部署后自检清单

| # | 检查项 | 方式 | 期望 |
|---|---|---|---|
| 1 | 服务注册 | Nacos 控制台 → 服务列表 | 5 个服务在线 |
| 2 | 网关存活 | `curl http://127.0.0.1:8080/actuator/health` | `{"status":"UP"}` |
| 3 | 鉴权生效 | 不带 token 访问 `/api/order/my` | 401 + `code:401` |
| 4 | 白名单生效 | `curl "http://127.0.0.1:8080/api/activity/list"` | 返回活动分页 |
| 5 | 登录 | 账号登录接口 | 返回 token |
| 6 | 报名 | POST `/api/order/enroll` | `code:0`，`ticketCode` 非空 |
| 7 | 积分联动 | GET `/api/credit/my` | 分值减少 5 |
| 8 | 核销 | 用 checker 登录后 POST `/api/order/verify` | `code:0`，积分 +5 |
| 9 | Seata | `docker logs campus-seata \| grep enroll` | 有 `campus-enroll-tx` 事务日志 |
| 10 | Sentinel | 控制台 → 簇点链路 | 出现 `activityDetail`、`enroll` |
| 11 | MQ | RabbitMQ 控制台 → Queues | `campus.order.delay.queue` 存在 |
| 12 | 监控 | http://127.0.0.1:8090 | 5 个应用实例 |

---

## 五、常见问题排查

| 现象 | 原因 | 解决 |
|---|---|---|
| 服务启动报 `No such host` / 注册不上 | Nacos 未就绪 | 先 `docker compose ps` 确认 nacos healthy，再启动服务 |
| 启动报 `UnknownHostException: mysql` | 非容器环境用了容器服务名 | 非 Docker 启动时不要设置 `MYSQL_HOST=mysql` |
| 报 `Public Key Retrieval is not allowed` | MySQL 8 认证插件 | JDBC URL 已带 `allowPublicKeyRetrieval=true`，若自改过请补上 |
| 报名报 `code:5002` | 积分/活动服务未启动或被熔断 | 查看 order 日志中 Feign 报错；确认 credit/activity 在线 |
| 报名一直提示「报名通道繁忙」 | 触发了 Sentinel 熔断/限流 | 等待 10s 熔断窗口，或调大 `SentinelRuleConfig` 阈值 |
| 报名提示「名额已满」但数据库还有名额 | Redis 名额与库不一致 | Redis 中 `DEL activity:stock:{id}`，下次报名会用库兜底；或在后台重新审核发布活动触发同步 |
| 延迟消息不生效 | RabbitMQ 未装插件 | 启用插件；或依赖 `NoShowSweepTask` 兜底（10 分钟一次） |
| 核销报 `Seata` 相关错误 | Seata Server 未启动 | `docker logs campus-seata`；确认各服务 `seata.service.grouplist` 正确 |
| 回滚不生效 | 目标库缺 `undo_log` | 三个库都执行建表脚本 |
| 小程序请求 401 | token 过期 / 未登录 | 重新登录；确认 `Authorization: Bearer xxx` |
| 小程序请求失败 | 未勾选「不校验合法域名」 | 开发者工具 → 详情 → 本地设置 |
| 真机访问不到 | 用了 127.0.0.1 | 改成电脑局域网 IP，并确保手机同一 Wi-Fi |
| 端口被占用 | 3306/6379/8848 已被本机占用 | 改 compose 端口映射或停掉本机服务 |

### 日志位置

- 控制台：`docker logs -f campus-order`
- 文件：各服务运行目录下 `logs/{应用名}.log`、`logs/{应用名}-error.log`
- 打包后的容器内：`/app/logs/`

### 监控入口

| 工具 | 地址 | 用途 |
|---|---|---|
| Spring Boot Admin | http://127.0.0.1:8090 | 健康、JVM、线程、日志级别动态调整 |
| Sentinel Dashboard | http://127.0.0.1:8858 | 簇点链路、实时 QPS、规则管理 |
| Druid 监控 | http://127.0.0.1:8082/druid/ | SQL 与连接池（admin/admin） |
| Nacos | http://127.0.0.1:8848/nacos | 服务列表、健康实例 |
| RabbitMQ | http://127.0.0.1:15672 | 队列堆积、延迟消息 |
