# Docker 部署说明

## 一键启动中间件

先在本目录准备环境变量文件（首次从模板复制，按需修改密码/密钥）：

```bash
# Windows PowerShell
Copy-Item .env.example .env
# Linux / macOS
# cp .env.example .env
```

然后启动：

```bash
docker compose up -d
docker compose ps
```

启动内容：

| 容器 | 端口 | 账号 | 说明 |
|---|---|---|---|
| campus-mysql | 3306 | root / 见 `.env` | 自动执行 `../sql/*.sql` 建库建表 |
| campus-redis | 6379 | - | AOF 持久化 |
| campus-nacos | 8848 / 9848 | nacos / nacos | standalone |
| campus-rabbitmq | 5672 / 15672 | 见 `.env` | 延迟消息插件已装 |
| campus-seata | 8091 / 7091 | - | file 存储 |
| campus-sentinel | 8858 | sentinel / sentinel | 控制台 |

## 连应用一起启动

```bash
# 先在项目根目录打包
mvn clean package -DskipTests

# 再启动全部（含 5 个业务服务）
docker compose --profile app up -d --build
```

应用容器通过服务名访问中间件：`mysql:3306`、`redis:6379`、`nacos:8848`、`rabbitmq:5672`、`seata-server:8091`。

## 常用命令

```bash
docker compose ps                      # 查看状态
docker compose logs -f order-service   # 查看服务日志
docker compose stop order-service      # 停单个服务（演示熔断降级）
docker compose down                    # 停止并删除容器（保留数据卷）
docker compose down -v                 # 连数据卷一起删（重置演示数据）
```

## 说明

- `rabbitmq/Dockerfile` 在官方镜像基础上安装了 `rabbitmq_delayed_message_exchange` 插件（构建时需要联网下载 .ez 文件）。
- 若构建失败，可直接把 compose 里的 rabbitmq 换成官方镜像 `rabbitmq:3.12-management`：
  延迟消息不可用，但报名/取消/核销主链路不受影响，爽约判定由 `NoShowSweepTask` 每 10 分钟兜底。
- MySQL 初始化脚本只在数据卷为空时执行一次。
- `host.docker.internal` 用于容器内访问宿主机的 Spring Boot Admin（Windows/Mac 有效，Linux 需加 `extra_hosts`）。
