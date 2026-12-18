# ADR-005 — Ligne de stock à côté du journal

## Statut
Accepté

## Contexte
Rejouer le journal à chaque hold serait trop lent et non sûr sous concurrence.

## Décision
Une ligne `stock_lines` est mise à jour dans la même transaction que `SeatsHeld`, avec `SELECT … FOR UPDATE`.

## Conséquences
Le journal reste la source de vérité. Le test de rejeu doit reconstruire aussi le stock.
