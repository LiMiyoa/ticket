param(
    [ValidateSet('Check', 'Ticket', 'Activity2Order', 'LowCredit', 'NoShow')]
    [string]$Stage = 'Check'
)

$ErrorActionPreference = 'Stop'
$ProjectRoot = Split-Path -Parent $PSScriptRoot
$EnvFile = Join-Path $ProjectRoot '.env'
if (Test-Path $EnvFile) {
    Get-Content $EnvFile | ForEach-Object {
        if ($_ -match '^\s*([^#=]+)=(.*)$') {
            [Environment]::SetEnvironmentVariable($Matches[1].Trim(), $Matches[2].Trim(), 'Process')
        }
    }
}
$Gateway = 'http://127.0.0.1:8080'

function Login {
    param([string]$Username)
    $body = @{ username = $Username; password = $env:DEMO_PASSWORD } | ConvertTo-Json
    return Invoke-RestMethod -Uri "$Gateway/api/user/login/account" -Method Post `
        -ContentType 'application/json' -Body $body
}

function AuthHeader {
    param($LoginResult)
    return @{ Authorization = "Bearer $($LoginResult.data.token)" }
}

function StudentState {
    $login = Login -Username 'student'
    $headers = AuthHeader $login
    $me = Invoke-RestMethod -Uri "$Gateway/api/user/me" -Headers $headers
    $credit = Invoke-RestMethod -Uri "$Gateway/api/credit/my" -Headers $headers
    $orders = Invoke-RestMethod -Uri "$Gateway/api/order/my?page=1&size=50" -Headers $headers
    return @{
        Login = $login
        Headers = $headers
        UserId = $me.data.id
        Score = $credit.data.score
        Orders = $orders.data
    }
}

switch ($Stage) {
    'Check' {
        $s = StudentState
        $a1 = Invoke-RestMethod -Uri "$Gateway/api/activity/detail/1"
        $a2 = Invoke-RestMethod -Uri "$Gateway/api/activity/detail/2"
        Write-Host ("student id={0} score={1} orders={2}" -f $s.UserId, $s.Score, $s.Orders.total)
        Write-Host ("activity1 remaining={0}/{1} hot={2} minCredit={3}" -f `
            $a1.data.remaining, $a1.data.capacity, $a1.data.isHot, $a1.data.minCredit)
        Write-Host ("activity2 remaining={0}/{1} hot={2} minCredit={3}" -f `
            $a2.data.remaining, $a2.data.capacity, $a2.data.isHot, $a2.data.minCredit)
        foreach ($p in 8080, 8081, 8082, 8083, 8084, 8090) {
            try {
                $h = Invoke-RestMethod "http://127.0.0.1:$p/actuator/health" -TimeoutSec 5
                Write-Host ("port {0}: {1}" -f $p, $h.status)
            } catch {
                Write-Host ("port {0}: FAIL" -f $p)
            }
        }
    }

    'Ticket' {
        $s = StudentState
        $pending = @($s.Orders.records | Where-Object { $_.status -eq 'PENDING_CHECKIN' })
        if ($pending.Count -eq 0) {
            throw 'No PENDING_CHECKIN order. Record the student enrollment first.'
        }
        $order = $pending[0]
        Write-Host ("order={0} activity={1} status={2}" -f $order.id, $order.activityTitle, $order.status)
        Write-Host ("ticket={0}" -f $order.ticketCode)
        Set-Clipboard -Value $order.ticketCode
        Write-Host 'Ticket copied to clipboard.'
    }

    'Activity2Order' {
        $s = StudentState
        $existing = @($s.Orders.records | Where-Object { $_.activityId -eq 2 })
        if ($existing.Count -gt 0) {
            Write-Host ("activity2 order already exists: id={0} status={1} ticket={2}" -f `
                $existing[0].id, $existing[0].status, $existing[0].ticketCode)
            break
        }
        $body = @{ activityId = 2 } | ConvertTo-Json
        $result = Invoke-RestMethod -Uri "$Gateway/api/order/enroll" -Method Post `
            -Headers $s.Headers -ContentType 'application/json' -Body $body
        Write-Host ("enroll activity2: code={0} message={1}" -f $result.code, $result.message)
        $after = StudentState
        Write-Host ("student score={0} total orders={1}" -f $after.Score, $after.Orders.total)
        $order = @($after.Orders.records | Where-Object { $_.activityId -eq 2 })[0]
        if ($order) {
            Write-Host ("activity2 order={0} status={1} ticket={2}" -f $order.id, $order.status, $order.ticketCode)
        }
    }

    'LowCredit' {
        $s = StudentState
        if ($s.Score -le 4) {
            Write-Host ("student score already {0}" -f $s.Score)
            break
        }
        $amount = [int]$s.Score - 4
        $body = @{
            userId = $s.UserId
            amount = $amount
            bizType = 'DEMO'
            remark = 'demo-low-credit'
        } | ConvertTo-Json
        $result = Invoke-RestMethod -Uri 'http://127.0.0.1:8083/inner/credit/deduct' -Method Post `
            -ContentType 'application/json' -Body $body
        Write-Host ("deduct {0} points: code={1} message={2}" -f $amount, $result.code, $result.message)
        $after = StudentState
        Write-Host ("student score={0} (expected 4)" -f $after.Score)
    }

    'NoShow' {
        $admin = Login -Username 'admin'
        $headers = AuthHeader $admin
        $result = Invoke-RestMethod -Uri "$Gateway/api/order/noshow/judge?activityId=2&force=true" `
            -Method Post -Headers $headers -ContentType 'application/json' -Body '{}'
        Write-Host ("no-show judge: code={0} message={1}" -f $result.code, $result.message)
        $s = StudentState
        Write-Host ("student score={0}" -f $s.Score)
    }
}
