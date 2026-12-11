﻿param()

$ProjectRoot = Split-Path -Parent $PSScriptRoot
$EnvFile = Join-Path $ProjectRoot '.env'
if (Test-Path $EnvFile) {
    Get-Content $EnvFile | ForEach-Object {
        if ($_ -match '^\s*([^#=]+)=(.*)$') {
            [Environment]::SetEnvironmentVariable($Matches[1].Trim(), $Matches[2].Trim(), 'Process')
        }
    }
}

$Host.UI.RawUI.WindowTitle = 'SEGMENT 6 - DB LIVE'

$mysql = 'C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe'
while ($true) {
    Clear-Host
    Write-Host '=== Segment 6 DB evidence (refresh every 3s) ===' -ForegroundColor Cyan
    Write-Host 'orders for activity 2 / remaining of activity 2'
    & $mysql -uroot -p$env:MYSQL_PASSWORD -N -e "SELECT COUNT(*) FROM campus_order.enrollment_order WHERE activity_id=2; SELECT remaining FROM campus_activity.activity WHERE id=2;" 2>$null
    Start-Sleep -Seconds 3
}
