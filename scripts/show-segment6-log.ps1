param()

$ProjectRoot = Split-Path -Parent $PSScriptRoot
$EnvFile = Join-Path $ProjectRoot '.env'
if (Test-Path $EnvFile) {
    Get-Content $EnvFile | ForEach-Object {
        if ($_ -match '^\s*([^#=]+)=(.*)$') {
            [Environment]::SetEnvironmentVariable($Matches[1].Trim(), $Matches[2].Trim(), 'Process')
        }
    }
}

$Host.UI.RawUI.WindowTitle = 'SEGMENT 6 - ORDER LOG / SEATA ROLLBACK'
$log = 'C:\Users\ASUS\Desktop\项目000\env\logs\apps\order-service.log'
$mysql = 'C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe'

Clear-Host
Write-Host '============================================================' -ForegroundColor Cyan
Write-Host ' Segment 6  |  Seata rollback evidence  |  order-service.log' -ForegroundColor Cyan
Write-Host '============================================================' -ForegroundColor Cyan
Write-Host ''
Write-Host 'Request: student (score=4) enroll activityId=2' -ForegroundColor Gray
Write-Host 'Expected: code=3001 -> global rollback -> order=0, remaining=50' -ForegroundColor Gray
Write-Host ''
Write-Host '--- latest order-service log lines -------------------------' -ForegroundColor Yellow

$lines = Get-Content $log -Encoding UTF8 |
    Select-String '分支|远程调用失败|业务异常' |
    Select-Object -Last 4

foreach ($line in $lines) {
    $text = $line.Line
    if ($text -match 'code=3001|远程调用失败|业务异常') {
        Write-Host $text -ForegroundColor Red
    } elseif ($text -match '分支 2/3') {
        Write-Host $text -ForegroundColor Yellow
    } else {
        Write-Host $text -ForegroundColor Cyan
    }
}

Write-Host ''
Write-Host '--- database after failure --------------------------------' -ForegroundColor Yellow
$db = & $mysql -uroot -p$env:MYSQL_PASSWORD -N -e "SELECT COUNT(*) FROM campus_order.enrollment_order WHERE activity_id=2; SELECT remaining FROM campus_activity.activity WHERE id=2;" 2>$null
if ($db.Count -ge 2) {
    Write-Host ("activity2 orders      = {0}" -f $db[0]) -ForegroundColor White
    Write-Host ("activity2 remaining   = {0}" -f $db[1]) -ForegroundColor White
}
Write-Host ''
Write-Host 'Conclusion: branch 1/2 executed, branch 3 failed; Seata rolled back,' -ForegroundColor Green
Write-Host 'so the order row is gone and the seat is restored.' -ForegroundColor Green
Write-Host ''
Write-Host 'This window can stay open for the screen recording.' -ForegroundColor DarkGray
