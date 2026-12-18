# End-to-end Compose demos

Prerequisites: `docker compose up --build` healthy, then:

```bash
./scripts/wait-for-healthy.sh
pwsh -File scripts/seed.ps1
pwsh -File scripts/demo-happy-path.ps1
pwsh -File scripts/demo-payment-timeout.ps1
pwsh -File scripts/replay-dashboard.ps1
```

Happy path covers publish → hold → pay → QR → check-in → second check-in rejected.
Timeout path sets the payment simulator to `timeout` and asserts the order is not fulfilled.
