# D-R1 — Real-device defect dossier (client report, 2026-11-30)

Device: Pixel 10 Pro XL, GrapheneOS. Candidate: 89da730 / APK 21c6459f (delivered + installed).
Source: the client's direct report after first device session. The T14 emulator suite was 12/12 GREEN
on this artifact — the defects below are real-device findings; each is classified by likely cause
class. Emulator-coverage notes state honestly what the suite could not cover (documented boundaries:
pinch injection impossible on the emulator; the suite ran PORTRAIT ONLY; real-device feel was
explicitly the client's post-handover step per OW-30).

## Defect list

| ID | Client report | Class | Likely component | Emulator-reproducible? |
|---|---|---|---|---|
| DR-1 | Home (S01) "Open PDF" button: SAF picker shows NO PDFs in the chosen directory | Wiring bug (the SAME function via the top-bar hamburger WORKS per DR-9 — different launch site) | S01 picker launch (wrong MIME/type/EXTRA vs. the hamburger path) | YES (SAF picker behavior) |
| DR-2 | Share-INTO-app works | (not a defect — confirmation the ACTION_SEND intake path works on device) | — | — |
| DR-3 | Signature: place ✓, move ✓, **resize ✗** (pinch has no effect) | Gesture conflict suspect: the surface's pan/zoom may consume the pinch (the placement pinch = ScaleGestureDetector in SignaturePlacementInput; T14 recorded rescale as "unit-pinned only — no pinch injection path on this harness" — NEVER device-verified) | SignaturePlacementInput vs. DocumentSurface gesture router | PARTIAL (gesture routing logic testable; real pinch needs device) |
| DR-4 | Once a signature exists, it CANNOT be re-created/replaced in-app | Missing affordance (T14 observation, booked OW-91 as "non-blocking" — the client DISAGREES: it is blocking for them) | Signature capture entry state machine | YES (affordance logic) |
| DR-5 | Free text: typing + size selection work in the editor, but the text **does not appear over the PDF** | Rendering/transform on real device (emulator RENDERS it — ACC rounds saw the item on page; suspect the same class as the R2 bug: Compose skipping/stale layout, or density/scale-dependent geometry) | FreeText overlay rendering | YES (robustness + possibly reproducible via density configs) |
| DR-6 | **Pen width does NOT vary with finger velocity on device** (core feature F3) | Input/timing class: velocity measured from event timing; real-device event streams differ from the emulator's synthetic injection (T4a math is unit-proven; T4b's wiring measured a latency proxy on the emulator — the on-device sampling path is the suspect) | ink/width profile wiring (event source → StrokeBuilder) | PARTIAL (the wiring path + fallback widths testable; real finger timing needs device) |
| DR-7 | Top-bar share icon on an edited document does NOT open the share sheet | Wiring bug (callback dead) | ShareSender wiring from the top bar | YES |
| DR-8 | Export sheet's "Share" button triggers SAVE instead of sharing | Wiring bug — callbacks crossed (save/share swapped in the S07 sheet) | S07 export sheet buttons | YES |
| DR-9 | Hamburger "Open PDF" (top bar) WORKS while the S01 button does not | Evidence for DR-1's diagnosis | — | — |
| DR-10 | Portrait, from page 2: previous pages overlap/cover the top bar → share unreachable | Layout/scroll-bounds class: the page stack scrolls OVER the chrome on the real device (different aspect/density than the emulator's 1236x2748) | DocumentSurface layout / chrome z-order/viewport | YES (density/aspect configs) |
| DR-11 | Landscape: the Pen/Text/Sign bottom menu is so tall that NO document is visible | Missing responsive layout — the emulator matrix ran PORTRAIT ONLY (suite gap, honestly: landscape was never validated) | :ui responsive layout | YES (rotate the emulator) |
| DR-12 | Back button (top-left) dead | Wiring bug (BackHandler missing/not wired) | chrome back handler | YES |

## Cross-cutting notes
- DR-7/DR-8 point at a share-vs-save wiring confusion; the T14 suite's share evidence ("share sheet with application/pdf — logcat START lines") evidently covered the ACTION_SEND intake, NOT the share-out path — a suite coverage gap to close in the re-validation.
- DR-3/DR-6 are the two defects the emulator CANNOT fully verify (pinch injection; real finger event timing). The repair must therefore ship unit/Robolectric witnesses for the LOGIC plus on-emulator evidence for what is coverable, and the client's device remains the final judge (per OW-30).
- DR-10/DR-11 demand a form-factor matrix in the re-validation: portrait+landscape, the device's real aspect class.
- DR-4 is a scope ruling: T14 booked "no re-capture" as non-blocking; the client overrules — re-capture becomes a required affordance (masters S04 capture flow must be re-enterable).

## Process notes
- This dossier goes to the project Planner (per the client's usual-route instruction + the 2026-11-30 routing precedent: project planning routes to the Kimi seat, NOT DeepSeek).
- All fixes follow the standing pipeline: plan → lanes (non-visual: GLM 5.3 Verda; visual: China-GLM5.4 per the model mapping) → reviews (author ≠ reviewer) → merge → full re-validation (T14-style suite + the form-factor matrix + the share-out gap) → new SHA → re-delivery via tools/smtp_delivery.py (the proven transport).
