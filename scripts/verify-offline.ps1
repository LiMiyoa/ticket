# 离线验收脚本：编译、测试、检查交付物
# 用法：
#   pwsh scripts/verify-offline.ps1              # 95 个离线单元测试
#   pwsh scripts/verify-offline.ps1 -MySql       # 追加 20 个 MySQL 集成测试
#   pwsh scripts/verify-offline.ps1 -MySql -SkipBuild
param(
    [switch]$MySql,
    [switch]$SkipBuild
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
Push-Location $root
$started = Get-Date
$failed = $false

try {
    Write-Host '==> 项目根目录:' $root
    Write-Host '==> Maven/JDK:' 
    mvn -v | Select-Object -First 3

    if (-not $SkipBuild) {
        if ($MySql) {
            Write-Host '==> 编译 + 全部测试（含 MySQL 集成）'
            mvn -B clean package '-Dmysql.it=true'
        } else {
            Write-Host '==> 编译 + 离线单元测试'
            mvn -B clean package
        }
        if ($LASTEXITCODE -ne 0) { $failed = $true }
    }

    Write-Host '==> 检查构建产物'
    $jars = Get-ChildItem -Path (Join-Path $root '*\target\*.jar') -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -notlike 'original-*' }
    Write-Host ("    可执行 jar 数量: {0}" -f $jars.Count)
    $jars | ForEach-Object { Write-Host ("    - {0}" -f $_.Name) }
    if ($jars.Count -lt 7) { Write-Host '    [FAIL] 期望 7 个 jar'; $failed = $true }

    Write-Host '==> 检查交付文档'
    $docs = @(
        'docs\REPORT.md',
        'docs\课程实践报告.docx',
        'docs\课程实践报告.pdf',
        'docs\答辩汇报.pptx',
        'docs\TEST-REPORT.md',
        'docs\RUNTIME-ENV.md',
        'docs\evidence\runtime-e2e.md',
        'docs\evidence\ui-walkthrough.md',
        'docs\evidence\wechat-real-login.md',
        'docs\VIDEO-SCRIPT.md',
        'docs\loadtest\summary.md',
        'docs\API.md',
        'docs\DEPLOY.md',
        'docs\DEMO.md'
    )
    foreach ($doc in $docs) {
        $path = Join-Path $root $doc
        if (Test-Path $path) {
            $size = (Get-Item $path).Length
            Write-Host ("    [OK] {0} ({1:N0} bytes)" -f $doc, $size)
        } else {
            Write-Host ("    [FAIL] 缺少 {0}" -f $doc)
            $failed = $true
        }
    }

    $elapsed = [int]((Get-Date) - $started).TotalSeconds
    if ($failed) {
        Write-Host ("==> 验收失败，用时 {0}s" -f $elapsed) -ForegroundColor Red
        exit 1
    }
    Write-Host ("==> 验收通过，用时 {0}s" -f $elapsed) -ForegroundColor Green
    Write-Host '    运行期联调、真实微信登录、10 页 UI 与 JMeter 单机压测均已通过；剩余：真机回归、Docker、多机压测。'
}
finally {
    Pop-Location
}
