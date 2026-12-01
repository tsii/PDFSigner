# FR-INK-CONTRAST — larger thin-vs-thick width contrast (FR-6)

Lane: L1.5a of chain exec-9cd04a49 (+ FR-6 amendment exec-89d4eda1; wallclock ruling
exec-a7dd0775 allows parallel run with the L2 lane). Worktree `wt/fr15`,
branch `lane/fr15-ink-contrast`, base SHA `7b82259`. FENCED to `ink/` only.
Goal (FR-6, client 2026-12-01): velocity-dependent line width must look MORE
expressive — thin-vs-thick contrast LARGER.

## Steps

- [x] S0 — Recon: `WidthProfile.kt` (ratio curve), `Core.kt` (InkParameters),
  `VelocityFilter.kt` (EMA), baseline tests (23 in ink). Default-change blast
  radius inside ink: WidthProfileTest (pins 0.35/1.6), StrokeBuilderTest
  (dot radius 8*1.6/2, cap bound 6.4, colour-carry band) — all in-module, updated
  with the new pins. Outside ink: DocumentSurface/AppGraph untouched (L3, spec item 4).
- [x] S1 — `WidthProfile.kt`: curve now
  `ratio(v) = min + (max - min) / (1 + (v / halfWidthSpeed)^contrastExponent)`;
  monotone, midpoint at v = halfWidthSpeed preserved for any exponent.
- [x] S2 — `Core.kt` `InkParameters`: new `contrastExponent: Float = 1f`
  (validated > 0; default = old behaviour), defaults changed
  `minWidthRatio 0.35 -> 0.22`, `maxWidthRatio 1.6 -> 1.90`,
  `speedSmoothing 0.35 -> 0.50` (alpha 0.50 = LESS smoothing, faster response).
  Duplicate-timestamp/non-finite fallbacks in VelocityFilter/StrokeBuilder untouched.
- [x] S3 — Baseline ink tests re-pinned to new defaults (5 edits, same 23 tests).
- [x] S4 — New witnesses (`WidthContrastTest.kt`, 11 tests): defaults pin;
  contrastExponent > 0 validation; monotonicity at exponent 1.5; zero/infinite-speed
  limits at 1.5; midpoint at v = halfWidthSpeed for 1.5; NaN/non-finite handling at 1.5;
  EMA step response at alpha 0.50 (exact geometric ladder + faster than 0.35);
  spread >= 2.8x at 189 vs 1575 dp/s (halfWidthSpeed 630, exponent 1.5;
  expect ~1.663/0.559 ~ 2.97x); exponent-1.5 beats exponent-1.0 spread; exponent-1.0
  backward-compat witness (old closed-form equality).
- [x] S4b — `ink/README.md` pipeline step 3 updated to the powered curve + FR-6 note.
- [x] S5 — Gates: `./gradlew --offline :ink:test :core:test --rerun-tasks` —
  BUILD SUCCESSFUL; ink 34/34 (23 baseline re-pinned + 11 new), 0 failures
  (`ink/build/test-results/test/*.xml`: 5 suites, 34 tests, 0 failures). `:core`
  has no test sources (`core/core/src` has only `main/`), so `:core:test` is a
  no-op task — trivially green, no regression surface.
- [x] S6 — Commit (explicit paths, no merge).

## Notes / decisions (evidence)

- Spread-witness arithmetic (halfWidthSpeed 630, exponent 1.5, min 0.22, span 1.68):
  ratio(189) = 0.22 + 1.68/(1 + (0.3)^1.5) = 1.663; ratio(1575) = 0.22 +
  1.68/(1 + (2.5)^1.5) = 0.559; spread 2.97x >= 2.8x. Verified by the test itself.
- `0f.pow(e)` and huge-speed overflow both stay finite/sane: s is coerced to 0
  for non-finite/<=0 input BEFORE pow; x^e overflow -> +inf -> f = 0 -> minW.
- Kotlin backtick identifiers reject `/` and `()` — witness test names avoid
  them (dps, 2_8x spelling).
- No file outside `ink/` touched (L3 owns DocumentSurface.penInkParameters,
  AppGraph S03 preview, app DR-6 witnesses).
