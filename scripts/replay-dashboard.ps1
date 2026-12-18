$ErrorActionPreference = "Stop"
$root = Resolve-Path (Join-Path $PSScriptRoot "..")
Push-Location $root
try {
  docker compose exec -T booking-order-service sh -c "if command -v curl >/dev/null 2>&1; then curl -sf -X POST http://localhost:8083/api/internal/replay-dashboard; else wget -qO- --post-data= http://localhost:8083/api/internal/replay-dashboard; fi"
  if ($LASTEXITCODE -ne 0) { throw "replay-dashboard failed ($LASTEXITCODE)" }
  Write-Host "Replay requested"
} finally {
  Pop-Location
}
