# Anti-oversell concurrency test

Run:

```bash
mvn -pl services/booking-order-service -am test -Dtest=HoldConcurrencyIT
```

Requires Docker (Testcontainers PostgreSQL). The test fires 50 concurrent holds against capacity 1 and asserts exactly one acceptance.
