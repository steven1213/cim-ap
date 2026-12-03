<#
.SYNOPSIS
  cim-ap 本地一键启动 / 停止 / 状态脚本（Windows PowerShell 5.1+）

.DESCRIPTION
  零注册表——项目按约定自动发现，新增项目无需改本脚本：
    后端：business/<名>/server/，端口读 src/main/resources/application.yml 的
          server.port，jar 取 target/ 下 *-server.jar（排除 sources/original）
    前端：business/<名>/web/package.json 存在即启用，端口取 dev 脚本里的
          --port（缺省回读 vite.config.ts 的 port）

.EXAMPLE
  .\scripts\dev.ps1 start                     # 启动全部（后端+前端）
  .\scripts\dev.ps1 start mes-ap iam-ap       # 只启动指定项目
  .\scripts\dev.ps1 start mes-ap -Be          # 只启动后端
  .\scripts\dev.ps1 start mes-ap -Fe          # 只启动前端
  .\scripts\dev.ps1 start -Disable mes-ap,approval-ap   # 临时禁用
  .\scripts\dev.ps1 stop / stop mes-ap / restart mes-ap
  .\scripts\dev.ps1 status
  .\scripts\dev.ps1 logs mes-ap be            # 跟踪日志（fe=前端）

.NOTES
  持久禁用：编辑 scripts/dev.conf 写 DISABLED="mes-ap approval-ap"
  JVM 限堆：dev.conf 里写 JAVA_OPTS="-Xms256m -Xmx1g"（默认 -Xms256m -Xmx768m），
  否则多后端并发启动会因默认堆过大互相挤爆（原生 OOM）
  服务后台运行，日志在 scripts/dev-logs/<项目>-{be,fe}.out.log / .err.log
  start/restart 会等待端口就绪后才报「✓」，进程提前退出立即报「✗」并输出日志尾部
#>
param(
  [Parameter(Position = 0)][string]$Cmd = 'status',
  [Parameter(Position = 1, ValueFromRemainingArguments = $true)][string[]]$Names,
  [switch]$Be,
  [switch]$Fe,
  [switch]$Force,
  [string[]]$Disable
)

$ErrorActionPreference = 'Stop'
$repoRoot = Split-Path -Parent $PSScriptRoot
$LogDir = Join-Path $PSScriptRoot 'dev-logs'
if (-not (Test-Path $LogDir)) { New-Item -ItemType Directory -Path $LogDir | Out-Null }

# 每个后端 JVM 的内存参数。默认堆 = 物理内存 1/4，多后端并发启动会互相挤爆（原生 OOM）。
# -XX:TieredStopAtLevel=1 关闭 C2 编译器：崩溃报告显示 OOM 全部发生在 C2 CompilerThread
# （Chunk::new 内存池），dev 环境只用 C1 编译即可，JIT 内存下降一个量级、启动更快。
# dev.conf 里写 JAVA_OPTS="..." 可整体覆盖。
$script:JavaOpts = @('-Xms256m', '-Xmx768m', '-XX:TieredStopAtLevel=1', '-XX:ReservedCodeCacheSize=128m')
# 启动后端口就绪验证的超时（秒）：后端首次跑 Flyway 迁移较慢
$BeTimeoutSec = 180
$FeTimeoutSec = 40
# 启动前要求系统剩余的虚拟内存提交配额（GB）：低于该值 JVM 会原生 OOM
$MinFreeCommitGB = 3

# ------------------------- 项目自动发现 -------------------------
$script:Projects = @()
$businessDir = Join-Path $repoRoot 'business'
Get-ChildItem -Path $businessDir -Directory | ForEach-Object {
  $name = $_.Name
  $srv = Join-Path $_.FullName 'server'
  if (-not (Test-Path $srv)) { return }

  # 后端端口：application.yml 的 server.port
  $yml = Join-Path $srv 'src\main\resources\application.yml'
  if (-not (Test-Path $yml)) { Write-Warning "跳过 $name：未找到 application.yml"; return }
  $raw = Get-Content $yml -Raw -Encoding UTF8
  # server: 与 port: 之间允许任意注释行（各 AP 的 yml 都带中文注释）
  $bePort = $null
  if ($raw -match '(?ms)^server:\s*\r?\n(?:\s*#[^\r\n]*\r?\n|\s*\r?\n)*\s+port:\s*(\d+)') { $bePort = $Matches[1] }
  if (-not $bePort) { Write-Warning "跳过 $name：未解析到 server.port"; return }

  # 后端 jar：target 下 *-server.jar（排除 sources/original，取最新）
  $jar = $null
  $targetDir = Join-Path $srv 'target'
  if (Test-Path $targetDir) {
    $jar = Get-ChildItem $targetDir -Filter '*-server.jar' -ErrorAction SilentlyContinue |
      Where-Object { $_.Name -notmatch 'sources|original' } |
      Sort-Object LastWriteTime -Descending | Select-Object -First 1
  }

  # 前端：web/package.json 存在即有前端，端口取 dev 脚本 --port，回读 vite.config.ts
  $feDir = '-'; $fePort = $null
  $web = Join-Path $_.FullName 'web'
  if (Test-Path (Join-Path $web 'package.json')) {
    $feDir = $web
    $pkgRaw = Get-Content (Join-Path $web 'package.json') -Raw -Encoding UTF8
    if ($pkgRaw -match '--port\s+(\d+)') { $fePort = $Matches[1] }
    if (-not $fePort -and (Test-Path (Join-Path $web 'vite.config.ts'))) {
      $vRaw = Get-Content (Join-Path $web 'vite.config.ts') -Raw -Encoding UTF8
      if ($vRaw -match '(?m)^\s*port:\s*(\d+)') { $fePort = $Matches[1] }
    }
  }

  $script:Projects += [pscustomobject]@{
    Name   = $name
    Jar    = $(if ($jar) { $jar.FullName } else { '' })
    JarStale = $(if ($jar) {
      $newest = Get-ChildItem $srv -Recurse -File -ErrorAction SilentlyContinue |
        Sort-Object LastWriteTime -Descending | Select-Object -First 1
      [bool]($newest -and $jar.LastWriteTime -lt $newest.LastWriteTime)
    } else { $false })
    BePort = [int]$bePort
    FeDir  = $feDir
    FePort = $(if ($fePort) { [int]$fePort } else { $null })
  }
}

# 持久化禁用清单（dev.conf）
$script:DisabledPersistent = @()
$Conf = Join-Path $PSScriptRoot 'dev.conf'
if (Test-Path $Conf) {
  foreach ($line in (Get-Content $Conf -Encoding UTF8)) {
    if ($line -match '^\s*DISABLED\s*=\s*"?\s*([^"\r\n]*?)\s*"?\s*$') {
      $script:DisabledPersistent = $Matches[1] -split '[\s,]+' | Where-Object { $_ }
    }
    if ($line -match '^\s*JAVA_OPTS\s*=\s*"?\s*(.+?)\s*"?\s*$') {
      $script:JavaOpts = $Matches[1] -split '\s+'
    }
  }
}

# ------------------------- 辅助函数 -------------------------
# PowerShell 5.1 Start-Process 在环境变量大小写重复（如 HTTPS_PROXY 与 https_proxy 并存）
# 时会抛「已添加项。字典中的关键字重复」——启动前临时移除小写副本，启动后恢复。
function Start-Detached {
  param([string]$Exe, [string[]]$ArgList, [string]$WorkingDir, [string]$OutLog, [string]$ErrLog)
  $removed = @()
  foreach ($k in @('HTTPS_PROXY', 'HTTP_PROXY', 'NO_PROXY', 'ALL_PROXY')) {
    $lo = $k.ToLower()
    $hi = [Environment]::GetEnvironmentVariable($k)
    $lv = [Environment]::GetEnvironmentVariable($lo)
    if ($hi -and $lv) {
      $removed += , @($lo, $lv)
      [Environment]::SetEnvironmentVariable($lo, $null)
    }
  }
  try {
    Start-Process $Exe -ArgumentList $ArgList -WorkingDirectory $WorkingDir `
      -WindowStyle Hidden -RedirectStandardOutput $OutLog -RedirectStandardError $ErrLog -PassThru
  } finally {
    foreach ($r in $removed) { [Environment]::SetEnvironmentVariable($r[0], $r[1]) }
  }
}

function Get-PortPid {
  param([int]$Port)
  $conn = Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue |
    Select-Object -First 1
  if ($conn) { $conn.OwningProcess } else { $null }
}
function Test-BeUp($p) { [bool](Get-PortPid -Port $p.BePort) }
function Test-FeUp($p) {
  if ($p.FeDir -eq '-' -or -not $p.FePort) { return $false }
  [bool](Get-PortPid -Port $p.FePort)
}
function Get-Targets {
  if ($Names) {
    foreach ($n in $Names) {
      $p = $Projects | Where-Object { $_.Name -eq $n }
      if (-not $p) {
        Write-Host "✗ 未知项目: $n（可选: $($Projects.Name -join ' ')）" -ForegroundColor Red
        exit 1
      }
      $p.Name
    }
  } else {
    $disAll = @(); if ($Disable) { $disAll = $Disable } else { $disAll = $DisabledPersistent }
    $Projects | Where-Object { $disAll -notcontains $_.Name } | ForEach-Object { $_.Name }
  }
}

# 启动前的提交配额检查：Windows malloc 按虚拟内存提交计费，物理内存有富余也会 OOM
function Test-CommitAvailable {
  if ($Force) { return $true }
  $os = Get-CimInstance Win32_OperatingSystem
  $freeGB = [math]::Round($os.FreeVirtualMemory / 1MB, 1)
  if ($freeGB -lt $MinFreeCommitGB) {
    Write-Host "✗ 系统虚拟内存提交配额仅剩 $freeGB GB（阈值 $MinFreeCommitGB GB）" -ForegroundColor Red
    Write-Host "  物理内存可能还有富余，但 Windows 按内存+页面文件计费，不足时 JVM/node 会原生 OOM。" -ForegroundColor Yellow
    Write-Host "  处理：①关闭其他大程序 ②加大页面文件（虚拟内存）③或用 -Force 跳过本检查强行启动" -ForegroundColor Yellow
    return $false
  }
  Write-Host "√ 提交配额检查通过（剩余 $freeGB GB）"
  return $true
}

function Start-One($p, $Phase) {
  if ($Phase -ne 'fe') {
    if (Test-BeUp $p) {
      Write-Host "· $($p.Name) 后端 :$($p.BePort) 已在运行，跳过"
    } elseif (-not $p.Jar) {
      Write-Host "✗ $($p.Name) 未找到构建产物 business/$($p.Name)/server/target/*-server.jar" -ForegroundColor Yellow
      Write-Host "  先构建: mvn -f business/$($p.Name)/server/pom.xml clean package"
    } else {
      if ($p.JarStale) {
        Write-Host "! $($p.Name) 的 jar 早于源码（改过代码但没重新打包），将用旧包启动" -ForegroundColor Yellow
        Write-Host "  建议先: mvn -f business/$($p.Name)/server/pom.xml clean package" -ForegroundColor Yellow
      }
      $out = Join-Path $LogDir "$($p.Name)-be.out.log"
      $err = Join-Path $LogDir "$($p.Name)-be.err.log"
      $sw = [Diagnostics.Stopwatch]::StartNew()
      $proc = Start-Detached 'java' ($script:JavaOpts + @('-jar', $p.Jar)) $repoRoot $out $err
      Write-Host "→ $($p.Name) 后端启动中 :$($p.BePort) (pid $($proc.Id)，等待端口就绪…)"
      $script:Pending += @{
        Name = $p.Name; Kind = 'be'; Proc = $proc; Port = $p.BePort
        OutLog = $out; ErrLog = $err; Sw = $sw
      }
    }
  }
  if ($Phase -ne 'be' -and $p.FeDir -ne '-') {
    if (Test-FeUp $p) {
      Write-Host "· $($p.Name) 前端 :$($p.FePort) 已在运行，跳过"
    } elseif (-not (Test-Path (Join-Path $p.FeDir 'node_modules'))) {
      Write-Host "✗ $($p.Name) 前端缺 node_modules，先执行: npm --prefix $($p.FeDir) install" -ForegroundColor Yellow
    } else {
      $out = Join-Path $LogDir "$($p.Name)-fe.out.log"
      $err = Join-Path $LogDir "$($p.Name)-fe.err.log"
      $sw = [Diagnostics.Stopwatch]::StartNew()
      $proc = Start-Detached 'npm.cmd' @('run', 'dev') $p.FeDir $out $err
      Write-Host "→ $($p.Name) 前端启动中 :$($p.FePort) (pid $($proc.Id)，等待端口就绪…)"
      $script:Pending += @{
        Name = $p.Name; Kind = 'fe'; Proc = $proc; Port = $p.FePort
        OutLog = $out; ErrLog = $err; Sw = $sw
      }
    }
  }
}

# 按阶段启动一批项目（'be' 或 'fe'），错峰 3 秒，并等待本阶段全部就绪
function Start-Phase {
  param([string[]]$Targets, [string]$Phase)
  $script:Pending = @()
  for ($i = 0; $i -lt $Targets.Count; $i++) {
    Start-One ($Projects | Where-Object { $_.Name -eq $Targets[$i] }) $Phase
    if ($i -lt $Targets.Count - 1) { Start-Sleep -Seconds 3 }
  }
  Wait-Pending
}

# 等待所有已启动进程的端口就绪才算成功；进程提前退出立即报失败并给出日志尾部。
function Wait-Pending {
  $deadline = [Diagnostics.Stopwatch]::StartNew()
  while ($script:Pending.Count -gt 0 -and $deadline.Elapsed.TotalSeconds -lt $BeTimeoutSec) {
    foreach ($item in @($script:Pending)) {
      $max = if ($item.Kind -eq 'be') { $BeTimeoutSec } else { $FeTimeoutSec }
      $pidOwner = Get-PortPid -Port $item.Port
      if ($pidOwner) {
        Write-Host "✓ $($item.Name) $($item.Kind.ToUpper()) 就绪 :$($item.Port)（$([math]::Round($item.Sw.Elapsed.TotalSeconds))s）"
        $script:Pending = @($script:Pending | Where-Object { $_ -ne $item })
      } elseif ($item.Proc.HasExited -or $item.Sw.Elapsed.TotalSeconds -gt $max) {
        Write-Host "✗ $($item.Name) $($item.Kind.ToUpper()) 启动失败 :$($item.Port)（端口 $max 秒内未就绪或进程已退出）" -ForegroundColor Red
        foreach ($f in @($item.ErrLog, $item.OutLog)) {
          if ((Test-Path $f) -and (Get-Item $f).Length -gt 0) {
            Write-Host "--- $($f | Split-Path -Leaf) 尾部 ---" -ForegroundColor DarkGray
            Get-Content $f -Tail 8 -Encoding UTF8 | ForEach-Object { Write-Host "  $_" -ForegroundColor DarkGray }
          }
        }
        $script:Pending = @($script:Pending | Where-Object { $_ -ne $item })
      }
    }
    if ($script:Pending.Count -gt 0) { Start-Sleep -Seconds 2 }
  }
  if ($script:Pending.Count -gt 0) {
    foreach ($item in $script:Pending) {
      Write-Host "✗ $($item.Name) $($item.Kind.ToUpper()) 等待超时 :$($item.Port)，请用 logs 命令查看日志" -ForegroundColor Red
    }
    $script:Pending = @()
  }
}

function Stop-One($p) {
  $stopped = $false
  foreach ($port in @($p.BePort, $p.FePort)) {
    if (-not $port) { continue }
    $procId = Get-PortPid -Port $port
    if ($procId) {
      Stop-Process -Id $procId -Force -Confirm:$false
      Write-Host "✓ $($p.Name) :$port 已停止 (pid $procId)"
      $stopped = $true
    }
  }
  if (-not $stopped) { Write-Host "· $($p.Name) 无运行进程" }
}

function Show-Status {
  $disAll = @(); if ($Disable) { $disAll = $Disable } else { $disAll = $DisabledPersistent }
  $rows = foreach ($p in $Projects) {
    $be = if (Test-BeUp $p) { '运行' } else { '停止' }
    $fe = if ($p.FeDir -eq '-') { '无' } elseif (Test-FeUp $p) { '运行' } else { '停止' }
    [pscustomobject]@{ 项目 = $p.Name; 后端 = $be; BE端口 = $p.BePort; 前端 = $fe; FE端口 = $p.FePort }
  }
  $rows | Format-Table -AutoSize
  $disText = if ($disAll) { $disAll -join ' ' } else { '无' }
  Write-Host "禁用清单: $disText（dev.conf 可持久配置；日志: $LogDir）"
}

# ------------------------- 主流程 -------------------------
switch ($Cmd) {
  'start' {
    $targets = @(Get-Targets)
    if (-not $targets -or $targets.Count -eq 0) { Write-Host '没有可启动的项目（全部被禁用）'; break }
    $suffix = ''; if ($Be) { $suffix = ' （仅后端）' }; if ($Fe) { $suffix = ' （仅前端）' }
    Write-Host "启动: $($targets -join ' ')$suffix"
    if (-not (Test-CommitAvailable)) { break }
    # 分阶段启动：先全部后端就绪再启动前端，削低并发 JVM+node 的提交配额峰值
    $phase = 'both'; if ($Be) { $phase = 'be' }; if ($Fe) { $phase = 'fe' }
    if ($phase -in @('both', 'be')) { Start-Phase $targets 'be' }
    if ($phase -in @('both', 'fe')) { Start-Phase $targets 'fe' }
  }
  'stop' {
    foreach ($n in (Get-Targets)) { Stop-One ($Projects | Where-Object { $_.Name -eq $n }) }
  }
  'restart' {
    $targets = @(Get-Targets)
    foreach ($n in $targets) { Stop-One ($Projects | Where-Object { $_.Name -eq $n }) }
    Start-Sleep -Seconds 2
    if (-not (Test-CommitAvailable)) { break }
    $phase = 'both'; if ($Be) { $phase = 'be' }; if ($Fe) { $phase = 'fe' }
    if ($phase -in @('both', 'be')) { Start-Phase $targets 'be' }
    if ($phase -in @('both', 'fe')) { Start-Phase $targets 'fe' }
  }
  'status' { Show-Status }
  'logs' {
    if (-not $Names) { Write-Host '用法: .\scripts\dev.ps1 logs <项目> [be|fe]' -ForegroundColor Red; break }
    $n = $Names[0]
    $side = if ($Names.Count -ge 2) { $Names[1] } else { 'be' }
    $f = Join-Path $LogDir "$n-$side.out.log"
    if (-not (Test-Path $f)) { Write-Host "日志不存在: $f" -ForegroundColor Red; break }
    Get-Content $f -Wait -Tail 50
  }
  default {
    Write-Host "未知命令: $Cmd。可用: start | stop | restart | status | logs（详见脚本头部注释）" -ForegroundColor Red
    exit 1
  }
}
