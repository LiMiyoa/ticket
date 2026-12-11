param()

$ErrorActionPreference = 'SilentlyContinue'

function Stop-Port {
    param([int]$Port)
    $conn = Get-NetTCPConnection -LocalPort $Port -State Listen | Select-Object -First 1
    if ($conn) {
        Stop-Process -Id $conn.OwningProcess -Force
        Write-Host ("    stopped {0}" -f $Port)
    }
}

Write-Host '==> stopping services'
foreach ($port in 8080, 8081, 8082, 8083, 8084, 8090) { Stop-Port -Port $port }

Write-Host '==> stopping middleware'
foreach ($port in 8858, 5672, 15672, 8091, 7091, 8848, 9848, 6379) { Stop-Port -Port $port }

Write-Host ''
Write-Host '==> stopped (MySQL80 remains running; epmd may remain as a lightweight daemon)' -ForegroundColor Green
