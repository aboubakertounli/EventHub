# ADR-001 — PostgreSQL est le journal d’événements

## Statut
Accepté

## Contexte
La réservation doit valider dans la même transaction : événement de domaine, verrou de stock, et intention de publier un message.

## Décision
PostgreSQL stocke le journal Event Sourcing. RabbitMQ ne transporte que les messages d’intégration.

## Conséquences
Un relais transactional outbox est obligatoire. Le rejeu CQRS lit PostgreSQL, jamais RabbitMQ.
