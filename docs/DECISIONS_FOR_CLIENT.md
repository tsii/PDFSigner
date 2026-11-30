# Decisions For Client (queued, non-blocking)

Items that belong to the client and cannot be decided by the deputy or orchestrator.
Resolved items move to the status log with the client's answer.

| Date (UTC) | Item | Why client-owned | Status | Needed by |
|---|---|---|---|---|
| 2026-11-29 | `applicationId = de.ii.pdfsigner` (reverse-domain assumption from the client's delivery domain `ii.de`) | App identity / store metadata is a client naming decision | **APPROVED 2026-11-30 15:50 UTC (client, in conversation)** — matches the existing build config; no change needed | Before T15 (delivery candidate build) — RESOLVED |
