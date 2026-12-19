param([switch]$CheckOnly)
$ErrorActionPreference = 'Stop'
Import-Module "$PSHOME\Modules\Microsoft.PowerShell.Utility"
Import-Module "$PSHOME\Modules\CimCmdlets"
Set-Location -LiteralPath $PSScriptRoot

function Read-Settings($name) {
    $settings = @{}
    foreach ($line in Get-Content -Encoding UTF8 -LiteralPath $name) {
        if ($line -match '^([A-Za-z_]+)=(.+)$') { $settings[$Matches[1]] = $Matches[2].Trim() }
    }
    return $settings
}

$localConfig = Read-Settings 'gradle.local.properties'
$project = Read-Settings 'gradle.properties'
$env:JAVA_HOME = $localConfig.deployJavaHome
$env:GRADLE_USER_HOME = $localConfig.deployGradleHome
$dirs = foreach ($dir in @($localConfig.clientModsDir, $localConfig.serverModsDir)) {
    $folder = Get-Item -LiteralPath $dir
    if (!$folder.PSIsContainer -or $folder.Name -ne 'mods') { throw "无效 mods 目录 $dir" }
    $folder.FullName
}
if ($dirs[0] -eq $dirs[1]) { throw '请分别配置客户端和服务端目录' }
$name = "pixelstrike-$($project.mod_version).jar"
$source = Join-Path "$PSScriptRoot\build\libs" $name
Write-Host '开始构建 Pixel Strike，跳过原有的单端复制任务…'
& .\gradlew.bat --offline "-Dnet.minecraftforge.gradle.check.certs=false" build -x deployToClient --console=plain
if ($LASTEXITCODE -ne 0) { throw '构建失败，未部署。请检查上面的 Gradle 日志和本地依赖缓存。' }
$hash = (Get-FileHash -LiteralPath $source).Hash
$instance = Split-Path (Split-Path $dirs[0]) -Leaf
function Get-RunningGame {
    Get-CimInstance Win32_Process -Filter "Name='java.exe' OR Name='javaw.exe'" | Where-Object {
        ($_.CommandLine -match 'forgeclient' -and $_.CommandLine.Contains($instance)) -or
        $_.CommandLine -match 'forgeserver|win_args\.txt'
    }
}
$running = Get-RunningGame
if ($running) {
    Write-Host "检测到游戏或 Forge 服务端进程 $($running.ProcessId -join ', ')。请退出客户端，在服务端控制台输入 stop。"
}
if (!$CheckOnly) {
    # Only the newest successful deployment should run when both processes exit.
    $ticket = [guid]::NewGuid().ToString()
    $queueFile = Join-Path $PSScriptRoot ".gradle\pending-deployment.txt"
    [IO.File]::WriteAllText($queueFile, $ticket)
    while ($running) {
        Start-Sleep -Seconds 3
        if ([IO.File]::ReadAllText($queueFile) -ne $ticket) { Write-Host "已有更新的部署任务，本次退出。"; exit 0 }
        $running = Get-RunningGame
    }
}
$stamp = Get-Date -Format 'yyyyMMdd-HHmmss-fff'
$backup = Join-Path $PSScriptRoot "deploy-backups\$stamp"
$plan = for ($i=0; $i -lt 2; $i++) {
    $dir = $dirs[$i]
    $old = @(Get-ChildItem -LiteralPath $dir -File | Where-Object { $_.Name -match '^pixelstrike(?:-\d[\w.+-]*)?\.jar$' })
    if ($old.Count -gt 1) { throw "发现多个 Pixel Strike 包，请检查 $dir" }
    $target = Join-Path $dir $name
    $side = @('client','server')[$i]
    Write-Host "$side  $target"
    $previous = $null
    if ($old.Count) { $previous = $old[0].FullName }
    [pscustomobject]@{ Target=$target; Old=$previous; Backup=(Join-Path $backup $side); Stage="$target.$stamp.tmp"; Installed=$false; Removed=$false }
}
if ($CheckOnly) { Write-Host "检查完成，未复制。SHA256 $hash"; exit 0 }
try {
    foreach ($item in $plan) {
        Copy-Item -LiteralPath $source -Destination $item.Stage
        if ((Get-FileHash -LiteralPath $item.Stage).Hash -ne $hash) { throw '新包校验失败' }
        if ($item.Old) {
            New-Item -ItemType Directory -Path $item.Backup -Force | Out-Null
            Copy-Item -LiteralPath $item.Old -Destination $item.Backup
            $saved = Join-Path $item.Backup (Split-Path $item.Old -Leaf)
            if ((Get-FileHash -LiteralPath $saved).Hash -ne (Get-FileHash -LiteralPath $item.Old).Hash) { throw "备份校验失败" }
        }
    }
    foreach ($item in $plan) {
        if ($item.Old) {
            Remove-Item -LiteralPath $item.Old
            $item.Removed = $true
        }
        Move-Item -LiteralPath $item.Stage -Destination $item.Target
        $item.Installed = $true
        if ((Get-FileHash -LiteralPath $item.Target).Hash -ne $hash) { throw '安装校验失败' }
    }
} catch {
    foreach ($item in $plan) {
        if ($item.Installed) { Remove-Item -LiteralPath $item.Target -ErrorAction Continue }
        if ($item.Removed) { Copy-Item -LiteralPath (Join-Path $item.Backup (Split-Path $item.Old -Leaf)) -Destination $item.Old -ErrorAction Continue }
    }
    Write-Warning "部署失败，已尝试恢复旧包。请检查备份 $backup"
    throw
} finally {
    foreach ($item in $plan) { Remove-Item -LiteralPath $item.Stage -ErrorAction SilentlyContinue }
}
Write-Host "两端部署成功，已验证 SHA256 $hash" -ForegroundColor Green
if (Test-Path -LiteralPath $backup) { Write-Host "旧包备份 $backup" }
Write-Host '现在可以重新启动服务端和客户端。'
