# Scénario de démonstration

1. Organizer publie un concert ; admin approuve.
2. Attendee réserve 2 places puis paie (PAYMENT_MODE=success).
3. QR disponible ; check-in OK ; second check-in refusé.
4. PAYMENT_MODE=timeout ; nouvelle réservation ; indisponibilité sans double débit.
5. Replay dashboard : wipe + rebuild.
6. Organizer annule l’événement → remboursements.
