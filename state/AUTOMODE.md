# AUTO MODE state (Automodus — client directive 2026-12-03, harness §12.1)

- State: **ON**
- Last switched: 2026-12-04T01:4xZ by CLIENT (operator instruction: "Bitte aktiviere den Automodus")
- OFF → operator available; the orchestrator may ask the operator questions directly.
- ON → operator unavailable; blockers/operator-level decisions → Kimi K3.1 Pro deputy (`openrouter/moonshotai/kimi-k3.1-pro`; outage → `cortecs/kimi-k3.1-pro`), briefed for an operator who wants prompt completion and accepts a moderate error rate; rulings are operator-equivalent.
- Client-only boundaries (Definition of Done wording, live budgets) remain queued-for-client.
- Queued client orders that are NOT blockers keep executing as booked (FR-15/16 endgame incl. push per 3ee28b2; then FR-17 per 6bb4104 incl. commit/push/APK MAIL_v8).
