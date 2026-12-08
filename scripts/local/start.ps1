# 本机后台启动后端（:8080）与前端（:5173），日志写到 %LOCALAPPDATA%\bag-mes\logs。
#   默认连接本机 MySQL（密码取用户级环境变量 MES_DB_PASSWORD）；
#   -H2 使用内存库（自动执行 01~04，重启即清空，无需 MySQL）。
# 用法：powershell -ExecutionPolicy Bypass -File scripts\local\start.ps1 [-H2]
param([switch]$H2, [int]$BackendPort = 8080, [int]$FrontendPort = 5173)
$ErrorActionPreference = 'Stop'
$root = (Resolve-Path "$PSScriptRoot\..\..").Path
$state = Join-Path $env:LOCALAPPDATA 'bag-mes'
$logs = Join-Path $state 'logs'
New-Item -ItemType Directory -Force $logs | Out-Null
$env:Path = [Environment]::GetEnvironmentVariable('Path', 'Machine') + ';' + [Environment]::GetEnvironmentVariable('Path', 'User')

function Test-Port([int]$port) { [bool](Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue) }
function Wait-Http([string]$url, [int]$seconds) {
  $deadline = (Get-Date).AddSeconds($seconds)
  while ((Get-Date) -lt $deadline) {
    try { $r = Invoke-WebRequest -UseBasicParsing -TimeoutSec 3 $url; if ($r.StatusCode -lt 500) { return $true } } catch {}
    Start-Sleep 2
  }
  return $false
}

if (Test-Port $BackendPort) { Write-Host "端口 $BackendPort 已被占用，先运行 stop.ps1"; exit 1 }
if (Test-Port $FrontendPort) { Write-Host "端口 $FrontendPort 已被占用，先运行 stop.ps1"; exit 1 }

# ---------- 后端 ----------
if ($H2) {
  $goal = "spring-boot:test-run -Dspring-boot.run.profiles=test"
} else {
  if (-not $env:MES_DB_PASSWORD) { $env:MES_DB_PASSWORD = [Environment]::GetEnvironmentVariable('MES_DB_PASSWORD', 'User') }
  if (-not $env:MES_DB_PASSWORD) { Write-Host '未设置用户级环境变量 MES_DB_PASSWORD；可改用 -H2 内存库启动'; exit 1 }
  $goal = 'spring-boot:run'
}
$backendLog = Join-Path $logs 'backend.log'
$backend = Start-Process -FilePath 'cmd.exe' -WindowStyle Hidden -PassThru -WorkingDirectory (Join-Path $root 'backend') `
  -ArgumentList '/c', "call `"$root\backend\mvnw.cmd`" -B -ntp $goal -Dspring-boot.run.arguments=--server.port=$BackendPort > `"$backendLog`" 2>&1"
Set-Content -Encoding ascii (Join-Path $state 'backend.pid') $backend.Id
Write-Host "后端启动中（$(if ($H2) {'H2 内存库'} else {'MySQL'})），日志 $backendLog"

# ---------- 前端 ----------
$frontendDir = Join-Path $root 'frontend'
if (-not (Test-Path (Join-Path $frontendDir 'node_modules'))) {
  Write-Host 'npm install ...'
  Push-Location $frontendDir; npm install --no-audit --no-fund | Out-Host; Pop-Location
}
$frontendLog = Join-Path $logs 'frontend.log'
$frontend = Start-Process -FilePath 'cmd.exe' -WindowStyle Hidden -PassThru -WorkingDirectory $frontendDir `
  -ArgumentList '/c', "npx vite --port $FrontendPort --strictPort > `"$frontendLog`" 2>&1"
Set-Content -Encoding ascii (Join-Path $state 'frontend.pid') $frontend.Id

# ---------- 就绪检查 ----------
$okBackend = Wait-Http "http://127.0.0.1:$BackendPort/api/work-orders" 180
$okFrontend = Wait-Http "http://localhost:$FrontendPort/" 60
Write-Host ("后端 http://localhost:{0}  {1}" -f $BackendPort, $(if ($okBackend) { '就绪' } else { '未就绪，请看 backend.log' }))
Write-Host ("前端 http://localhost:{0}  {1}" -f $FrontendPort, $(if ($okFrontend) { '就绪' } else { '未就绪，请看 frontend.log' }))
if (-not ($okBackend -and $okFrontend)) { exit 1 }
