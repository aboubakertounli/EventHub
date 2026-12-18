# Messages catalogue

## EventPublished
- Producteur : event-catalog-service
- Consommateur : booking-order-service
- Effet : ouvre le stock (`InventoryOpened`)

## EventCancelled
- Producteur : event-catalog-service
- Consommateurs : booking-order-service, notification-service
- Effet : remboursements + annonce
