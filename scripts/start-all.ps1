param(
    [switch]$SkipInfra,
    [switch]$SkipApps,
    [switch]$ResetData
)

$ErrorActionPreference = 'Stop'

$ProjectRoot = Split-Path -Parent $PSScriptRoot
$BaseDir = Split-Path -Parent $ProjectRoot
$EnvRoot = Join-Path $BaseDir 'env'
$LogRoot = Join-Path $EnvRoot 'logs'
$AppLog = Join-Path $LogRoot 'apps'
$JavaHome = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { 'C:\Program Files\Java\openjdk-17.0.2' }
$Java = Join-Path $JavaHome 'bin\java.exe'
$MySql = 'C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe'
$SqlDir = Join-Path $ProjectRoot 'sql'
$EnvFile = Join-Path $ProjectRoot '.env'

function Import-EnvFile {
    param([string]$Path)
    if (-not (Test-Path $Path)) { return }
    foreach ($line in Get-Content $Path) {
        $line = $line.Trim()
        if (-not $line -or $line.StartsWith('#')) { continue }
        if ($line -match '^\s*([^#=]+)=(.*)$') {
            $key = $Matches[1].Trim()
            $value = $Matches[2].Trim()
            if ([string]::IsNullOrWhiteSpace([Environment]::GetEnvironmentVariable($key, 'Process'))) {
                [Environment]::SetEnvironmentVariable($key, $value, 'Process')
            }
        }
    }
}

function New-RandomSecret {
    param([int]$Length = 48)
    $bytes = New-Object byte[] $Length
    [System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
    return [Convert]::ToBase64String($bytes).TrimEnd('=').Substring(0, $Length)
}

Import-EnvFile -Path $EnvFile
if (-not (Test-Path $EnvFile)) {
    Write-Host '    [提示] 未找到 .env，已从 .env.example 复制一份（仅本地演示默认值）。' -ForegroundColor Yellow
    if (Test-Path (Join-Path $ProjectRoot '.env.example')) {
        Copy-Item (Join-Path $ProjectRoot '.env.example') $EnvFile -Force
        Import-EnvFile -Path $EnvFile
    }
}
if ([string]::IsNullOrWhiteSpace($env:JWT_SECRET)) {
    $env:JWT_SECRET = New-RandomSecret
    Write-Host '    [提示] 未设置 JWT_SECRET，已自动生成随机密钥（重启后旧 token 失效）。' -ForegroundColor Yellow
}
if ([string]::IsNullOrWhiteSpace($env:TICKET_SECRET)) {
    $env:TICKET_SECRET = New-RandomSecret
    Write-Host '    [提示] 未设置 TICKET_SECRET，已自动生成随机密钥。' -ForegroundColor Yellow
}

New-Item -ItemType Directory -Force -Path $LogRoot, $AppLog | Out-Null

function Test-Port {
    param([int]$Port, [int]$TimeoutMs = 500)
    $client = New-Object System.Net.Sockets.TcpClient
    try {
        $async = $client.BeginConnect('127.0.0.1', $Port, $null, $null)
        if (-not $async.AsyncWaitHandle.WaitOne($TimeoutMs)) { return $false }
        $client.EndConnect($async)
        return $true
    } catch {
        return $false
    } finally {
        $client.Close()
    }
}

function Wait-Port {
    param([int]$Port, [string]$Name, [int]$TimeoutSec = 120)
    Write-Host ("    waiting for {0} ({1})..." -f $Name, $Port)
    for ($i = 0; $i -lt $TimeoutSec; $i++) {
        if (Test-Port -Port $Port) {
            Write-Host ("    [OK] {0}" -f $Name) -ForegroundColor Green
            return
        }
        Start-Sleep -Seconds 1
    }
    throw "$Name did not listen on port $Port within $TimeoutSec seconds"
}

function Start-Batch {
    param([string]$Bat, [string]$Arguments, [string]$WorkDir, [string]$Name)
    # 批处理服务会常驻；用最小化窗口启动，避免管道/日志句柄把父进程挂住
    $params = @{ FilePath = $Bat; WorkingDirectory = $WorkDir; WindowStyle = 'Minimized' }
    if ($Arguments) { $params['ArgumentList'] = $Arguments }
    Start-Process @params
}

function Stop-AppPorts {
    foreach ($port in 8080, 8081, 8082, 8083, 8084, 8090) {
        $conn = Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue | Select-Object -First 1
        if ($conn) {
            Stop-Process -Id $conn.OwningProcess -Force -ErrorAction SilentlyContinue
            Write-Host ("    stopped app on {0}" -f $port)
        }
    }
    Start-Sleep -Seconds 2
}

function Reset-DemoData {
    if (-not (Test-Path $MySql)) { throw "mysql.exe not found: $MySql" }
    if (-not (Test-Port -Port 3306)) { throw 'MySQL 3306 is not listening' }
    Write-Host '==> resetting demo data'
    foreach ($file in '00-databases.sql', '01-campus-user.sql', '02-campus-activity.sql', '03-campus-order.sql', '04-campus-credit.sql') {
        $path = Join-Path $SqlDir $file
        if (-not (Test-Path $path)) { throw "SQL file missing: $path" }
        cmd.exe /c "`"$MySql`" -uroot -p$env:MYSQL_PASSWORD < `"$path`"" | Out-Null
    }
    if (Test-Path 'C:\redis\redis-cli.exe') { & 'C:\redis\redis-cli.exe' flushall | Out-Null }

    $Erlang = Join-Path $EnvRoot 'erlang'
    $Rabbit = Join-Path $EnvRoot 'rabbitmq\rabbitmq_server-3.12.12'
    $env:ERLANG_HOME = $Erlang
    $env:PATH = "$Erlang\bin;$Erlang\erts-14.2.5.2\bin;$env:PATH"
    $env:RABBITMQ_BASE = Join-Path $EnvRoot 'rabbitmq-data'
    $env:RABBITMQ_NODENAME = 'rabbit@localhost'
    if (Test-Port -Port 5672) {
        & (Join-Path $Rabbit 'sbin\rabbitmqctl.bat') purge_queue campus.order.delay.queue 2>&1 | Out-Null
        & (Join-Path $Rabbit 'sbin\rabbitmqctl.bat') purge_queue campus.order.dlq 2>&1 | Out-Null
    }
    Write-Host '    [OK] demo data reset' -ForegroundColor Green
}

if (-not $SkipInfra) {
    Write-Host '==> starting middleware'
    if (-not (Test-Port -Port 3306)) { throw 'MySQL 3306 is not running. Start the MySQL80 service first.' }

    if (-not (Test-Port -Port 6379)) {
        Start-Process -FilePath 'C:\redis\redis-server.exe' -ArgumentList 'C:\redis\redis.windows.conf' `
            -WorkingDirectory 'C:\redis' -RedirectStandardOutput (Join-Path $LogRoot 'redis.out.log') `
            -RedirectStandardError (Join-Path $LogRoot 'redis.err.log') -WindowStyle Hidden
    }
    Wait-Port -Port 6379 -Name 'Redis' -TimeoutSec 30

    if (-not (Test-Port -Port 8848)) {
        $env:JAVA_HOME = $JavaHome
        Start-Batch -Bat (Join-Path $EnvRoot 'nacos\nacos\bin\startup.cmd') -Arguments '-m standalone' `
            -WorkDir (Join-Path $EnvRoot 'nacos\nacos\bin') -Name 'nacos'
    }
    Wait-Port -Port 8848 -Name 'Nacos' -TimeoutSec 120

    if (-not (Test-Port -Port 8091)) {
        $env:JAVA_HOME = $JavaHome
        Start-Batch -Bat (Join-Path $EnvRoot 'seata\seata\bin\seata-server.bat') `
            -Arguments '-h 127.0.0.1 -p 8091 -m file' `
            -WorkDir (Join-Path $EnvRoot 'seata\seata\bin') -Name 'seata'
    }
    Wait-Port -Port 8091 -Name 'Seata' -TimeoutSec 120

    $Erlang = Join-Path $EnvRoot 'erlang'
    $Rabbit = Join-Path $EnvRoot 'rabbitmq\rabbitmq_server-3.12.12'
    $env:ERLANG_HOME = $Erlang
    $env:PATH = "$Erlang\bin;$Erlang\erts-14.2.5.2\bin;$env:PATH"
    $env:RABBITMQ_BASE = Join-Path $EnvRoot 'rabbitmq-data'
    $env:RABBITMQ_NODENAME = 'rabbit@localhost'

    if (-not (Test-Port -Port 4369)) {
        & (Join-Path $Erlang 'erts-14.2.5.2\bin\epmd.exe') -daemon
        Start-Sleep -Seconds 1
    }
    if (-not (Test-Port -Port 5672)) {
        Start-Batch -Bat (Join-Path $Rabbit 'sbin\rabbitmq-server.bat') -Arguments '' `
            -WorkDir (Join-Path $Rabbit 'sbin') -Name 'rabbitmq'
    }
    Wait-Port -Port 5672 -Name 'RabbitMQ' -TimeoutSec 120

    if (-not (Test-Port -Port 8858)) {
        Start-Process -FilePath $Java -ArgumentList @(
            '-Dserver.port=8858',
            '-Dcsp.sentinel.dashboard.server=127.0.0.1:8858',
            '-Dproject.name=sentinel-dashboard',
            '-jar', (Join-Path $EnvRoot 'sentinel-dashboard.jar')
        ) -WorkingDirectory $EnvRoot -RedirectStandardOutput (Join-Path $LogRoot 'sentinel.out.log') `
            -RedirectStandardError (Join-Path $LogRoot 'sentinel.err.log') -WindowStyle Hidden
    }
    Wait-Port -Port 8858 -Name 'Sentinel Dashboard' -TimeoutSec 60
}

if ($ResetData) {
    Stop-AppPorts
    Reset-DemoData
}

if (-not $SkipApps) {
    Write-Host '==> starting services'
    if (-not (Test-Port -Port 3306)) { throw 'MySQL 3306 is not running' }
    if (-not (Test-Port -Port 8848)) { throw 'Nacos 8848 is not running' }
    if (-not (Test-Port -Port 8091)) { throw 'Seata 8091 is not running' }
    if (-not (Test-Port -Port 5672)) { throw 'RabbitMQ 5672 is not running' }

    $env:JAVA_HOME = $JavaHome
    $env:LOG_HOME = $AppLog
    $env:NACOS_ADDR = '127.0.0.1:8848'
    $env:SEATA_ADDR = '127.0.0.1:8091'
    $env:RABBITMQ_HOST = '127.0.0.1'
    if ([string]::IsNullOrWhiteSpace($env:RABBITMQ_USER)) { $env:RABBITMQ_USER = 'admin' }
    $env:SENTINEL_DASHBOARD = '127.0.0.1:8858'
    $env:SBA_URL = 'http://127.0.0.1:8090'
    if ($env:WX_APPID -and $env:WX_SECRET) {
        $env:WX_MOCK = 'false'
    } else {
        $env:WX_MOCK = 'true'
    }

    foreach ($name in 'MYSQL_PASSWORD', 'RABBITMQ_PASSWORD', 'DRUID_PASSWORD', 'DEMO_PASSWORD') {
        if ([string]::IsNullOrWhiteSpace([Environment]::GetEnvironmentVariable($name, 'Process'))) {
            throw "环境变量 $name 未设置：请复制 .env.example 为 .env 并填写，或手动设置 `$env:$name"
        }
    }
    Write-Host ("    WeChat login: {0}" -f $(if ($env:WX_MOCK -eq 'false') { 'real code2Session' } else { 'mock (WX_APPID/WX_SECRET not set)' }))

    $services = @(
        @{ Name = 'user';     Port = 8081; Jar = 'user-service\target\user-service-1.0.0.jar' },
        @{ Name = 'activity'; Port = 8082; Jar = 'activity-service\target\activity-service-1.0.0.jar' },
        @{ Name = 'credit';   Port = 8083; Jar = 'credit-service\target\credit-service-1.0.0.jar' },
        @{ Name = 'order';    Port = 8084; Jar = 'order-service\target\order-service-1.0.0.jar' },
        @{ Name = 'gateway';  Port = 8080; Jar = 'gateway\target\gateway-1.0.0.jar' },
        @{ Name = 'admin';    Port = 8090; Jar = 'admin-server\target\admin-server-1.0.0.jar' }
    )
    foreach ($svc in $services) {
        if (Test-Port -Port $svc.Port) {
            Write-Host ("    [SKIP] {0} already on {1}" -f $svc.Name, $svc.Port) -ForegroundColor DarkGray
            continue
        }
        $jar = Join-Path $ProjectRoot $svc.Jar
        if (-not (Test-Path $jar)) { throw "jar missing: $jar; run mvn clean package first" }
        Start-Process -FilePath $Java -ArgumentList '-jar', $jar -WorkingDirectory $ProjectRoot `
            -RedirectStandardOutput (Join-Path $AppLog ($svc.Name + '.console.log')) `
            -RedirectStandardError (Join-Path $AppLog ($svc.Name + '.console.err.log')) -WindowStyle Hidden
        Wait-Port -Port $svc.Port -Name ($svc.Name + '-service') -TimeoutSec 120
    }
}

Write-Host ''
Write-Host '==> ready' -ForegroundColor Green
Write-Host '    Gateway:      http://127.0.0.1:8080'
Write-Host '    Nacos:        http://127.0.0.1:8848/nacos   (nacos/nacos)'
Write-Host '    Spring Admin: http://127.0.0.1:8090'
Write-Host '    Sentinel:     http://127.0.0.1:8858        (sentinel/sentinel)'
Write-Host ("    RabbitMQ:     http://127.0.0.1:15672       ({0}/{1})" -f $env:RABBITMQ_USER, $env:RABBITMQ_PASSWORD)
Write-Host '    Seata:        http://127.0.0.1:7091'
Write-Host ("    Accounts:     student / organizer / checker / admin, password {0}" -f $env:DEMO_PASSWORD)
Write-Host '    Mini program: 微信开发者工具导入 miniprogram/ 目录'
Write-Host ''
Write-Host '    Logs: env\logs (middleware), env\logs\apps (services)'
