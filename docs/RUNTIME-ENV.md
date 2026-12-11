# 运行环境搭建（无 Docker / 无管理员权限）

> 本机没有安装 Docker，也没有管理员权限，因此项目使用 **绿色版（免安装）中间件** 完成了运行期联调。
> 所有组件均运行在用户目录，不修改系统服务；MySQL 使用本机已有的 MySQL 80 服务。
> 本文件记录实际使用的版本、路径、启动顺序与验证命令，便于复现。
> **日常启动优先用 `scripts\start-all.ps1`**（自动按顺序启动并等待端口）；本文的手动步骤用于排错或单独重启某个组件。

---

## 一、版本与目录

| 组件 | 版本 | 位置 / 端口 |
|---|---|---|
| JDK | OpenJDK 17.0.2 | `C:\Program Files\Java\openjdk-17.0.2` |
| MySQL | 8.0.42 | 本机服务 `MySQL80`，3306，root/123456 |
| Redis | 5.0.14.1（Windows 绿色版） | **`C:\redis`**，6379 |
| Nacos | 2.2.3 standalone | `项目000\env\nacos\nacos`，8848 / 9848 |
| Seata Server | 1.7.0 file 模式 | `项目000\env\seata\seata`，8091 / 7091 |
| RabbitMQ | 3.12.12 + Erlang 26.2.5.2 | `项目000\env\rabbitmq\rabbitmq_server-3.12.12`、`env\erlang`，5672 / 15672 |
| Sentinel Dashboard | 1.8.6 | `项目000\env\sentinel-dashboard.jar`，8858 |

> “项目000”指 `C:\Users\ASUS\Desktop\项目000`。
> 下载包在 `env\downloads`，日志在 `env\logs`。

**为什么 Redis 放在 `C:\redis`**：Windows 版 Redis 的 `INFO server` 会返回
`executable:c:\users\...\env\redis\redis-server.exe`，其中 `\u` 会被 Lettuce 当成非法 Unicode 转义，
导致 `/actuator/health` 的 Redis 组件报 `Malformed \uxxxx encoding`。
把 Redis 放到不含 `\u` 的短路径（如 `C:\redis`）即可正常解析。

---

## 二、启动顺序

### 1. Redis

```powershell
& C:\redis\redis-server.exe C:\redis\redis.windows.conf
# 新开一个窗口验证
& C:\redis\redis-cli.exe ping    # PONG
```

### 2. Nacos

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\openjdk-17.0.2'
cd C:\Users\ASUS\Desktop\项目000\env\nacos\nacos\bin
.\startup.cmd -m standalone
# 访问 http://127.0.0.1:8848/nacos  (nacos/nacos)
```

### 3. Seata

```powershell
cd C:\Users\ASUS\Desktop\项目000\env\seata\seata\bin
.\seata-server.bat -h 127.0.0.1 -p 8091 -m file
# 控制台 http://127.0.0.1:7091
```

### 4. RabbitMQ

Erlang 需要先启动 `epmd`（Erlang 端口映射守护进程），否则会报 `net_kernel` / `nodistribution`：

```powershell
$env:ERLANG_HOME = 'C:\Users\ASUS\Desktop\项目000\env\erlang'
$env:PATH = "$env:ERLANG_HOME\bin;$env:ERLANG_HOME\erts-14.2.5.2\bin;$env:PATH"
& "$env:ERLANG_HOME\erts-14.2.5.2\bin\epmd.exe" -daemon

cd C:\Users\ASUS\Desktop\项目000\env\rabbitmq\rabbitmq_server-3.12.12\sbin
$env:RABBITMQ_BASE = 'C:\Users\ASUS\Desktop\项目000\env\rabbitmq-data'
$env:RABBITMQ_NODENAME = 'rabbit@localhost'

# 先把延迟消息插件放入 plugins，并离线启用（下次启动生效）
Copy-Item 'C:\Users\ASUS\Desktop\项目000\env\downloads\rabbitmq-plugin.ez' `
  'C:\Users\ASUS\Desktop\项目000\env\rabbitmq\rabbitmq_server-3.12.12\plugins\rabbitmq_delayed_message_exchange-3.12.0.ez' -Force
.\rabbitmq-plugins.bat enable --offline rabbitmq_delayed_message_exchange

.\rabbitmq-server.bat
```

首次启动后创建演示账号并启用管理台：

```powershell
.\rabbitmqctl.bat await_startup
.\rabbitmqctl.bat add_user admin admin123
.\rabbitmqctl.bat set_user_tags admin administrator
.\rabbitmqctl.bat set_permissions -p / admin ".*" ".*" ".*"
.\rabbitmq-plugins.bat enable rabbitmq_management
# 管理台 http://127.0.0.1:15672  admin/admin123
```

### 5. Sentinel Dashboard

```powershell
& "$env:JAVA_HOME\bin\java.exe" -Dserver.port=8858 `
  -Dcsp.sentinel.dashboard.server=127.0.0.1:8858 `
  -Dproject.name=sentinel-dashboard `
  -jar C:\Users\ASUS\Desktop\项目000\env\sentinel-dashboard.jar
# http://127.0.0.1:8858  sentinel/sentinel
```

### 6. MySQL 初始化

```powershell
$mysql = 'C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe'
foreach ($f in '00-databases.sql','01-campus-user.sql','02-campus-activity.sql',
               '03-campus-order.sql','04-campus-credit.sql') {
    cmd /c "`"$mysql`" -uroot -p123456 < `"C:\Users\ASUS\Desktop\项目000\项目\sql\$f`""
}
```

### 7. 启动 6 个应用

按依赖顺序启动，建议每个服务等端口就绪后再启动下一个：

```powershell
$env:NACOS_ADDR='127.0.0.1:8848'
$env:SEATA_ADDR='127.0.0.1:8091'
$env:RABBITMQ_HOST='127.0.0.1'
$env:RABBITMQ_USER='admin'
$env:RABBITMQ_PASSWORD='admin123'
$env:SENTINEL_DASHBOARD='127.0.0.1:8858'
$env:SBA_URL='http://127.0.0.1:8090'
$env:LOG_HOME='C:\Users\ASUS\Desktop\项目000\env\logs\apps'

java -jar user-service\target\user-service-1.0.0.jar
java -jar activity-service\target\activity-service-1.0.0.jar
java -jar credit-service\target\credit-service-1.0.0.jar
java -jar order-service\target\order-service-1.0.0.jar
java -jar gateway\target\gateway-1.0.0.jar
java -jar admin-server\target\admin-server-1.0.0.jar
```

---

## 三、验证

```powershell
# 5 个服务注册
Invoke-RestMethod 'http://127.0.0.1:8848/nacos/v1/ns/service/list?pageNo=1&pageSize=20'

# 6 个服务健康（全部 UP）
8080/actuator/health ... 8090/actuator/health

# 登录 + 活动列表
$login = Invoke-RestMethod -Uri 'http://127.0.0.1:8080/api/user/login/account' `
  -Method Post -ContentType 'application/json' `
  -Body '{"username":"student","password":"123456"}'
Invoke-RestMethod 'http://127.0.0.1:8080/api/activity/list?page=1&size=10'
```

完整联调结果见 [测试报告](../TEST-REPORT.md) 与 [运行期证据](evidence/runtime-e2e.md)。

---

## 四、常见问题

| 现象 | 原因 | 解决 |
|---|---|---|
| RabbitMQ 启动报 `net_kernel` / `nodistribution` | `epmd` 未启动 | 先执行 `erts-*\bin\epmd.exe -daemon` |
| RabbitMQ 报 `no exchange 'campus.order.dlx.exchange'` | 旧版本只声明了 DLQ Binding | 已修复：`RabbitMQConfig` 增加 `DirectExchange` Bean，重新打包即可 |
| `/actuator/health` Redis DOWN，报 `Malformed \uxxxx` | Redis 路径含 `\u` | 把 Redis 放到 `C:\redis` 后重启 |
| Nacos 启动报端口占用 | 8848/9848 被占用 | 停止旧 Nacos 或改端口 |
| Seata 启动报 8091 被占用 | 旧 Seata 未退出 | `Get-NetTCPConnection -LocalPort 8091` 找到 PID 后停止 |
| 服务注册不上 | Nacos 未就绪 | 等 8848 ready 后再启动服务 |
| 前端请求 401 | token 过期 | 重新登录 |
| 前端请求 403 | 角色不足 | 检查 `X-User-Roles` / `@PreAuthorize` |

---

## 六、微信登录与 UI 验证

### 6.1 真实微信登录

`user-service` 通过环境变量读取微信配置，Secret 不要写入 `application.yml` 或 Git：

```powershell
$env:WX_APPID  = '你的小程序 AppID'
$env:WX_SECRET = '你的 AppSecret'
$env:WX_MOCK   = 'false'
# 重新启动 user-service（其余服务不用动）
```

验证成功时 `sys_user.open_id` 是微信返回的真实 openid（不是 `mock_` 前缀）；未配置或 `WX_MOCK=true` 时自动回退 mock。

### 6.2 微信开发者工具

微信开发者工具安装在 `C:\Program Files (x86)\Tencent\微信web开发者工具`（版本 2.02）。

```powershell
# 1) 登录（二维码会写到本地文件；扫码后保持窗口）
& 'C:\Program Files (x86)\Tencent\微信web开发者工具\cli.bat' login `
  --port 9420 --qr-format image --qr-output .\wechat-login.jpg

# 2) 打开项目（需要一个登录账号下的有效 AppID；当前版本不接受 touristappid）
& 'C:\Program Files (x86)\Tencent\微信web开发者工具\cli.bat' open `
  --project 'C:\Users\ASUS\Desktop\项目000\项目\miniprogram' --port 9420

# 3) 开启自动化端口
& 'C:\Program Files (x86)\Tencent\微信web开发者工具\cli.bat' auto `
  --project 'C:\Users\ASUS\Desktop\项目000\项目\miniprogram' `
  --port 9420 --auto-port 9421 --trust-project
```

自动化脚本在 `docs/wechat-auto/`：

```powershell
cd docs\wechat-auto
npm install miniprogram-automator@0.13.0
node connect.js       # 列表/详情/登录截图
node ui-flow.js       # 账号登录、票夹、电子票、核销
node ui-after.js      # 已核销票、诚信分、重复核销
node ui-wechat-login.js  # 微信一键登录（真实 code2Session）
node ui-publish.js    # 主办方发布页
```

截图输出到 `docs/evidence/miniprogram-*.png`。

> 说明：`project.config.json` 已填当前小程序的真实 AppID；换环境时改成自己的 AppID。
> 真实 `code2Session` 已用真实 AppID/Secret 验证；Secret 仅通过进程环境变量注入，未写入仓库。

---

## 七、停止

```powershell
# 停止应用
foreach ($p in 8080,8081,8082,8083,8084,8090) {
    $pid = (Get-NetTCPConnection -LocalPort $p -State Listen -ErrorAction SilentlyContinue).OwningProcess
    if ($pid) { Stop-Process -Id $pid -Force }
}

# 停止中间件：按端口找 PID
foreach ($p in 6379,8848,8091,5672,8858) {
    $pid = (Get-NetTCPConnection -LocalPort $p -State Listen -ErrorAction SilentlyContinue).OwningProcess
    if ($pid) { Stop-Process -Id $pid -Force }
}
```

> MySQL 是系统服务，不要用上面的方式停；如需停止用 `net stop MySQL80`（需要管理员权限）。
