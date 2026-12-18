# ADR-002 — Saga orchestrée par booking-order-service

## Statut
Accepté

## Contexte
Le paiement est externe. Expiration, paiement tardif et remboursement sont des règles de la commande.

## Décision
`booking-order-service` orchestre la saga Réservation → Paiement → Billets.

## Conséquences
Le booking dépend du contrat `RequestPayment`. Une chorégraphie disperserait la compensation.
