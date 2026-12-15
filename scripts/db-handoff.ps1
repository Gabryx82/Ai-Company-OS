<#
.SYNOPSIS
  Hands the AI Company OS database over between Windows and Linux on the same PC (PHASE 39, ADR-049).

.DESCRIPTION
  The two systems of a dual boot never run at the same time, and each has its own PostgreSQL. The one
  that stops hands its database over in %USERPROFILE%\.aicos\handoff (AICOS_HOME\handoff), which Linux
  reads on this same disk; the one that starts takes it back before its control plane opens the
  database. scripts/db-handoff.sh does the same on Linux; both run scripts/db-handoff-pg.sh inside the
  PostgreSQL container, so the dump and its fingerprint are the same on both systems.

    in          before the control plane starts: take the handoff if it is newer
    out         hand the database over, if it changed since the last exchange
    watch       while the control plane runs: out every minute, and once more when it stops
    status      what each side holds
    use-shared  after a conflict: take the handoff; this database stays as a copy
    keep-local  after a conflict: hand this database over; the other one stays as a file

  Project folders under the other system's root (/mnt/windows/Users/<you> on Linux) are moved under
  this one's (the folder that holds AICOS_HOME, %USERPROFILE% by default; AICOS_HANDOFF_ROOT wins).

  Exit codes: 0 done or nothing to do, 3 conflict (nothing was changed), 1 error.

.EXAMPLE
  .\scripts\db-handoff.ps1 status
#>
param(
  [Parameter(Position = 0)]
  [ValidateSet("in", "out", "watch", "status", "use-shared", "keep-local")]
  [string]$Action = "status",
  [string]$Database = $(if ($env:POSTGRES_DB) { $env:POSTGRES_DB } else { "aicompany" }),
  [int]$Interval = $(if ($env:AICOS_HANDOFF_INTERVAL) { [int]$env:AICOS_HANDOFF_INTERVAL } else { 60 })
)

$ErrorActionPreference = "Stop"
$HostName = if ($env:AICOS_HANDOFF_HOST) { $env:AICOS_HANDOFF_HOST } else { "windows" }
$AicosHome = if ($env:AICOS_HOME) { $env:AICOS_HOME } else { Join-Path $env:USERPROFILE ".aicos" }
$Dir = if ($env:AICOS_HANDOFF_DIR) { $env:AICOS_HANDOFF_DIR } else { Join-Path $AicosHome "handoff" }
$Root = if ($env:AICOS_HANDOFF_ROOT) { $env:AICOS_HANDOFF_ROOT } else { Split-Path -Parent $AicosHome }
$Root = $Root.TrimEnd('\', '/')
$Pg = if ($env:AICOS_POSTGRES_CONTAINER) { $env:AICOS_POSTGRES_CONTAINER } else { "aicompany-postgres" }
$PgUser = if ($env:POSTGRES_USER) { $env:POSTGRES_USER } else { "aicompany" }
$Port = if ($env:AICOS_BACKEND_PORT) { [int]$env:AICOS_BACKEND_PORT } else { 8081 }
$Keep = 3
$W = "/tmp/aicos-handoff"
$Dump = Join-Path $Dir "aicompany.sql"
$Meta = Join-Path $Dir "aicompany.meta"
$State = Join-Path $Dir "state-$HostName.meta"
$Utf8 = New-Object System.Text.UTF8Encoding $false
$script:Locked = $false
$script:NativeExit = 0

function Say([string]$Text) { Write-Host "   $Text" }

function Fail([string]$Text) {
  Write-Host "db-handoff: $Text" -ForegroundColor Red
  exit 1
}

function Get-Now { return (Get-Date).ToString("yyyy-MM-ddTHH:mm:sszzz") }

function Invoke-Native([string]$File, [string[]]$Arguments) {
  # Under Windows PowerShell 5.1 a native command's stderr becomes an error record as soon as its
  # output is captured, and ErrorActionPreference=Stop would end the script on the first one: native
  # commands are judged by their exit code ($script:NativeExit), their stderr is only shown.
  # Windows PowerShell 5.1 also drops empty arguments: callers never pass one.
  $saved = $ErrorActionPreference
  $ErrorActionPreference = "Continue"
  try {
    $out = & $File @Arguments 2>&1
    $script:NativeExit = $LASTEXITCODE
  } finally {
    $ErrorActionPreference = $saved
  }
  foreach ($line in $out) {
    if ($line -is [System.Management.Automation.ErrorRecord]) { Write-Host "   $line" } else { "$line" }
  }
}

function Invoke-Ct {
  # The helper inside the container; returns its output as one trimmed string.
  $lines = @(Invoke-Native "docker" (@("exec", "-e", "PGUSER=$PgUser", $Pg, "sh", "$W/pg.sh") + $args))
  return ($lines -join "`n").Trim()
}

function Initialize-Container {
  # $false when the container is not running; otherwise waits for PostgreSQL and installs the helper.
  $running = (@(Invoke-Native "docker" @("inspect", "-f", "{{.State.Running}}", $Pg)) -join "").Trim()
  if ($script:NativeExit -ne 0 -or $running -ne "true") { return $false }
  for ($i = 0; $i -lt 30; $i++) {
    Invoke-Native "docker" @("exec", $Pg, "pg_isready", "-q", "-U", $PgUser) | Out-Null
    if ($script:NativeExit -eq 0) { break }
    Start-Sleep -Seconds 1
  }
  if ($script:NativeExit -ne 0) { Fail "PostgreSQL ($Pg) is not ready" }
  Invoke-Native "docker" @("exec", $Pg, "mkdir", "-p", $W) | Out-Null
  # A Windows checkout gives the helper CRLF line endings, which sh refuses: it is sent with LF.
  $helper = [IO.File]::ReadAllText((Join-Path $PSScriptRoot "db-handoff-pg.sh")) -replace "`r`n", "`n"
  $tmp = Join-Path ([IO.Path]::GetTempPath()) "aicos-db-handoff-pg.sh"
  [IO.File]::WriteAllText($tmp, $helper, $Utf8)
  Invoke-Native "docker" @("cp", $tmp, "${Pg}:$W/pg.sh") | Out-Null
  $copied = $script:NativeExit
  Remove-Item -LiteralPath $tmp -Force -ErrorAction SilentlyContinue
  if ($copied -ne 0) { Fail "cannot copy the helper into $Pg" }
  return $true
}

function Get-Meta([string]$Path, [string]$Key) {
  if (-not (Test-Path -LiteralPath $Path)) { return "" }
  $value = ""
  foreach ($line in [IO.File]::ReadAllLines($Path)) {
    $line = $line.TrimStart([char]0xFEFF).TrimEnd("`r")
    if ($line.StartsWith("$Key=")) { $value = $line.Substring($Key.Length + 1) }
  }
  return $value
}

function Move-File([string]$From, [string]$To) {
  if (Test-Path -LiteralPath $To) { [IO.File]::Delete($To) }
  [IO.File]::Move($From, $To)
}

function Set-Meta([string]$Path, [string[]]$Lines) {
  # LF and no BOM, as Linux writes them; written beside the file, then moved over it.
  $tmp = "$Path.tmp-$HostName"
  [IO.File]::WriteAllText($tmp, (($Lines -join "`n") + "`n"), $Utf8)
  Move-File $tmp $Path
}

function Enter-Lock {
  try { [IO.Directory]::CreateDirectory($Dir) | Out-Null } catch { Fail "cannot write in $Dir" }
  $lock = Join-Path $Dir ".lock"
  for ($i = 0; $i -lt 60; $i++) {
    try {
      New-Item -ItemType Directory -Path $lock -ErrorAction Stop | Out-Null
      $script:Locked = $true
      return
    } catch {
      # a lock older than 15 minutes was left by a system switched off halfway
      $item = Get-Item -LiteralPath $lock -ErrorAction SilentlyContinue
      if ($item -and $item.LastWriteTime -lt (Get-Date).AddMinutes(-15)) {
        Remove-Item -LiteralPath $lock -Recurse -Force -ErrorAction SilentlyContinue
      } else {
        Start-Sleep -Seconds 1
      }
    }
  }
  Fail "a handoff is already running ($lock)"
}

function Exit-Conflict([string]$Writer, [int]$Generation, [string]$At) {
  Write-Host @"
db-handoff: CONFLICT -- nothing was changed.
   This database ($HostName) has changes that were never handed over, and $Writer handed over its own
   (handoff $Generation, $At) after the two last exchanged it. Keep one of the two, with the control plane stopped:
     .\scripts\db-handoff.ps1 use-shared   take the database from $Writer; this one stays as a copy (${Database}_prev_...)
     .\scripts\db-handoff.ps1 keep-local   hand this database over; the one from $Writer stays as a file in $Dir
"@ -ForegroundColor Yellow
  exit 3
}

function Invoke-In([bool]$Force) {
  if (-not (Initialize-Container)) { Fail "PostgreSQL ($Pg) is not running" }
  Enter-Lock
  if (-not (Test-Path -LiteralPath $Meta)) { Say "no handoff yet: nothing to take"; return }
  $gen = [int](Get-Meta $Meta "generation")
  $writer = Get-Meta $Meta "writer"
  $at = Get-Meta $Meta "written_at"
  $from = Get-Meta $Meta "root"
  if (-not $from) { $from = "-" }
  $lgen = [int](Get-Meta $State "generation")
  $lfp = Get-Meta $State "fingerprint"
  if (-not $Force) {
    if ($gen -le $lgen) { Say "up to date (handoff $gen)"; return }
    if ($lfp) {
      $now = Invoke-Ct fingerprint $Database
      if ($script:NativeExit -ne 0) { Fail "cannot read the database $Database" }
      if ($now -and $now -ne $lfp) { Exit-Conflict $writer $gen $at }
    } else {
      Invoke-Ct exists $Database | Out-Null
      if ($script:NativeExit -eq 0) { Say "first handoff on this system: its database stays as a copy" }
    }
  }
  Invoke-Ct in-use $Database | Out-Null
  if ($script:NativeExit -eq 0) { Fail "the database $Database is in use: stop the control plane first (nothing was changed)" }
  Invoke-Native "docker" @("cp", $Dump, "${Pg}:$W/in.sql") | Out-Null
  if ($script:NativeExit -ne 0) { Fail "cannot copy the handoff into $Pg" }
  if ((Invoke-Ct sha "$W/in.sql") -ne (Get-Meta $Meta "sha256")) {
    Fail "the handoff file does not match its description (incomplete?): nothing was changed"
  }
  $loaded = Invoke-Ct load "${Database}_handoff" "$W/in.sql" $from $Root
  if ($script:NativeExit -ne 0) { Fail "the handoff could not be restored: nothing was changed" }
  Invoke-Native "docker" @("exec", $Pg, "rm", "-f", "$W/in.sql") | Out-Null
  $moved, $fp = $loaded -split ' ', 2
  $prev = Invoke-Ct swap $Database "${Database}_handoff" $Keep
  if ($script:NativeExit -ne 0) {
    Invoke-Ct drop "${Database}_handoff" | Out-Null
    Fail "the database $Database is in use: stop the control plane first (nothing was changed)"
  }
  Set-Meta $State @("generation=$gen", "fingerprint=$fp", "at=$(Get-Now)")
  if ($prev) { Say "the previous database stays as $prev" }
  Say "took handoff $gen from $writer ($at); project folders moved to ${Root}: $moved"
}

function Invoke-Out([bool]$Force) {
  if (-not (Initialize-Container)) { Say "PostgreSQL ($Pg) is not running: nothing to hand over"; return }
  Enter-Lock
  Invoke-Ct exists $Database | Out-Null
  if ($script:NativeExit -ne 0) { Fail "the database $Database does not exist" }
  $gen = [int](Get-Meta $Meta "generation")
  $writer = Get-Meta $Meta "writer"
  $at = Get-Meta $Meta "written_at"
  $lgen = [int](Get-Meta $State "generation")
  $lfp = Get-Meta $State "fingerprint"
  $dumped = Invoke-Ct dump $Database
  if ($script:NativeExit -ne 0) { Fail "the dump of $Database failed" }
  $fp, $sha = $dumped -split ' ', 2
  if (-not $Force -and $fp -eq $lfp) {
    if ($gen -gt $lgen) { Say "nothing new here; handoff $gen from $writer is newer and will be taken at the next start" }
    else { Say "nothing new to hand over (handoff $lgen)" }
    return
  }
  if (-not $Force -and $gen -gt $lgen) {
    $keep = Join-Path $Dir ("conflict-$HostName-" + $fp.Substring(0, 12) + ".sql")  # one copy per state of this database
    if (-not (Test-Path -LiteralPath $keep)) { Invoke-Native "docker" @("cp", "${Pg}:$W/out.sql", $keep) | Out-Null }
    Exit-Conflict $writer $gen $at
  }
  if ($gen -gt $lgen -and (Test-Path -LiteralPath $Dump)) {
    $replaced = Join-Path $Dir "replaced-$gen-$writer.sql"
    Copy-Item -LiteralPath $Dump -Destination $replaced -Force
    Say "the handoff it replaces stays as $replaced"
  }
  $next = [Math]::Max($gen, $lgen) + 1
  $tmp = "$Dump.tmp-$HostName"
  Invoke-Native "docker" @("cp", "${Pg}:$W/out.sql", $tmp) | Out-Null
  if ($script:NativeExit -ne 0) { Fail "cannot copy the dump out of $Pg" }
  if ((Get-FileHash -Algorithm SHA256 -LiteralPath $tmp).Hash.ToLowerInvariant() -ne $sha) {
    Fail "the copy of the dump is damaged: nothing handed over"
  }
  Move-File $tmp $Dump
  Set-Meta $Meta @("generation=$next", "writer=$HostName", "written_at=$(Get-Now)", "root=$Root", "sha256=$sha", "fingerprint=$fp")
  Set-Meta $State @("generation=$next", "fingerprint=$fp", "at=$(Get-Now)")
  Say "handed over (handoff $next)"
}

function Show-Status {
  if (-not (Initialize-Container)) { Fail "PostgreSQL ($Pg) is not running" }
  Enter-Lock
  $gen = Get-Meta $Meta "generation"
  $lgen = Get-Meta $State "generation"
  $lfp = Get-Meta $State "fingerprint"
  $now = Invoke-Ct fingerprint $Database
  Write-Host "   folder:        $Dir"
  if (Test-Path -LiteralPath $Meta) {
    Write-Host "   handoff:       $gen, from $(Get-Meta $Meta 'writer'), $(Get-Meta $Meta 'written_at')"
  } else {
    Write-Host "   handoff:       none yet"
  }
  Write-Host "   this system:   $HostName, last exchanged $(if ($lgen) { $lgen } else { 'nothing' })"
  if (-not $lfp) { Write-Host "   changes here:  unknown (never exchanged)" }
  elseif ($now -eq $lfp) { Write-Host "   changes here:  none" }
  else { Write-Host "   changes here:  yes, not handed over yet" }
  if ($gen -and [int]$gen -gt [int]$lgen) { Write-Host "   to take:       handoff $gen, at the next start" }
}

function Test-ControlPlane {
  $client = New-Object System.Net.Sockets.TcpClient
  try { $client.Connect("127.0.0.1", $Port); return $true } catch { return $false } finally { $client.Close() }
}

function Invoke-Watch {
  # Each handoff runs in its own process: a conflict or an error ends that run, not the watch.
  $powershell = (Get-Process -Id $PID).Path
  $run = @("-NoProfile", "-ExecutionPolicy", "Bypass", "-File", $PSCommandPath, "out", "-Database", $Database)
  $seen = $false
  $waited = 0
  while ($true) {
    Start-Sleep -Seconds $Interval
    if (Test-ControlPlane) {
      $seen = $true
      Invoke-Native $powershell $run
    } elseif ($seen) {
      Invoke-Native $powershell $run
      return
    } else {
      $waited += $Interval
      if ($waited -gt 900) { return }  # the control plane never came up
    }
  }
}

if (-not (Get-Command docker -ErrorAction SilentlyContinue)) { Fail "docker is not available" }
try {
  switch ($Action) {
    "in"         { Invoke-In $false }
    "out"        { Invoke-Out $false }
    "use-shared" { Invoke-In $true }
    "keep-local" { Invoke-Out $true }
    "status"     { Show-Status }
    "watch"      { Invoke-Watch }
  }
} finally {
  if ($script:Locked) { Remove-Item -LiteralPath (Join-Path $Dir ".lock") -Recurse -Force -ErrorAction SilentlyContinue }
}
exit 0
