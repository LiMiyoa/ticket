param()

$ProjectRoot = Split-Path -Parent $PSScriptRoot
$LogFile = Join-Path (Split-Path -Parent $ProjectRoot) 'env\logs\apps\order-service.log'

$urls = @(
    'http://127.0.0.1:8848/nacos',
    'http://127.0.0.1:8858',
    'http://127.0.0.1:15672',
    'http://127.0.0.1:8090'
)
foreach ($url in $urls) {
    Start-Process 'msedge.exe' -ArgumentList $url
}

Start-Process 'powershell.exe' -ArgumentList @(
    '-NoExit',
    '-Command',
    "Get-Content '$LogFile' -Wait -Tail 40 | Select-String '分支|Rollback|Global'"
)

Write-Host 'Opened Nacos / Sentinel / RabbitMQ / Spring Admin and the order log tail window.'
