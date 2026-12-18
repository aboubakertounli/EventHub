# EventHub

Plateforme cloud-native de billetterie (projet Cloud Application Development).  
Une commande démarre tout le système en local.

Dépôt public : https://github.com/aboubakertounli/EventHub

## Démarrage

```bash
cp .env.example .env
docker compose up --build
```

Interface web : http://localhost:8080  
L’API reste accessible sur le même hôte (`/api/**`, `/hello`).  
Jaeger : http://localhost:16686  
Prometheus : http://localhost:9090  
RabbitMQ UI : http://localhost:15672 (`eventhub` / `eventhub`)  
Keycloak : http://localhost:8081 (`admin` / `admin`)  
MinIO console : http://localhost:9001 (`minioadmin` / `minioadmin`)

### Comptes de démo (realm `eventhub`, client `eventhub-direct`)

| User | Password | Rôle |
|------|----------|------|
| admin | admin123 | admin |
| organizer1 | org123 | organizer |
| attendee1 | att123 | attendee |
| attendee2 | att123 | attendee |

Obtenir un jeton :

```bash
curl -s -X POST "http://localhost:8081/realms/eventhub/protocol/openid-connect/token" \
  -d "client_id=eventhub-direct" \
  -d "username=attendee1" \
  -d "password=att123" \
  -d "grant_type=password"
```

## Architecture

- `event-catalog-service` — annonces (état courant)
- `booking-order-service` — réservations, Event Sourcing, saga, CQRS, check-in
- `payment-service` — encaissement + Resilience4j (pas d’API publique)
- `notification-service` — e-mails/SMS simulés
- `ticket-qr-function` — FaaS locale (QR → MinIO)
- `gateway` — API interne
- `web` — interface React publiée sur le port 8080, reverse-proxy vers la gateway
- BaaS locaux : Keycloak, MinIO, simulateur de notification

## Tests

```bash
mvn verify
```

- Domaine unitaire (sans DB)
- Concurrence anti-survente (Testcontainers)
- Rejeu CQRS du tableau de bord
- ArchUnit (dépendances hexagonales)

## Démos

```bash
./scripts/demo-happy-path.sh
./scripts/demo-payment-timeout.sh
./scripts/replay-dashboard.sh
```

Sur Windows PowerShell : `./scripts/demo-happy-path.ps1`, etc.

## Documentation

Voir [`docs/`](docs/) : ADR, diagrammes Mermaid, catalogue d’événements, SLO.

Comptes UI : `attendee1` / `att123`, `organizer1` / `org123`, `admin` / `admin123`.
