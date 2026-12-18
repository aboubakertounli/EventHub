$ErrorActionPreference = "Stop"
$Gateway = if ($env:GATEWAY_URL) { $env:GATEWAY_URL } else { "http://localhost:8080" }
$Keycloak = if ($env:KEYCLOAK_URL) { $env:KEYCLOAK_URL } else { "http://localhost:8081" }
$Sim = if ($env:PAYMENT_SIM_URL) { $env:PAYMENT_SIM_URL } else { "http://localhost:8090" }

function Get-Token($user, $pass) {
  $body = @{
    client_id  = "eventhub-direct"
    username   = $user
    password   = $pass
    grant_type = "password"
  }
  (Invoke-RestMethod -Method Post -Uri "$Keycloak/realms/eventhub/protocol/openid-connect/token" -Body $body).access_token
}

Invoke-RestMethod -Method Post -Uri "$Sim/admin/mode" -ContentType "application/json" `
  -Body (@{ mode = "timeout" } | ConvertTo-Json) | Out-Null

$orgToken = Get-Token "organizer1" "org123"
$adminToken = Get-Token "admin" "admin123"
$attToken = Get-Token "attendee1" "att123"

$eventBody = @{
  title       = "Timeout Demo"
  description = "Payment timeout scenario"
  venue       = "Demo Hall"
  city        = "Rabat"
  category    = "music"
  startsAt    = (Get-Date).AddDays(40).ToUniversalTime().ToString("o")
  ticketTypes = @(@{ name = "Standard"; priceCents = 10000; capacity = 20 })
} | ConvertTo-Json -Depth 5

$event = Invoke-RestMethod -Method Post -Uri "$Gateway/api/events" `
  -Headers @{ Authorization = "Bearer $orgToken" } -ContentType "application/json" -Body $eventBody
Invoke-RestMethod -Method Post -Uri "$Gateway/api/events/$($event.id)/submit" `
  -Headers @{ Authorization = "Bearer $orgToken" } | Out-Null
Invoke-RestMethod -Method Post -Uri "$Gateway/api/admin/events/$($event.id)/decision" `
  -Headers @{ Authorization = "Bearer $adminToken" } -ContentType "application/json" `
  -Body (@{ decision = "APPROVE" } | ConvertTo-Json) | Out-Null
Start-Sleep -Seconds 3
$published = Invoke-RestMethod -Uri "$Gateway/api/events/$($event.id)"
$tt = $published.ticketTypes[0].id

$reservation = Invoke-RestMethod -Method Post -Uri "$Gateway/api/reservations" `
  -Headers @{ Authorization = "Bearer $attToken" } -ContentType "application/json" `
  -Body (@{ eventId = $event.id; ticketTypeId = $tt; quantity = 1 } | ConvertTo-Json)

Invoke-RestMethod -Method Post -Uri "$Gateway/api/reservations/$($reservation.orderId)/pay" `
  -Headers @{ Authorization = "Bearer $attToken" } | Out-Null

Start-Sleep -Seconds 8
$order = Invoke-RestMethod -Uri "$Gateway/api/reservations/$($reservation.orderId)" `
  -Headers @{ Authorization = "Bearer $attToken" }

if ($order.status -eq "FULFILLED") { throw "Order should not be fulfilled after payment timeout" }

Invoke-RestMethod -Method Post -Uri "$Sim/admin/mode" -ContentType "application/json" `
  -Body (@{ mode = "success" } | ConvertTo-Json) | Out-Null

Write-Host "Order status after timeout:" $order.status
Write-Host "Payment timeout scenario OK"