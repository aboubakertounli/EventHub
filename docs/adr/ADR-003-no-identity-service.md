# ADR-003 — Pas de microservice Identité

## Statut
Accepté

## Contexte
Keycloak possède déjà comptes, rôles et blocage.

## Décision
Pas de service qui enveloppe Keycloak. La gateway et les services valident le JWT.

## Conséquences
Le blocage admin passe par Keycloak (Admin API ou console). BaaS auth = Keycloak.
