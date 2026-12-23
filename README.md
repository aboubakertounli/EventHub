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

Les diagrammes de [`docs/diagrams/`](docs/diagrams/) nomment des rôles. Un autre outil peut tenir le même rôle.

- Service catalogue — annonces, état courant, base dédiée
- Service réservation — places, commandes, billets, journal d’événements, saga, tableau de bord
- Service paiement — appel au fournisseur de paiement, sans API publique
- Service notification — envoi des messages, sans API publique
- Fonction image du billet — calcul court déclenché par un message, écriture dans le stockage d’objets
- Passerelle — routage et contrôle du jeton
- Interface web — point d’entrée public
- Services externes — fournisseur d’identité, stockage d’objets, fournisseur de paiement, fournisseur de messages, courtier, traces, métriques

Cette instance exécutable relie ces rôles à PostgreSQL, RabbitMQ, Keycloak, MinIO, Jaeger et Prometheus. Le détail du lancement reste ci-dessus.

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
