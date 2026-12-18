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

$orgToken = Get-Token "organizer1" "org123"
$adminToken = Get-Token "admin" "admin123"
$attToken = Get-Token "attendee1" "att123"

$eventBody = @{
  title       = "Concert Rabat"
  description = "Demo concert"
  venue       = "Theatre Mohammed V"
  city        = "Rabat"
  category    = "music"
  startsAt    = (Get-Date).AddDays(30).ToUniversalTime().ToString("o")
  ticketTypes = @(@{ name = "Standard"; priceCents = 15000; capacity = 100 })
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

$order = $null
for ($i = 0; $i -lt 30; $i++) {
  Start-Sleep -Seconds 1
  $order = Invoke-RestMethod -Uri "$Gateway/api/reservations/$($reservation.orderId)" `
    -Headers @{ Authorization = "Bearer $attToken" }
  if ($order.status -eq "FULFILLED" -and $order.ticketCodes -and $order.ticketCodes.Count -gt 0) { break }
}
if ($order.status -ne "FULFILLED") { throw "Order not fulfilled: $($order.status)" }

$code = @($order.ticketCodes)[0]
if (-not $code) { throw "Order fulfilled without a ticket code" }
# TicketsIssued is published before the FaaS stores the PNG in MinIO, so poll until the object exists.
$qr = $null
$qrError = $null
for ($i = 0; $i -lt 30; $i++) {
  try {
    $qr = Invoke-WebRequest -Uri "$Gateway/api/tickets/$code/qr" -Headers @{ Authorization = "Bearer $attToken" } -UseBasicParsing
    if ([int]$qr.StatusCode -eq 200) { break }
  } catch {
    $qr = $null
    $qrError = $_.Exception.Message
  }
  Start-Sleep -Seconds 1
}
if (-not $qr -or [int]$qr.StatusCode -ne 200) { throw "QR download failed for ticket $code : $qrError" }

$check1 = Invoke-RestMethod -Method Post -Uri "$Gateway/api/checkin" `
  -Headers @{ Authorization = "Bearer $orgToken" } -ContentType "application/json" `
  -Body (@{ code = $code; gate = "A1" } | ConvertTo-Json)
if (-not $check1.accepted) { throw "First check-in rejected: $($check1.reason)" }

try {
  Invoke-RestMethod -Method Post -Uri "$Gateway/api/checkin" `
    -Headers @{ Authorization = "Bearer $orgToken" } -ContentType "application/json" `
    -Body (@{ code = $code; gate = "A1" } | ConvertTo-Json) | Out-Null
  throw "Second check-in should have failed"
} catch {
  if ($_.Exception.Message -match "Second check-in") { throw }
  Write-Host "Second check-in correctly rejected"
}

Write-Host "Order status:" $order.status
Write-Host "Ticket:" $code
Write-Host "Happy path OK"