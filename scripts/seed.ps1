$ErrorActionPreference = "Stop"
$Gateway = if ($env:GATEWAY_URL) { $env:GATEWAY_URL } else { "http://localhost:8080" }
$Keycloak = if ($env:KEYCLOAK_URL) { $env:KEYCLOAK_URL } else { "http://localhost:8081" }

function Get-Token($user, $pass) {
  $body = @{
    client_id  = "eventhub-direct"
    username   = $user
    password   = $pass
    grant_type = "password"
  }
  (Invoke-RestMethod -Method Post -Uri "$Keycloak/realms/eventhub/protocol/openid-connect/token" -Body $body).access_token
}

Write-Host "Seeding EventHub demo catalog event..."
$orgToken = Get-Token "organizer1" "org123"
$adminToken = Get-Token "admin" "admin123"

$eventBody = @{
  title       = "Seed Concert Rabat"
  description = "Seeded demo event"
  venue       = "Theatre Mohammed V"
  city        = "Rabat"
  category    = "music"
  startsAt    = (Get-Date).AddDays(30).ToUniversalTime().ToString("o")
  ticketTypes = @(
    @{ name = "Standard"; priceCents = 15000; capacity = 50 },
    @{ name = "VIP"; priceCents = 35000; capacity = 10 }
  )
} | ConvertTo-Json -Depth 5

$event = Invoke-RestMethod -Method Post -Uri "$Gateway/api/events" `
  -Headers @{ Authorization = "Bearer $orgToken" } -ContentType "application/json" -Body $eventBody

Invoke-RestMethod -Method Post -Uri "$Gateway/api/events/$($event.id)/submit" `
  -Headers @{ Authorization = "Bearer $orgToken" } | Out-Null

Invoke-RestMethod -Method Post -Uri "$Gateway/api/admin/events/$($event.id)/decision" `
  -Headers @{ Authorization = "Bearer $adminToken" } -ContentType "application/json" `
  -Body (@{ decision = "APPROVE" } | ConvertTo-Json) | Out-Null

Start-Sleep -Seconds 2
$published = Invoke-RestMethod -Uri "$Gateway/api/events/$($event.id)"
Write-Host "Seeded event id:" $published.id
Write-Host "Ticket types:" ($published.ticketTypes | ForEach-Object { "$($_.name)=$($_.id)" }) -join ", "
Write-Host "Seed OK"
