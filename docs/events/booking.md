# Événements de domaine (journal booking)

| Type | Description |
|------|-------------|
| InventoryOpened | Capacité publiée pour un type de billet |
| SeatsHeld | Places tenues |
| SeatsReleased | Places libérées |
| PaymentRequested | Saga : demande de débit |
| PaymentRecorded | Paiement accepté côté métier |
| PaymentDeclined | Paiement refusé |
| TicketsIssued | Codes billets créés |
| TicketCheckedIn | Entrée validée |
| OrderExpired | Hold expiré |
| RefundRequested | Compensation demandée |
| RefundRecorded | Remboursement enregistré |
| LatePaymentReceived | Paiement après expiration |

# Messages d’intégration émis

RequestPayment, RequestRefund, TicketsIssued, ReminderDue
