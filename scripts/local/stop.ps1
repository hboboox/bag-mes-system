# 停止 start.ps1 启动的后端与前端：先按记录的进程树结束，再清理仍在监听 8080 / 5173 的进程。
# 用法：powershell -ExecutionPolicy Bypass -File scripts\local\stop.ps1
param([int]$BackendPort = 8080, [int]$FrontendPort = 5173)
$state = Join-Path $env:LOCALAPPDATA 'bag-mes'
foreach ($name in 'backend', 'frontend') {
  $file = Join-Path $state "$name.pid"
  if (Test-Path $file) {
    $id = (Get-Content $file | Select-Object -First 1).Trim()
    if ($id) { & taskkill.exe /T /F /PID $id 2>$null | Out-Null }
    Remove-Item $file -Force
  }
}
foreach ($port in $BackendPort, $FrontendPort) {
  Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue |
    ForEach-Object { & taskkill.exe /T /F /PID $_.OwningProcess 2>$null | Out-Null }
}
Start-Sleep 1
foreach ($port in $BackendPort, $FrontendPort) {
  $busy = [bool](Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue)
  Write-Host ("端口 {0}: {1}" -f $port, $(if ($busy) { '仍被占用' } else { '已释放' }))
}
