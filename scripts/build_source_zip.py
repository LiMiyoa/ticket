from pathlib import Path
import zipfile

root = Path(r"C:\Users\ASUS\Desktop\项目000\项目")
out_dir = root / "dist"
out_dir.mkdir(exist_ok=True)
out = out_dir / "校园活动预约与电子票核销平台-源码.zip"

exclude_parts = {"target", "node_modules", ".git", "dist"}
exclude_prefixes = (".dsh-office-",)

files = []
for path in root.rglob("*"):
    if not path.is_file():
        continue
    rel = path.relative_to(root)
    if any(part in exclude_parts for part in rel.parts):
        continue
    if rel.parts and rel.parts[0].startswith(exclude_prefixes):
        continue
    if rel.as_posix() == "docs/loadtest/report":
        continue
    files.append((path, rel))

readme = """校园活动预约与电子票核销平台 - 源码包说明
========================================

一、项目简介
------------
《校园活动预约与电子票核销平台》：用「诚信积分约束 + 电子票核销」解决校园免费活动
报名不来、名额浪费的问题。

技术栈：Spring Boot 2.7 + Spring Cloud Alibaba（Nacos / Sentinel / Seata / Gateway /
OpenFeign）+ MySQL 8 + MyBatis-Plus + Druid + Redis + RabbitMQ + 微信小程序。

二、本包包含
------------
- 全部 Maven 源码（gateway + 4 个业务服务 + common 公共模块 + admin-server）
- sql/ 建库建表脚本
- docker/ 一键启动中间件（docker compose）
- miniprogram/ 微信小程序
- scripts/ 启动、演示、验收脚本
- docs/ 文档、截图、测试报告、PPT

三、本包不包含（按需自行处理）
------------------------------
- target/：Maven 构建产物，首次运行需重新构建
- node_modules/：docs/wechat-auto/ 的 UI 自动化脚本需要时 npm install
- JMeter HTML 报告：可用 docs/loadtest/summary.md 中的命令生成
- 运行环境 env/（绿色版中间件）与 dist/ 源码压缩包

四、运行前提
------------
- JDK 17+
- Maven 3.8+（本机方式）或 Docker / Docker Compose 20.10+（推荐，中间件一键起）
- MySQL 8（Docker 方式会自动启动；本机方式需自行准备）
- 微信开发者工具（运行小程序）

五、运行步骤（推荐 Docker 方式）
--------------------------------
1. 解压源码包，进入项目根目录
2. 启动中间件：
   cd docker
   docker compose up -d
3. 构建打包：
   mvn clean package -DskipTests
4. 启动 6 个服务（另 common 为公共库，非可执行）：
   java -jar user-service/target/user-service-1.0.0.jar
   java -jar activity-service/target/activity-service-1.0.0.jar
   java -jar credit-service/target/credit-service-1.0.0.jar
   java -jar order-service/target/order-service-1.0.0.jar
   java -jar gateway/target/gateway-1.0.0.jar
   java -jar admin-server/target/admin-server-1.0.0.jar
   （也可以 docker compose --profile app up -d --build 连服务一起容器化）
5. 小程序：微信开发者工具导入 miniprogram/ 目录

本机方式（无 Docker）：参考 docs/RUNTIME-ENV.md 手动搭建 MySQL 8 / Redis / Nacos /
Seata / RabbitMQ / Sentinel 后，用 scripts/start-all.ps1 一键启动。

完整说明、演示账号（student / organizer / checker / admin，密码均为 123456）、
接口验证见 README.md 与 docs/ 目录。
"""

with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as zf:
    zf.writestr("README-源码包说明.txt", readme.encode("utf-8"))
    for path, rel in files:
        zf.write(path, rel.as_posix())

print("zip:", out)
print("zip_MB:", round(out.stat().st_size / 1024 / 1024, 2))
print("files:", len(files) + 1)
