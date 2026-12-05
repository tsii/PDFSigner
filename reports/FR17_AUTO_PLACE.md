# FR-17 AUTO-PLACE — "Place on page" places the signature without a page tap (lane FR-17, worktree wt/fr17, branch fr17-auto-place)

Attempt `997eed70`, 2026-12-04 05:02–08:08 UTC (gates 05:40–05:50; commits 05:51 and 08:07). Base: main `6a6f006`. Client requirement (duty ledger FR17-QUEUED, verbatim):
"When the user taps Sign and then 'Place on page', the signature shall appear centered in the bottom third of the page — WITHOUT
requiring the user to first tap on the PDF. The existing copy already fits ('Placed Signature', past tense, so the customer assumes
the signature has been placed)."

## Diff — production (+98 / −6 lines, 3 files, mostly KDoc; no master, copy-string, viewport (FR-15), F1/F3/F6 or S04b-handle code touched)

- `SignatureGeometry.autoPlacementPoint(mediaBox)` (new, pure math): the placement ANCHOR (`SignaturePlacement.position` = the
  ink's natural centre — the point a tapped placement receives from the hit) for "centred in the bottom third of the page":
  `x = left + width/2`, `y = bottom + height/6` (the middle of the bottom-third band `bottom .. bottom + height/3`), in the
  page's own user space read off its MediaBox (non-zero origin honoured; scroll/zoom play no part).
  **Interpretation (the one judgement in this lane, for the reviewer):** "centred in the bottom third" = horizontally centred
  and vertically centred *within* the bottom-third band → one sixth of the page height above the bottom edge. One constant
  (`/ 6f`) if a different y is ruled.
- `SignaturePlacementController.insertAuto(page): SignaturePlacement?` (new): guards identical to `insertAt`, then
  `insertAt(PageHit(page, autoPlacementPoint(mediaBox)))` — the machine's ONE insert path: page, position, `scale = 1.0`
  (OW-1), rotation 0, own ink snapshot (FR-3), MediaBox clamp (P2-1). `null` when the page's MediaBox is unknown (nothing
  inserted, machine stays Idle — the tap insert stays available; never a guess, never a crash). `insertAt` itself is unchanged.
- `AppGraph.enterPlacement(signature, autoPlace)`: the commit step only. Production (`placeSavedSignature` / S04c,
  `placeCapturedSignature` / S04 → `beginPlacement`) reads `surface.currentPage` (the page the viewport shows at commit time
  = the readout's rule: the viewport-centre page with the short-page aligned-stop hold, so it is NOT necessarily the page a
  tap in the viewport middle resolves to on a wide page), enters `SignPlace`, then
  `activePlacement = placementController.insertAuto(currentPage)` → S04b opens in the existing handles state (drag / pinch /
  corner handles / Delete / Done / Cancel unchanged). `beginPlacementForTesting` is the pre-FR-17 tap-to-insert entry (test seam).

## Witnesses (new: 13 tests — the 8 pure-JVM ones cannot even compile without the new API; with the auto step switched off in `AppGraph` exactly the 4 graph-level ones fail by assertion (`build/fr17_red.log`: 13 run, 4 failed), GREEN after)

- Math (pure JVM): `SignatureGeometryTest` +3 (anchor = page middle / one sixth of the height, A4 + landscape + square; non-zero
  MediaBox origin; the placed ink is centred inside the bottom-third band for three page shapes incl. a non-zero origin).
  `SignaturePlacementControllerTest` +5 (`insertAuto` == the equivalent `insertAt` of that page point: page, position, scale 1,
  rotation 0, ink snapshot, machine state; oversized ink clamps like a tap (wide → flush left, tall → flush bottom); auto and
  tapped drafts take identical move / anchored-rescale / finalize paths; no page geometry → `null`, Idle, tap still inserts;
  guards = `insertAt`'s).
- Real surface (Robolectric, `Fr17AutoPlaceWitnessTest`, FrPlaceEditWitnessTest harness: real `DocumentSurface` 1080×1920 px,
  real `AppGraph`, real touch dispatch) +4:
  - W-AUTO-PLACE (multipage.pdf, viewport scrolled to page 3): `placeSavedSignature()` with NO touch event → `SignPlace`, draft
    on page 2 at the FR-17 anchor, natural size, own snapshot == the stored signature's ink, new draft (no edit index), nothing
    committed; the real transform maps the ink centre to the page's screen middle, strictly between the bottom-third band's top
    line and the page bottom, at the band's middle, inside the viewport; `currentPage` == `screenToUserOnCenteredPage(540)`'s page.
  - W-AUTO-STATE: the S04b state equals a REAL-tap twin's (pre-FR-17 entry, tap at the same point): mode, placement (page,
    position ±1e-3, scale, rotation, ink), machine phase, edit bookkeeping, committed list; the overlay's frame rect is inside
    the viewport; a later real tap inserts nothing; real drag moves (x+, y-up) and a real two-finger pinch rescales; Done commits.
  - W-SESSION: Done → contract placement == the natural-size anchor placement, `session.pss` written and decoding to it; against
    the real-tap twin the decoded states agree and the raw payloads differ — if at all — only inside ONE 8-byte window (the
    position pair; the tap's screen→user round trip is float-noisy), same length, same schema/URI.
  - W-FALLBACK: no document attached → `placeSavedSignature()` enters SignPlace with nothing placed, machine Idle, no crash.
- Handles: `Fr10HandleResizeWitnessTest` +1 (W-HANDLE-AUTO): production entry, no tap → real Compose pointer drag of the
  bottom-right corner handle rescales the AUTO-placed draft (scale > 1.2). `AppInteractionModesTest` (S04 capture flow) +4 lines:
  `placeCapturedSignature()` places the captured signature at once (anchor, own snapshot).

## Existing witnesses adapted (mechanical, intent preserved)

The harness family drove a draft through `placeSavedSignature()` + a page tap. FR-17 makes that tap a no-op (the machine already
holds the auto draft), so the position-dependent witnesses now take the explicit tap-to-insert seam
`beginPlacementForTesting(sig)` (helpers of FrPlaceEditWitnessTest, FR10HandleResizeWitnessTest, Fr3GraphSnapshotWitnessTest,
Fr78910HarnessTest, FRAppWiringWitnessTest — their assertions untouched) — the tap-insert path itself (controller + input) is
unchanged and stays green (`SignaturePlacementInputTest`, `AppInteractionModesTest` clamp/delete witnesses, FR-2/FR-3 witnesses).
`FRAppWiringWitnessTest` additionally asserts the production re-entry at its end: "a fresh session still places a draft (FR-17:
no tap)".

## Harness finding (pre-existing fragility, reproduced — for the orchestrator to route)

`Fr10HandleResizeWitnessTest` (Compose pointer dispatch on the production frame overlay) only works as the FIRST class of the
shared Robolectric JVM that composes a ComposeView: a second composing class never runs Compose recomposition frames (probe: the
initial composition + layout happen, `LaunchedEffect` never runs, `dispatchTouchEvent(DOWN)` is not consumed because the frame's
handle hit areas are sized in a recomposition fed by `onSizeChanged`; `idleFor` does not help). Before this lane no composing class
preceded it in the battery's class order (luck of class-file order). An earlier draft of the FR-17 witness composed the overlay and
made both classes fail in one order or the other; the committed witness therefore composes nothing (order-independent) and the
handle evidence lives in the one class that owns the Compose overlay harness (W-HANDLE-AUTO). Suggested follow-up: isolate
Compose-composing witnesses per JVM (`forkEvery`) or drive frames with an explicit Recomposer — not done here (test-infra scope).

## Visibility of the placed signature (not in the brief — flagged, no viewport code touched)

The anchor is page-relative, so it can lie outside the viewport when the user is zoomed in / scrolled, or in LANDSCAPE (S04b's
side sheet leaves a 520 dp page column: an A4 page is ~735 dp tall there and only its top ~324 dp are visible → the bottom third is
below the fold). Portrait at fit-width on the 412 dp master profile: page y 88–670.7, anchor at 573.6 dp, S04b sheet top 640 dp →
a natural-size signature up to ~133 dp tall on the page is fully visible above the sheet (typical ink is far smaller). If "shall
appear" is meant to include a reveal step, a minimal follow-up is a scroll-to-reveal on auto-placement (touches viewport behaviour →
orchestrator/deputy decision).

## Gates (full, unfiltered, `--offline --no-build-cache --rerun-tasks`, one at a time; `build/fr17_<gate>.log`, EXIT + load)

| Gate | Result | Tests | Wall | Load at start / end (1 min) | Log |
|---|---|---|---|---|---|
| `:ui:testDebugUnitTest` | EXIT 0, BUILD SUCCESSFUL | 56 / 0 failed (8 classes) | 15 s (16 tasks executed) | 5.80 / 7.18 | `build/fr17_ui.log` |
| `:app:testDebugUnitTest` (full) | EXIT 0, BUILD SUCCESSFUL | **324 / 0 failed** (49 classes; baseline on `6a6f006` in this worktree: 311 / 0 → +13 new) | 5 m 40 s (100 executed) | 7.18 / 11.27 | `build/fr17_app.log` |
| `:app:frHarnessTest` | EXIT 0, BUILD SUCCESSFUL | 7 / 0 failed (Fr78910HarnessTest + Fr11JumpHarnessTest) | 1 m 57 s (100 executed) | 11.27 / 12.63 | `build/fr17_frharness.log` |
| `:forms:test` | EXIT 0, BUILD SUCCESSFUL | 32 / 0 debug + 32 / 0 release | 25 s (104 executed) | 12.63 / 11.64 | `build/fr17_forms.log` |
| `:export:test` | EXIT 0, BUILD SUCCESSFUL | 11 / 0 debug + 11 / 0 release | 7 s (138 executed) | 11.64 / 10.63 | `build/fr17_export.log` |
| `:session:test` | EXIT 0, BUILD SUCCESSFUL | 43 / 0 failed (7 classes) | 2 s (6 executed) | 10.63 / 10.63 | `build/fr17_session.log` |
| `:app:assembleDebug` | EXIT 0, BUILD SUCCESSFUL | APK `app/build/outputs/apk/debug/app-debug.apk` 44,404,181 B, sha256 `703ac9a4fd34f4cecb75dfa20482ca1f070c86f7cf9b6c9ae13787a4edb6e73f` | 36 s (133 executed) | 10.63 / 10.87 | `build/fr17_assemble.log` |

Run window 05:40:40–05:50:03 UTC on the final source tree (latest source edit 05:39; `git status` at gate start: 13 changed
paths, HEAD `6a6f006`). No `FROM-CACHE` results (`--no-build-cache --rerun-tasks`; the `UP-TO-DATE` lines in the logs are lifecycle
pre-tasks). Machine load during the run was 5–12 (other projects building on the same host), hence the long `:app` wall time.
Dev/RED logs: `build/fr17_red.log` (auto step switched off in `AppGraph` → 13 tests run, exactly 4 fail: W-AUTO-PLACE,
W-AUTO-STATE, W-SESSION and the S04 capture assertion — taken with the pre-redesign draft of the witness class, whose first
assertions after `placeSavedSignature()` are the ones committed; production file restored afterwards), `build/fr17_baseline_app.log`
(pristine tree, 311 / 0), `build/fr17_dev_run2.log` (filtered dev run of that earlier draft, 94 / 0), `build/fr17_dbg.log`
(Fr10 + Fr17 classes after the redesign, 7 / 0, minutes before the gate run).

Emulator E2E / APK delivery: not part of this lane (orchestrator step 2/3: spot check on emulator-5560, commit + push + MAIL_v8).

## C2 readout follow-up (2026-12-05, branch `close-c2-impl`)

The board's C2 stance (`reports/BOARD_C2_READOUT_STANCE.md`) found that the old top-edge exception also fed this FR-17
consumer: on wide pages auto-place could use a page with 0 dp visible, and the readout could run 1–2 pages behind. The
follow-up keeps the manual-path centre rule except for the short-page aligned-stop hold (see `SurfaceTransform.currentPage`
KDoc and `reports/UX_FR16.md` P4). FR-17 therefore auto-places on the readout page: the centre page at ordinary rests and
the jumped page at a short page's aligned stop.

New consumer witnesses in `Fr17AutoPlaceWitnessTest` (custom 6 × A4-landscape geometry on the real AppGraph/session path,
non-aligned rest 100 pt past page 3's aligned stop, where the old top-edge page was index 2 and the centre/readout page is
index 3):

- `W-C2-SESSION`: `surface.currentPage` → `graph.page` → `DocState.currentPage` → the persisted `session.pss` all equal the
  centre/readout page (index 3).
- `W-C2-AUTO-PLACE`: `placeSavedSignature()` with no tap puts the draft on that same readout page at its FR-17 anchor.

The `AppGraph.enterPlacement` comment now states the same contract; no placement geometry, reveal behaviour or master
changed.
