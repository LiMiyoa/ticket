# 项目体积优化与源码包说明

## 一、已清理的内容

| 项目 | 大小 | 是否影响运行 |
|---|---:|---|
| `docs/wechat-auto/node_modules` | 约 16.1 MB | 不影响；需要跑 UI 自动化时执行 `npm install` 即可 |
| `docs/loadtest/report`（JMeter HTML 报告） | 约 2.9 MB | 不影响；JTL 与 summary 保留，可按命令重新生成 |
| `.dsh-office-*` 临时渲染目录 | 约 0.3 MB | 不影响 |

清理后项目目录约 **399 MB**，其中约 **390 MB** 是 7 个 Spring Boot fat jar（`target/`），它们用于直接运行，未删除。

## 二、源码压缩包

路径：

```text
dist\校园活动预约与电子票核销平台-源码.zip
```

大小约 **4.22 MB**，包含 269 个文件：

- 全部 Maven 源码、`pom.xml`、SQL、Docker Compose；
- 微信小程序源码；
- `docs/` 文档、截图、报告、PPT；
- `scripts/` 启动、演示、验收脚本。

**不包含**：

- `target/`（构建产物，首次运行需 `mvn clean package`）；
- `node_modules/`（按需 `npm install`）；
- `docs/loadtest/report/`（JMeter HTML 报告）；
- `.dsh-office-*` 临时目录。

## 三、验证结果

已把压缩包解压到临时目录并执行：

```powershell
mvn -q -DskipTests package
```

结果：**exit 0，34 秒，7 个可执行 jar 全部生成**，说明源码包完整，可独立构建。

## 四、使用方式

```powershell
# 1. 解压源码包
# 2. 构建
mvn clean package -DskipTests
# 3. 启动
.\scripts\start-all.ps1 -ResetData
```

UI 自动化脚本需要时：

```powershell
cd docs\wechat-auto
npm install
```

JMeter HTML 报告需要时：

```powershell
& C:\Users\ASUS\Desktop\项目000\env\jmeter\apache-jmeter-5.6.3\bin\jmeter.bat `
  -n -t docs\loadtest\campus-load-test.jmx `
  -l docs\loadtest\results.jtl -j docs\loadtest\jmeter.log `
  -e -o docs\loadtest\report
```

## 五、为什么保留 target

`target/` 里的 7 个 fat jar 约 390 MB，是当前直接运行所需的依赖包。删除后项目仍可构建，但不能“开箱即跑”；因此：

- **源码提交/发送**：用 `dist` 下的 4.22 MB 源码包；
- **本机继续演示**：保留 `target/`，不影响启动和功能。
