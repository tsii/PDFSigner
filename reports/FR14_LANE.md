# FR-14 Lane L2 report (branch lane/fr14-removal, base 2ae447a, commit 8a1639d)

**Removed** (design paper FR-14, clean removal):
- `ui/src/main/kotlin/de/ii/pdfsigner/ui/screens/S05FieldEditors.kt` (282 lines: unlabelled 7-input mask, FieldEditor sealed type, raw `f1_01[0]`-style labels, no Done affordance).
- S05 registry coherence: `PreviewScreen.S05` entry + Content case + 2 preview composables (Previews.kt); `ps_sheet_fields_title/country/delivery` strings; ui-preview `--es screen` doc line. `docs/design/S05_field_editors_*.svg` untouched (archive-only) — one stale S02/S05 comment in PlaceholderPage.kt left as-is (code reference none).

**Added**:
- `ui/src/main/kotlin/de/ii/pdfsigner/ui/screens/FieldNavRow.kt` — pure `FieldNavRow` step control (Previous/Next + "label · i of n") and `fieldReadingOrder()` (page asc → topmost first in PDF user space → leftmost first; `-1` page sorts last). No AppGraph wiring — L4's patch in `reports/FR14_L4_PATCH.md` (14 lines, file:line refs for PdfSignerApp.kt:52/137/878-894/908-936 and AppGraph.kt:1269-1271/1302-1315).

**Witness conversions (ruling (c), minimal)**:
- `AppInteractionModesTest.kt:166-192` and `Acc3RepairWitnessTest.kt:261-292` flipped from unified-sheet framing to per-field semantics: tap → one targeted `editingField`, Done commits ONLY that field's draft; new assertions prove a side draft on another text field never lands in `fieldValues`. Red until L4 applies the patch item 6 (commitFieldEditor per-field).

**Gates** (app modules untouched in branch):
- `./gradlew --offline :ui:testDebugUnitTest :ui:compileDebugKotlin` → **BUILD SUCCESSFUL**
- `./gradlew --offline :ui-preview:compileDebugKotlin` → **BUILD SUCCESSFUL**
