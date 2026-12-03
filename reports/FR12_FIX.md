# FR-12 fix

- `DocumentSurface.kt`: null deliveries for visible tiles reserve `pending` and schedule up to three retries with 150/300/450 ms delays (FR12_DIAG).
- Delayed requests check document generation, source, viewport transform and visibility; detach/document replacement invalidates callbacks. Successful deliveries do not schedule retries.
- `SurfaceTileRetryTest`: `nullThenSuccessPaints`, `permanentFailureStopsAtBound`, `successDoesNotRetry`, `detachCancelsRetry`.
- Offline gate: `./gradlew --offline :app:testDebugUnitTest :app:frHarnessTest :app:assembleDebug` — BUILD SUCCESSFUL (8m 33s).
- D8 warned that API level 37 exceeds its supported level 36; build succeeded.

## Round 2
- Device evidence: `reports/t14fr121314/orch/FR12_ORCH_FINDING.md`; round 1 left a white viewport until pan.
- Viewport geometry changes advance the delivery generation, clear pending/retry budgets, and discard stale callbacks.
- Visible failures retry at 150/300/600/1200/2400/4800 ms; pending requests remain deduplicated.
- After gesture/fling completion and queue drain, missing visible tiles get one generation-scoped re-request; success schedules no retry.
- `SurfaceTileRetryTest` covers the old bound, viewport reset for the same tile, single settled re-request, permanent failure bound, success and detach.
- Offline gate: `./gradlew --offline :app:testDebugUnitTest :app:frHarnessTest :app:assembleDebug` — BUILD SUCCESSFUL (1m 47s).
- D8 again warned that API 37 exceeds its supported API 36. Device reproduction has not yet been rerun on this candidate.
