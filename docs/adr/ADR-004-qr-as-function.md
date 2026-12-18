# ADR-004 — Génération QR en FaaS

## Statut
Accepté

## Contexte
Le code billet naît dans le domaine. L’image est un rendu sans règle métier.

## Décision
`ticket-qr-function` consomme `TicketsIssued`, écrit dans MinIO, sans base ni API publique.

## Conséquences
Le téléchargement peut répondre 404 brièvement. Réécriture idempotente de la même clé.
