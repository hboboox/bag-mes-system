# 本机 MySQL 初始化：建库 bag_mes，按 01 → 02 → 03 → 04 执行脚本并核对 23 张表与种子数据。
# 密码只从环境变量 MES_DB_PASSWORD 读取（进程级或用户级），脚本不打印、不落盘。
# 用法：powershell -ExecutionPolicy Bypass -File scripts\local\init-db.ps1 [-User root] [-Port 3306] [-Database bag_mes]
param(
  [string]$User = $(if ($env:MES_DB_USERNAME) { $env:MES_DB_USERNAME } else { 'root' }),
  [int]$Port = 3306,
  [string]$Database = 'bag_mes',
  [string]$MySqlExe = ''
)
$ErrorActionPreference = 'Stop'
$root = Resolve-Path "$PSScriptRoot\..\.."
$db = Join-Path $root 'backend\src\main\resources\db'

if (-not $MySqlExe) {
  $cmd = Get-Command mysql.exe -ErrorAction SilentlyContinue
  if ($cmd) { $MySqlExe = $cmd.Source }
  else {
    $svc = Get-CimInstance Win32_Service | Where-Object { $_.PathName -match 'mysqld\.exe' } | Select-Object -First 1
    if ($svc -and $svc.PathName -match '"?([^"]*\\bin)\\mysqld\.exe') { $MySqlExe = Join-Path $Matches[1] 'mysql.exe' }
  }
}
if (-not $MySqlExe -or -not (Test-Path $MySqlExe)) { throw '找不到 mysql.exe，请用 -MySqlExe 指定' }

$dbPassword = $env:MES_DB_PASSWORD
if (-not $dbPassword) { $dbPassword = [Environment]::GetEnvironmentVariable('MES_DB_PASSWORD', 'User') }
if (-not $dbPassword) { throw '未设置 MES_DB_PASSWORD（用户级环境变量或当前进程）' }
$env:MYSQL_PWD = $dbPassword   # mysql 客户端从该变量读密码，不出现在命令行

function Invoke-Sql([string]$sql, [string]$database = '') {
  $cliArgs = @('-h', '127.0.0.1', '-P', "$Port", "-u$User", '--default-character-set=utf8mb4', '-N', '-B', '-e', $sql)
  if ($database) { $cliArgs += $database }
  $out = & $MySqlExe @cliArgs 2>&1
  if ($LASTEXITCODE -ne 0) { throw "SQL 执行失败：$out" }
  return $out
}

Write-Host "mysql: $MySqlExe  user=$User port=$Port db=$Database"
Write-Host ('server: ' + (Invoke-Sql 'SELECT VERSION()'))
Invoke-Sql "CREATE DATABASE IF NOT EXISTS ``$Database`` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci" | Out-Null

foreach ($f in '01_schema_scheduling', '02_schema_material_bom', '03_schema_closed_loop', '04_data_seed') {
  $path = Join-Path $db "$f.sql"
  Write-Host "执行 $f.sql"
  # 用文件句柄作标准输入，避免路径含中文时 source 命令或 PowerShell 管道转码出错
  $errFile = [IO.Path]::GetTempFileName()
  $p = Start-Process -FilePath $MySqlExe -NoNewWindow -Wait -PassThru `
    -ArgumentList @('-h', '127.0.0.1', '-P', "$Port", "-u$User", '--default-character-set=utf8mb4', $Database) `
    -RedirectStandardInput $path -RedirectStandardError $errFile -RedirectStandardOutput ([IO.Path]::GetTempFileName())
  if ($p.ExitCode -ne 0) { throw "$f.sql 失败：$(Get-Content -Raw $errFile)" }
}

$checks = [ordered]@{
  '表数量'   = @("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='$Database'", 23)
  '物料'     = @('SELECT COUNT(*) FROM mes_material', 77)
  'BOM'      = @('SELECT COUNT(*) FROM mes_bom', 92)
  '期初库存' = @('SELECT COUNT(*) FROM mes_material_stock', 64)
  '工单'     = @('SELECT COUNT(*) FROM work_order', 4)
  '工序'     = @('SELECT COUNT(*) FROM operation', 24)
  '设备'     = @('SELECT COUNT(*) FROM equipment', 7)
  '班次'     = @('SELECT COUNT(*) FROM shift', 57)
  '操作工'   = @('SELECT COUNT(*) FROM worker', 6)
}
$ok = $true
foreach ($k in $checks.Keys) {
  $actual = [int](Invoke-Sql $checks[$k][0] $Database)
  $expect = $checks[$k][1]
  $mark = if ($actual -ge $expect) { 'OK' } else { $ok = $false; 'FAIL' }
  Write-Host ("{0,-6} 期望 {1,3}  实际 {2,3}  {3}" -f $k, $expect, $actual, $mark)
}
Remove-Item Env:MYSQL_PWD
if (-not $ok) { throw '核对未通过' }
Write-Host '数据库初始化完成'
