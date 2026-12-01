# FR-APP-WIRING — L3-app lane step log (branch `lane/fr4-app-wiring`, base `c100ee4`)

Goal: wire the app to the :ui APIs — FR-4 (S04b Cancel) + FR-5 (S06 preview) + FR-6
(pen expressive-curve wiring). Planner exec-9cd04a49; wallclock exec-9ad16ff2; FR-6 spec
exec-89d4eda1 (watchdog log 2026-12-01T15:43:22Z: min 0.22 / max 1.90 / exponent 1.50 /
EMA 0.50, spread 2.97x at 3/25 cm/s, S03 master NOT amended, DR-6 witness 1.8→2.8x).

## Steps

- [S1] Verified L2's `AppGraph.cancelPlacementEdit` (AppGraph.kt:1074): restores
  `editingPlacementOriginal` at `editingPlacementIndex`, `discardPlacementEdit()`
  (drops draft + clears bookkeeping + activePlacement, AppGraph.kt:1010), `exitToBrowse()`.
  Semantics COMPLETE — no completion needed.
- [S2] FR-4 wiring: `SignPlaceHost` (PdfSignerApp.kt) passes `onCancel = graph::cancelPlacementEdit`. DONE
- [S3] FR-5 wiring: new production seam `AppGraph.freeTextPreviewState()` (rect from
  `freeTextFrameRectFor` + `freeTextDragPreview` — the SAME seam the final item overlay
  renders; text/size from the item); `FreeTextHost` passes `previewState = graph.freeTextPreviewState()`. DONE
- [S4] FR-6 wiring: `DocumentSurface.penInkParameters()` → min 0.22 / max 1.90 / exp 1.5 /
  EMA 0.50 (halfWidthSpeed unchanged 630 dp/s × density); AppGraph preview refactor:
  `penPreviewInkParameters()` (same curve, dp space, half-speed 630 dp/s density-free,
  butt caps) + `penVelocityPreviewSamples(params)` (alpha = `params.speedSmoothing`,
  hardcoded 0.35 removed) + `penVelocityPreviewPolygon()` builds with that parameter object. DONE
- [S5] Witnesses: R2GestureWitnessTest DR-6 band updated (full FR-6 set from the production
  factory; spread ≥2.8x at 3/25 cm/s with the new curve); new FRAppWiringWitnessTest:
  FR-4 wiring source pin + bound-seam rollback test; FR-5 previewState behavioral
  (null without selection, rect == final item rect seam, drag tracking, text/size) +
  wiring source pin; FR-6 preview params + EMA-inversion behavioral witness. DONE
- [S6] Gates: `:app:testDebugUnitTest :ui:testDebugUnitTest :core:test :session:test :ink:test :app:assembleDebug` — ALL GREEN:
  app 233/0, ui 24/0, ink 34/0, core+session 43/0, assembleDebug OK. DONE

## Unknowns / notes
- App unit tests run with `isIncludeAndroidResources = false` (T3R, app/build.gradle.kts:57)
  → full-screen Compose composition (stringResource) is infeasible in JVM tests; the
  composable-level wiring witnesses are therefore (i) source pins of the production call
  sites + (ii) graph-seam behavioral tests through the exact bound references.
- Ink module default `contrastExponent` is 1f (ink/Core.kt:26) — the app sets 1.5f
  explicitly in BOTH parameter objects (surface + S03 preview).

## RV pass-1 P2 fixes (exec-14b75132)
- P2-1: the preview ghost now recomposes on pan/zoom — `previewState = remember(graph.surfaceFrame) { graph.freeTextPreviewState() }` (consumes the frame counter; transient preview-vs-frame divergence during scroll/zoom eliminated).
- P2-2: the FR-6 curve literals de-duplicated — new `Fr6ExpressiveCurve` (DocumentSurface.kt) is the ONE source (min 0.22 / max 1.90 / exp 1.5 / EMA 0.50 / 630 dp/s); the surface's pen AND the AppGraph preview factory both read it; the surface-side `630f * density` stays at the call site (coordinate-space concern only).
