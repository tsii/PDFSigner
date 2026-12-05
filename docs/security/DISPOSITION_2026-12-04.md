# Security finding disposition — 2026-12-04

Source audit: `docs/security/SECURITY_AUDIT_2026-12-04.md` (Opus 5.5, exec-d0520d80).

| Finding | Disposition | Authority / next step |
|---|---|---|
| F-01 Unbounded in-memory PDF load/parse | FIX | Operator instruction 2026-12-04; plan + implementation wave |
| F-02 Save target not bound to document | FIX | Operator instruction 2026-12-04; plan + implementation wave |
| F-03 No screenshot/recents or tapjacking protection | **WON'T FIX / rejected** | **Operator decision 2026-12-04:** do not implement. No FLAG_SECURE, recents-screenshot change, overlay permission or touch-filter change is authorised. Keep the zero-permission policy and current behaviour. |
| F-04 R8/minification disabled | Not in this wave | No change authorised |
| F-05 Dependency verification/locking | Not in this wave | No change authorised |
| F-06 URIs/parser messages in logcat | FIX | Operator instruction 2026-12-04; plan + implementation wave |
| F-07 Share staging not cleaned | FIX | Operator instruction 2026-12-04; plan + implementation wave |
| F-08 Debug-only exported test activity | Not in this wave | No change authorised |
| F-09 Free-text encoding robustness | Not in this wave | No change authorised |
| F-10 Delivery/download tooling | Not in this wave | No change authorised |

The F-03 rejection is a product decision, not a claim that the finding is invalid. The audit evidence remains in the report. Any future reconsideration requires a new operator/client decision.
