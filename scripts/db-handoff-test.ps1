<#
.SYNOPSIS
  Tests scripts\db-handoff.ps1 against scripts/db-handoff.sh (PHASE 39, ADR-049) on throwaway databases.

.DESCRIPTION
  Two copies of the real database, ht_linux and ht_windows, play the two systems of the dual boot in
  the same PostgreSQL container: the PowerShell script is "windows", the bash script "linux", so every
  handoff crosses from one script to the other. Needs the aicompany-postgres container running and,
  for the linux side, bash. The real database is only read; every ht_* database and the temporary
  folder are removed at the end. Runs under PowerShell 7 on Linux.

.EXAMPLE
  pwsh scripts/db-handoff-test.ps1
#>
$ErrorActionPreference = "Stop"
$Ps1 = Join-Path $PSScriptRoot "db-handoff.ps1"
$Sh = Join-Path $PSScriptRoot "db-handoff.sh"
$Pg = "aicompany-postgres"
$T = Join-Path ([IO.Path]::GetTempPath()) ("ht-" + [Guid]::NewGuid().ToString("N").Substring(0, 8))
New-Item -ItemType Directory -Path $T | Out-Null
$LRoot = "/srv/aicos-test/gabry"
$WRoot = 'C:\Users\aicos-test'
$script:Failed = $false
$env:AICOS_HOME = $T  # USERPROFILE does not exist on Linux

function Ok([string]$Text) { Write-Host "  ok  $Text" -ForegroundColor Green }
function Ko([string]$Text) { Write-Host "  KO  $Text" -ForegroundColor Red; $script:Failed = $true }
function Expect($Want, $Got, [string]$Text) { if ("$Want" -eq "$Got") { Ok $Text } else { Ko "$Text (expected $Want, got $Got)" } }
function Sql([string]$Db, [string]$Query) { (& docker exec $Pg psql -X -At -U aicompany -d $Db -c $Query) -join "`n" }
function Gen { (Get-Content (Join-Path $T "aicompany.meta") | Where-Object { $_ -like "generation=*" }) -replace "generation=", "" }
function Writer { (Get-Content (Join-Path $T "aicompany.meta") | Where-Object { $_ -like "writer=*" }) -replace "writer=", "" }

function Win {
  $env:AICOS_HANDOFF_DIR = $T; $env:AICOS_HANDOFF_HOST = "windows"; $env:AICOS_HANDOFF_ROOT = $WRoot
  $out = & pwsh -NoProfile -File $Ps1 @args -Database ht_windows 2>&1
  $code = $LASTEXITCODE
  $out | ForEach-Object { Write-Host "     | $_" -ForegroundColor DarkGray }
  return $code
}

function Lin {
  $env:AICOS_HANDOFF_DIR = $T; $env:AICOS_HANDOFF_HOST = "linux"; $env:AICOS_HANDOFF_ROOT = $LRoot; $env:POSTGRES_DB = "ht_linux"
  $out = & bash $Sh @args 2>&1
  $code = $LASTEXITCODE
  Remove-Item Env:POSTGRES_DB
  $out | ForEach-Object { Write-Host "     | $_" -ForegroundColor DarkGray }
  return $code
}

function Remove-TestDatabases {
  foreach ($d in (Sql postgres "select datname from pg_database where datname like 'ht\_%'") -split "`n") {
    if ($d) { Sql postgres "drop database $d" | Out-Null }
  }
}

try {
  Remove-TestDatabases
  Write-Host "== two copies of aicompany"
  & docker exec $Pg sh -c "pg_dump -U aicompany --no-owner --exclude-table-data=auth_sessions -f /tmp/ht-source.sql aicompany"
  foreach ($d in "ht_linux", "ht_windows") {
    Sql postgres "create database $d" | Out-Null
    & docker exec $Pg psql -X -q -U aicompany -d $d -f /tmp/ht-source.sql | Out-Null
  }
  & docker exec $Pg rm -f /tmp/ht-source.sql
  Sql ht_windows "update projects set workspace_path = 'C:\Users\aicos-test\AI-Company-Projects\p' || id" | Out-Null
  Sql ht_windows "update projects set workspace_path = 'D:\elsewhere\kept' where id = (select max(id) from projects)" | Out-Null
  $P = Sql ht_windows "select count(*) from projects"
  $First = Sql ht_windows "select min(id) from projects"

  Write-Host "== 1. Windows hands over first"
  Expect 0 (Win out) "out succeeds"
  Expect 1 (Gen) "handoff 1"
  Expect windows (Writer) "written by windows"
  Expect $WRoot ((Get-Content (Join-Path $T "aicompany.meta") | Where-Object { $_ -like "root=*" }) -replace "root=", "") "the Windows root recorded"
  $bytes = [IO.File]::ReadAllBytes((Join-Path $T "aicompany.meta"))
  Expect $false (($bytes -contains 13) -or ($bytes[0] -eq 0xEF)) "meta written with LF and no BOM"

  Write-Host "== 2. Linux takes it"
  Expect 0 (Lin in) "in succeeds"
  Expect "$LRoot/AI-Company-Projects/p$First" (Sql ht_linux "select workspace_path from projects where id = $First") "folder moved under the Linux root"
  Expect 'D:\elsewhere\kept' (Sql ht_linux "select workspace_path from projects where id = (select max(id) from projects)") "a folder outside the root is left alone"

  Write-Host "== 3. Linux changes and hands over; Windows takes it"
  Sql ht_linux "update projects set name = name || ' (l)' where id = $First" | Out-Null
  Expect 0 (Lin out) "Linux out"
  Expect 0 (Win in) "Windows in"
  Expect 1 (Sql ht_windows "select count(*) from projects where name like '% (l)'") "the change arrived"
  Expect "C:\Users\aicos-test\AI-Company-Projects\p$First" (Sql ht_windows "select workspace_path from projects where id = $First") "folder moved back under the Windows root"
  Expect $P (Sql ht_windows "select count(*) from projects") "same number of projects"
  Expect 1 (Sql postgres "select count(*) from pg_database where datname like 'ht\_windows\_prev\_%'") "the previous database kept as a copy"

  Write-Host "== 4. nothing new, nothing handed over"
  $g = Gen
  Sql ht_windows "update app_users set last_login_at = now(), version = version + 1, updated_at = now()" | Out-Null
  Sql ht_windows "insert into security_events (type, principal, detail) select type, principal, 'test' from security_events limit 1" | Out-Null
  Expect 0 (Win out) "out succeeds"
  Expect $g (Gen) "no new handoff for a sign-in"

  Write-Host "== 5. conflict"
  Sql ht_windows "update projects set name = name || ' (w)' where id = $First" | Out-Null
  Sql ht_linux "update tasks set title = title || ' (l2)' where id = (select min(id) from tasks)" | Out-Null
  Expect 0 (Lin out) "Linux hands over"
  Expect 3 (Win in) "Windows in: conflict (exit 3)"
  Expect 1 (Sql ht_windows "select count(*) from projects where name like '% (w)'") "the local database untouched"
  Expect 3 (Win out) "Windows out: conflict (exit 3)"
  Expect linux (Writer) "the handoff from Linux not overwritten"
  Expect 1 @(Get-ChildItem $T -Filter "conflict-windows-*.sql").Count "Windows's dump kept aside"
  Win status | Out-Null

  Write-Host "== 6. keep-local, then use-shared on the other side"
  Expect 0 (Win keep-local) "keep-local succeeds"
  Expect windows (Writer) "the handoff is now Windows's"
  Expect 1 @(Get-ChildItem $T -Filter "replaced-*-linux.sql").Count "the replaced handoff kept as a file"
  Sql ht_linux "update projects set name = name || ' (l3)' where id = $First" | Out-Null
  Expect 3 (Lin in) "Linux in: conflict (it changed too)"
  Expect 0 (Lin use-shared) "Linux use-shared"
  Expect 1 (Sql ht_linux "select count(*) from projects where name like '% (w)'") "Windows's change on Linux"
  Expect 0 (Sql ht_linux "select count(*) from tasks where title like '% (l2)'") "Linux's change set aside"

  Write-Host "== 7. a damaged handoff is refused"
  Sql ht_linux "update projects set name = name || ' (z)' where id = $First" | Out-Null
  Expect 0 (Lin out) "Linux hands over"
  Add-Content -Path (Join-Path $T "aicompany.sql") -Value "-- damaged"
  $before = Sql ht_windows "select name from projects where id = $First"
  Expect 1 (Win in) "refused (exit 1)"
  Expect $before (Sql ht_windows "select name from projects where id = $First") "Windows's database untouched"
  Expect 0 (Lin keep-local) "Linux hands over again"

  Write-Host "== 8. no import while the database is in use"
  & docker exec -d $Pg psql -U aicompany -d ht_windows -c "select pg_sleep(8)"
  Start-Sleep -Seconds 1
  Expect 1 (Win in) "refused (exit 1)"
  Expect 0 (Sql postgres "select count(*) from pg_database where datname = 'ht_windows_handoff'") "no temporary database left"
  Start-Sleep -Seconds 8
  Expect 0 (Win in) "taken once the database is free"
  Expect 1 (Sql ht_windows "select count(*) from projects where name like '% (z)'") "Linux's change arrived"

  Write-Host "== 9. watch"
  $listener = [System.Net.Sockets.TcpListener]::new([System.Net.IPAddress]::Loopback, 0)
  $listener.Start()
  $port = $listener.LocalEndpoint.Port
  $g0 = [int](Gen)
  $env:AICOS_BACKEND_PORT = "$port"; $env:AICOS_HANDOFF_INTERVAL = "2"
  $env:AICOS_HANDOFF_DIR = $T; $env:AICOS_HANDOFF_HOST = "windows"; $env:AICOS_HANDOFF_ROOT = $WRoot
  $watch = Start-Process pwsh -ArgumentList "-NoProfile", "-File", $Ps1, "watch", "-Database", "ht_windows" -PassThru `
    -RedirectStandardOutput (Join-Path $T "watch.log") -RedirectStandardError (Join-Path $T "watch.err")
  Remove-Item Env:AICOS_BACKEND_PORT, Env:AICOS_HANDOFF_INTERVAL
  Sql ht_windows "update projects set name = name || ' (v1)' where id = $First" | Out-Null
  Start-Sleep -Seconds 8
  Expect ($g0 + 1) (Gen) "handed over while running"
  Sql ht_windows "update projects set name = name || ' (v2)' where id = $First" | Out-Null
  $listener.Stop()
  if (-not $watch.WaitForExit(20000)) { Ko "watch still running"; $watch.Kill() } else { Ok "watch stopped with the control plane" }
  Expect ($g0 + 2) (Gen) "the last change handed over at the stop"
} finally {
  Remove-TestDatabases
  Remove-Item -LiteralPath $T -Recurse -Force -ErrorAction SilentlyContinue
}
Write-Host ""
if ($script:Failed) { Write-Host "RESULT: FAILED"; exit 1 } else { Write-Host "RESULT: all passed"; exit 0 }
