# ADR-007 — Interface web séparée, même origine publique

## Statut
Accepté

## Contexte
La gateway n’exposait que l’API. Ouvrir `http://localhost:8080` renvoyait 401. Le cahier des charges reste centré microservices, mais une soutenance a besoin d’un parcours visible : agenda, réservation, studio organisateur, modération, check-in.

## Décision
- SPA React servie par Nginx (`web`).
- Nginx est le seul port publié (`8080`) et reverse-proxy `/api`, `/hello`, `/actuator` vers la gateway.
- Les scripts de démo continuent d’appeler `http://localhost:8080`.
- L’auth navigateur utilise le client Keycloak `eventhub-direct` (password grant), déjà prévu pour les tests.
- Trois lectures manquantes ont été ajoutées : `GET /api/events/mine`, `GET /api/admin/events`, `GET /api/reservations`.

## Conséquences
La gateway n’est plus publiée sur l’hôte. Le contrat HTTP public ne change pas. Flyway V2 ajoute `attendee_id` sur `order_event_index` pour lister les commandes d’un spectateur.
