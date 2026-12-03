# FR-12 fix

- `DocumentSurface.kt`: null deliveries for visible tiles reserve `pending` and schedule up to three retries with 150/300/450 ms delays (FR12_DIAG).
- Delayed requests check document generation, source, viewport transform and visibility; detach/document replacement invalidates callbacks. Successful deliveries do not schedule retries.
- `SurfaceTileRetryTest`: `nullThenSuccessPaints`, `permanentFailureStopsAtBound`, `successDoesNotRetry`, `detachCancelsRetry`.
- Offline gate: `./gradlew --offline :app:testDebugUnitTest :app:frHarnessTest :app:assembleDebug` — BUILD SUCCESSFUL (8m 33s).
- D8 warned that API level 37 exceeds its supported level 36; build succeeded.
