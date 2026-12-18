# Objectifs de niveau de service

| Indicateur | Objectif | Mesure |
|------------|----------|--------|
| Latence mise de côté | p95 < 500 ms sur 5 min | `booking_hold_duration_seconds` |
| Aboutissement paiement | ≥ 99 % des demandes atteignent un état terminal en 5 min | `booking_payment_terminal_total{outcome=...}` / `booking_payment_requested_total` |

## Prometheus

```promql
histogram_quantile(0.95, sum(rate(booking_hold_duration_seconds_bucket[5m])) by (le))
```

```promql
sum(rate(booking_payment_terminal_total[5m])) / sum(rate(booking_payment_requested_total[5m]))
```

```promql
sum(rate(booking_payment_terminal_total{outcome="completed"}[5m]))
```

```promql
sum(rate(booking_payment_terminal_total{outcome="declined"}[5m]))
```

```promql
sum(rate(booking_payment_terminal_total{outcome="late_refund"}[5m]))
```

## Valeurs mesurées

Les cellules « Valeur mesurée » sont des emplacements. Les chiffres viennent d’un scrape Prometheus en direct (`http://localhost:9090`) sur les séries `booking_hold_duration_seconds` et `booking_payment_terminal_total{outcome=...}` ; ce document ne contient pas d’estimation.

| Indicateur | PromQL | Valeur mesurée |
|------------|--------|----------------|
| p95 hold (5 min) | `histogram_quantile(0.95, sum(rate(booking_hold_duration_seconds_bucket[5m])) by (le))` | — |
| Part des paiements terminaux | `sum(rate(booking_payment_terminal_total[5m])) / sum(rate(booking_payment_requested_total[5m]))` | — |
| `booking_payment_terminal_total{outcome="completed"}` | `sum(rate(booking_payment_terminal_total{outcome="completed"}[5m]))` | — |
| `booking_payment_terminal_total{outcome="declined"}` | `sum(rate(booking_payment_terminal_total{outcome="declined"}[5m]))` | — |
| `booking_payment_terminal_total{outcome="late_refund"}` | `sum(rate(booking_payment_terminal_total{outcome="late_refund"}[5m]))` | — |
