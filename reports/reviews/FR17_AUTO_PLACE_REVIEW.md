# FR-17 AUTO-PLACE — complex review (independent instance; author lane = GLM 5.4)

Reviewer: fresh complex-review seat (author ≠ reviewer). Date: 2026-12-04.
Target: `fr17-auto-place` @ `08391e3` (3 commits on main `c295df5`: `9dc4c03` production +98/−6,
`6f80764` witnesses, `08391e3` report/session log). Worktree `wt/fr17`, read-only for this review.

**VERDICT: PASS_WITH_CHANGES** (no P0/P1; 2×P2, 5×P3 — per the loop ledger this pass does **not**
count as a failed review loop).

---

## 1. Semantics — "centred in the bottom third" — CORRECT (evidence)

- Anchor semantics verified from the source, not from the lane's claim: a placement renders its own
  snapshot as `rendered = position + scale·R(θ)·(pt − naturalCenter)` — `SignatureGeometry.kt:110-127`
  — and `naturalCenter = centre of naturalBounds` (`core/core/src/main/kotlin/de/ii/pdfsigner/core/PlacementInk.kt:42-47`).
  So **`position` pins the ink's CENTRE**, exactly what a tap hit delivers (`insertAt`, `SignaturePlacementController.kt:99-118`).
  The feared failure mode (anchor = top-left ⇒ signature below the fold) does not exist.
- `autoPlacementPoint` (`SignatureGeometry.kt:71-75`): `x = left + w/2`, `y = bottom + h/6` — page middle,
  middle of the band `bottom .. bottom + h/3`. At scale 1.0 / rotation 0 the rendered bounds are therefore
  centred in that band (`placedBounds` mirrors `mapPoint`), which is what `SignatureGeometryTest.autoPlacedInkIsCentredInTheBottomThirdBand`
  asserts for A4, A5 and a non-zero-origin page.
- Physical plausibility on A4 portrait: the capture box is 364×180 dp → ≤ ~164×81 pt of natural ink
  (`AppGraph.kt:1016-1026`, `ptPerPx = 72/dpi`), i.e. ±40 pt about y ≈ 140 pt against a 280 pt band — the
  whole natural-size signature sits inside the bottom third, not straddling it. Small test ink (64×44 pt,
  12×2 pt) is representative, not cherry-picked.
- Oversized ink: `clampInsidePage` (`SignaturePlacementController.kt:334-350`) shifts it flush to the edge
  (bound to bottom for tall ink) — it stays *inside* the band but is no longer *centred*; `autoInsertClampsOversizedInkInsideTheMediaBoxLikeATap`
  witnesses exactly that, and it is identical to the tapped behaviour (P2-1 unchanged). Acceptable.
- The `/6` reading is a judgement (band middle vs. e.g. `h/9`). It is the natural reading of "centred in the
  bottom third" and is a one-constant change; disclosed as such in the report. **Accept.**

## 2. Current-page resolution — CORRECT and consistent with the app's own rule

- `AppGraph.kt:1113` reads `surface.currentPage` **before** `enterMode(SignPlace)` (`:1114`) and inserts at
  `:1121`. Reading before the mode switch is the right order: S04b changes the surface width (side sheet), so
  any fit-width/scroll re-derivation after the switch could resolve a different page than the one the user saw.
- The rule used is the readout rule (`SurfaceTransform.currentPage()`, `SurfaceTransform.kt:166-177`): page
  under the viewport centre **plus** the FR-16/F1 companion rule for pages too short to reach the centre line
  (`h + gap < visibleDocH/2` ⇒ the page owning the top edge). The tap flow resolves the page from the hit
  instead; the witness closes that gap explicitly — `W-AUTO-PLACE` asserts
  `currentPage == transform.screenToUserOnCenteredPage(viewportW/2)!!.page` on page 3 of a 6-page A4 file.
  Because the anchor is page-relative, the only divergence between the two resolutions would be an F1 short
  page, where `currentPage` is deliberately the page being read for — the correct choice for "the page shown".
- No geometry: `insertAuto` returns `null` (`SignaturePlacementController.kt:150`), `activePlacement` stays
  `null`, machine stays `Phase.Idle` (`:148` guard order is right: no partial state, no exception), production
  wiring is `getOrNull` (`AppGraph.kt:268`). Graceful, no crash, no guess; the pre-FR-17 tap insert remains the
  fallback because the machine is idle. Silent for the user (no copy change) — consistent with the brief, which
  only forbids a *required* tap. `W-FALLBACK` witnesses the no-document case. **Accept.**
- Repeated entry cannot throw: every exit from SignPlace funnels through `exitToBrowse()`
  (`AppGraph.kt:873-887`) → `discardPlacementEdit()` (`:1130-1140`), so `phase` is `Idle` on re-entry and
  `insertAuto`'s `check(phase is Idle)` cannot fire in production. Verified by reading all SignPlace entries
  (`:1114`, `:1376`).

## 3. Scope — CLEAN

`git diff main..fr17-auto-place --name-only`: 3 production files (AppGraph, SignatureGeometry,
SignaturePlacementController) + 9 test files + 3 docs. **No** `res/` (no master, no copy-string), **no**
`surface/`/PageLayout/`SurfaceTransform` (FR-15 viewport), **no** `DocState`/session-codec, **no**
`PlacementHandleRescale.kt`, no core arrows. `insertAt` (`:99-118`), `moveBy`, `rescaleBy`, `finalize` are
byte-identical to main; the new code is `autoPlacementPoint` + `insertAuto` (a 4-line wrapper around `insertAt`)
+ the `enterPlacement(…, autoPlace)` branch. Handle/viewport behaviour untouched. **PASS.**
(The `docs/watchdog_log.md` −2 lines in the diff is a stale-base artefact, see P2-1 — not a lane edit.)

## 4. Witnesses — adequate and honestly scoped

- Count verified, not taken on faith: `SignatureGeometryTest` +3, `SignaturePlacementControllerTest` +5,
  `Fr17AutoPlaceWitnessTest` +4, `FR10HandleResizeWitnessTest` +1 = **13**; app battery 324 vs baseline 311 in
  `build/fr17_app.log` / `build/fr17_baseline_app.log`. `Fr17AutoPlaceWitnessTest` XML: 4/4 passed
  (05:43:14Z), `Fr10HandleResizeWitnessTest`: 3/3 incl. the new auto-handle test (05:43:08Z).
- Real-surface evidence is real: `placeSavedSignature()` with **no** `dispatchTouchEvent`, then a real-tap twin
  (`beginPlacementForTesting` + synthesized tap) compared on mode/page/position(±1e-3)/scale/rotation/ink/
  phase/edit-index/committed list, plus drag, pinch and Done through the production router. Session identity is
  checked at both the decoded-state and raw-payload level.
- The 5 moved helpers (Fr10Handle, FRAppWiring, Fr3GraphSnapshot, Fr78910Harness, FrPlaceEdit) are mechanical:
  `placeSavedSignature()` → `beginPlacementForTesting(sig)`, assertions untouched; and the correct seam — pre-
  FR-17 these helpers relied on S04b opening *idle*, which is no longer production behaviour. FRAppWiring
  additionally re-asserts the production entry at its end. Good hygiene.
- Seam reachability: `beginPlacementForTesting` is `internal`, declared at `AppGraph.kt:1078-1089`, and grep over
  `app/src/main` finds **no** production caller (only `placeSavedSignature`/`placeCapturedSignature` →
  `beginPlacement` → `enterPlacement(autoPlace = true)`). Test-only in the reachability sense; it still ships
  inside the module (pre-existing T13 seam pattern). **P3-3.**
- RED property: the 8 pure-JVM tests cannot compile on main (new API), so the only strict RED is the
  graph-level set. `build/fr17_red.log` (13 run / exactly 4 failed: W-AUTO-PLACE, W-AUTO-STATE, W-SESSION,
  S04 capture assertion) was taken with an earlier draft of the witness class (its test names differ from the
  committed ones). Not ideal as literal evidence, but the committed RED property is verifiable by inspection:
  on main, `placeSavedSignature()` leaves `activePlacement == null`, so every committed graph-level assertion
  (`draft`, `expectedPlacement`, `single()`) fails by assertion. Severity low, disclosed. **P3-1.**

## 5. Gates — final tree, credible

`build/fr17_*.log`, `--offline --no-build-cache --rerun-tasks`: ui 56, app 324, frHarness 7, forms 32+32,
export 11+11, session 43, assembleDebug EXIT 0; all `BUILD SUCCESSFUL`; app XML aggregate 324 tests / 0
failures / 0 errors. Tree-frozen check confirmed independently: **no** `.kt` under `app/src`, `core`, `ui` has
an mtime after 05:40:00Z, while the app gate started 05:40:56Z — so the gated tree is the committed tree (the
`dirty` counter rising 13 → 14 between the app and forms gates is the report file, not source). Load 5–12
explains the 5 m 40 s app wall time; no FROM-CACHE results.

## 6. Harnesses finding (routed) — pre-existing, ACCEPTABLE WITH DOCUMENTATION; book as owed

Finding reproduced and correctly diagnosed: the shared Robolectric JVM delivers Compose frames only to the
first composing class in the battery, so `Fr10HandleResizeWitnessTest` depends on class order (a second
composing class's `LaunchedEffect`/`onSizeChanged`-sized handle hit areas never arrive). It is **pre-existing**
(nothing in this diff changes the frame overlay or the harness) and the pinned battery order is green in the
actual gate run. The lane's mitigation is right: the FR-17 witness composes nothing (order-independent) and the
auto-placement handle evidence lives in the one class that owns the Compose overlay. Classify
**acceptable now, owed follow-up (P2-2)** — `forkEvery`/per-class JVM or an explicit `Recomposer` driver; not a
blocker, but the battery is host-order fragile and this lane increases the reliance on that one class.

## 7. Flagged decision (evaluated, not decided) — auto-placed signature possibly below the fold

Recommendation: **owed, not must-fix now.** Grounds: (a) the placement is correct in page space, which is what
the client asked for ("centred in the bottom third of the page", no prior tap) — not a camera move; (b) the
past-tense copy and the handles state do open, so "the signature appears on the page" holds in the document
sense, and the draft is draggable/reachable by the ordinary pan; (c) in the master profile (portrait
fit-width, 412 dp) even a maximal natural-size ink (≤ ~56 dp tall on screen) fits above the S04b sheet
(anchor ≈ 573.6 dp, sheet top 640 dp) — the below-fold case is landscape/zoomed-in, not the default flow;
(d) a reveal step is viewport behaviour inside FR-15-owned territory and would need its own commissioning and
acceptance. If the deputy/client later reads "appear" as including a reveal, that is a separate minimal FR-15
follow-up (scroll-to-reveal on auto-placement), not a defect of this lane.

---

## Findings

| # | Sev | Finding | Evidence / recommendation |
|---|---|---|---|
| P2-1 | P2 | Branch is based on `6a6f006`; main has advanced to `c295df5` (`docs/watchdog_log.md` only). The branch diff therefore *shows* deletion of the two watchdog log lines added on main. A careless cherry-pick/`checkout --theirs` merge would drop them. | `git merge-base main fr17-auto-place` = `6a6f006`; `git diff main..fr17-auto-place --numstat -- docs/watchdog_log.md` = `0 2`. Orchestrator: merge normally (3-way), then verify `git diff main..HEAD -- docs/watchdog_log.md` is empty. |
| P2-2 | P2 | Compose-frame/class-order dependence of the shared Robolectric JVM (pinned battery green, but host-order fragile and now load-bearing for the auto-handle evidence). | §6. Book as owed infra hardening (`forkEvery`, explicit Recomposer); documentation in the test KDoc + report is sufficient for now. |
| P3-1 | P3 | `build/fr17_red.log` is from an earlier witness draft; not literal evidence for the committed tests. | §4. Do not cite it as exact RED evidence; the committed RED property is inspectable (main: `activePlacement == null`). |
| P3-2 | P3 | `W-SESSION`'s raw-payload assertion (`differing.size <= 8`, window ≤ 7 bytes) is precision-tuned to the current codec/float path and could flake on another JDK/host (if the position were ever widened, e.g. doubles). | `Fr17AutoPlaceWitnessTest` W-SESSION. Prefer the tolerance-based placement comparison alone, or derive the byte window from the codec's field order. Test-only risk. |
| P3-3 | P3 | `beginPlacementForTesting` remains compiled into the production module (Kotlin `internal`, no production caller). | `AppGraph.kt:1078-1089`; pre-existing T13 seam pattern; documented as the tap-to-insert entry. No action needed now. |
| P3-4 | P3 | The anchor uses the raw MediaBox, so pages with `/Rotate 90/180/270` would get "bottom third" in unrotated user space. | `PageLayout` (`surface/PageLayout.kt:26-63`) and the whole surface ignore rotation — identical for the tap flow, i.e. pre-existing, not an FR-17 regression. Note for the rotated-document oweds list. |
| P3-5 | P3 | No-geometry fallback is silent to the user (S04b opens with no signature; the tap insert works). | `AppGraph.kt:1119-1122` + `W-FALLBACK`. Requirement-compatible (copy unchanged), disclosed in the report; acceptable. |

## Answers to the six review-focus questions

1. Semantics: correct — anchor is the ink centre, band middle at `h/6`; natural-size A4 ink lies fully inside
   the bottom third. (No top-left pitfall.)
2. Current-page: resolved by the readout rule *before* the mode switch, proven equal to the viewport-centre
   page by the witness; F1 short-page behaviour follows the app's own definition. No geometry ⇒ clean no-op,
   machine Idle, tap insert available, no crash, disclosed.
3. Scope: clean — 3 production files, no master/copy/viewport/F1/F3/F6/handle changes; `insertAt` untouched.
4. Witnesses: 13 new (count and XML verified), real-surface no-touch evidence, tap twin, session identity,
   fallback, auto handle drag; seam test-only by reachability. RED log caveat is real but low severity.
5. Gates: green on the committed tree (source frozen during the run — independently verified by mtimes).
6. Harness finding: pre-existing, acceptable with documentation; owed infra follow-up (P2-2).

Reviewed files: `app/src/main/java/de/ii/pdfsigner/ui/app/AppGraph.kt`,
`.../ui/document/signature/SignatureGeometry.kt`, `.../SignaturePlacementController.kt`,
`core/core/src/main/kotlin/de/ii/pdfsigner/core/PlacementInk.kt`,
`.../ui/document/surface/SurfaceTransform.kt`, `.../surface/PageLayout.kt`, the 9 test files,
`reports/FR17_AUTO_PLACE.md`, `docs/SESSION_LOG.md`, `build/fr17_*.log` + `app/build/test-results/*.xml`.
