| 2026-11-30T16:52:31Z | R1-a1 | lane start: dossier read, launching diff of S01 vs hamburger launch sites | running |
| 2026-11-30T17:17:30Z | R1-a2 | restart: fresh start after abort of R1-a1; reading dossier + defect sites | running |
| 2026-11-30T17:52Z | R1-a2 | DR-1/7/8/12 fixed in :app wiring; witnesses written; battery run started | running |
| 2026-11-30T18:02Z | R1-a2 | :app 189/189, :ui, :session green (one Gradle run); APK built | running |
| 2026-11-30T18:12Z | R1-a2 | DONE: fixes + witnesses green, master-witnesses 0 px deviation, commit on lane/r1-wire | done |

# R1-WIRE — D-R1 repair lane 1/3 (attempt R1-a2) — result

**Summary (≤20 lines):**
- **DR-1 picker parity:** Code evidence: the delivered candidate had ONE launch site (one
  `rememberLauncherForActivityResult`) shared by the S01 pill and the overflow item — the
  dossier's "different launch site" is not supported by the code; both entries sent the
  SAME `androidx.activity.result.contract.OpenDocument` intent (verified against
  activity-1.13.0 bytecode: ACTION_OPEN_DOCUMENT + wildcard type + EXTRA_MIME_TYPES, but
  NO `CATEGORY_OPENABLE` — the androidx omission). Repair: one explicit contract
  (`OpenPdfDocumentContract` + `openPdfPickerIntent`, `OpenPdfPickerContract.kt`) with the
  platform-documented idiom — `CATEGORY_OPENABLE` + explicit `application/pdf` (type AND
  EXTRA_MIME_TYPES) — for BOTH entries (entry-labelled, equivalence pinned).
- **DR-7 share-out:** `SurfaceHostScreen` never passed `onShare` → the S02 top-bar icon was
  dead. Wired to the proven T10 path: export (background, OW-46) → `ACTION_SEND` chooser,
  FileProvider grant, OW-73 cleanup on return.
- **DR-8 untangling:** the Share button's first press armed `pendingExport` and detoured
  into SAF `CreateDocument` (the reported "Share saves"). Removed the share↔save coupling
  (`pendingExport`/`onSaveTargetPicked` gone from AppGraph/host): Share = ACTION_SEND,
  always. The save leg stays an engine capability (SafSave/CreateDocument, pinned at the
  engine tier — SaveShareWitnessTest), no longer triggered by any share entry.
- **DR-12 back:** new one-source `AppGraph.backAction()` drives BOTH the chrome back and
  the system BackHandler: sheet → dismiss; armed tool → clear; document → S01
  (`releaseDocument`, WIP stays — D-F6); S01 → system finish. Was dead: S02's back was
  `exitToBrowse` (a no-op in Browse).
- **Witnesses:** `R1WireWitnessTest` (4 Robolectric tests): picker parity per entry,
  share-out ACTION_SEND+grant vs save CreateDocument (no cross-talk), back matrix,
  cold+warm secondary ACTION_SEND (OW-89 guard holds for SEND; VIEW already pinned by
  Ow89RecreationGuardWitnessTest). Emulator (acc3_a37): S07 Share → ChooserActivity,
  S02 share icon → ChooserActivity, S01 pill + overflow item → the SAME DocumentsUI
  PickActivity, back matrix live, 0 FATAL EXCEPTION in the crash buffer.
- **Batteries:** one heavy Gradle run: :app 189/189, :ui, :session — all green; APK built.

**Side-by-side pointers (master-witness, carried ACC verdict):**
- `reports/reviews/renders_r1_wire/side_S01_open_empty_light.png` (master | render)
- `reports/reviews/renders_r1_wire/side_S07_export_share_light.png` (master | render)
- Renders `raw/render_S01_light.png` / `raw/render_S07_light.png` vs the approved ACC#6
  frames of the same states: **0 px deviation below the status bar** (all residual px are
  the status-bar clock/icons, y 18–53 — environmental). No visible deviation beyond the
  bugfix → carried design verdict holds; no orchestrator stop needed. Raw + SHA256SUMS in
  `reports/reviews/renders_r1_wire/`.

**Honest notes for review/orchestrator:**
1. DR-1's on-device cause cannot be proven from code (single launch site); the
   platform-idiom repair is the defensible fix, but the client's device remains the final
   judge (OW-30). R4-VALIDATE should drive BOTH picker entries on the emulator matrix.
2. The S07 filename field edit still does not change the exported/staged file name
   (pre-existing behaviour of `SaveShareEngine.export` — suggested name from ExportNaming;
   NOT in the DR-1/7/8/12 scope of this lane; flagged for the orchestrator, not silently
   changed).
3. Back-to-S01 leaves the persisted WIP (D-F6): a cold start reopens it — consistent with
   the existing finish/relaunch semantics; a config change after closing re-consumes the
   launch hand-over (OW-89 guard keys on "no document outcome yet" — same as process death).
4. Emulator harness note: an overflow tap during the open's Loading window hit no menu
   (state not settled) and a stray BACK finished the empty app — correct S01 behaviour,
   captured in the capture log; the pass was redone with the menu open.
