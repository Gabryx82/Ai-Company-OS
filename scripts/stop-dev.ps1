<#
.SYNOPSIS
  Stops the AI Company OS stack that start-dev.ps1 started, and hands the database over to Linux.

.DESCRIPTION
  Stops what listens on the ports of the console (5173), the control plane (8081) and the AI Engine
  (8090); the windows start-dev.ps1 opened stay open, at their prompt. Then hands the database over
  (scripts\db-handoff.ps1 out; PHASE 39, ADR-049), so that Linux, started next on this PC, takes it.
  PostgreSQL keeps running in Docker Desktop.

  Run it before restarting into Linux. Closing the windows works too: the hidden process start-dev.ps1
  left hands the database over within a minute of the control plane stopping.

  -NoHandoff only stops the stack; so does any -Database other than aicompany.

.EXAMPLE
  .\scripts\stop-dev.ps1
#>
param(
  [string]$Database = "aicompany",
  [switch]$NoHandoff
)

$ErrorActionPreference = "Stop"

Write-Host "== Stopping AI Company OS" -ForegroundColor Cyan
foreach ($service in @(
    @{ Port = 5173; Name = "console" },
    @{ Port = 8081; Name = "control plane" },
    @{ Port = 8090; Name = "AI Engine" })) {
  $owners = @(Get-NetTCPConnection -State Listen -LocalPort $service.Port -ErrorAction SilentlyContinue |
      Select-Object -ExpandProperty OwningProcess -Unique)
  if ($owners.Count -eq 0) {
    Write-Host "   $($service.Name): not running"
    continue
  }
  foreach ($owner in $owners) { Stop-Process -Id $owner -Force -ErrorAction SilentlyContinue }
  Write-Host "   $($service.Name): stopped"
}

if ($NoHandoff -or $Database -ne "aicompany") { exit 0 }
Write-Host "== Database handoff to Linux" -ForegroundColor Cyan
& (Join-Path $PSScriptRoot "db-handoff.ps1") out -Database $Database
exit $LASTEXITCODE
