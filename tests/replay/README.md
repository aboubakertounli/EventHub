# Dashboard CQRS replay test

```bash
mvn -pl services/booking-order-service -am test -Dtest=DashboardReplayIT
```

Wipes `organizer_dashboard`, replays the event journal, and asserts identical totals.

Operational replay against a running stack:

```bash
./scripts/replay-dashboard.sh
# or
pwsh -File scripts/replay-dashboard.ps1
```
