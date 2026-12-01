# FR3_UI_VISUALS — L3-UI lane step log (orchestrator-side completion, deputy exec-078583d0, abort-pattern closed at #22)

- Base: 7c99327 (main after L1.5a). Route: my/China-GLM5.4 (binding; two seat aborts #21/#22 -> disposition A).
- FR-4 (S04b_cancel, board-accepted): `SignaturePlacementScreen.onCancel: (() -> Unit)? = null` — null keeps the accepted pre-FR-4 states (pair / 142-row); non-null renders the amendment row: portrait Cancel x24 w113 outlined + Delete x149 w114 outlined + Done x275 w113 (y736 h48, 12 gaps, row 24..388); landscape three stacked full-width pills x592 w292 y204/264/324 (43dp spacer + 12dp gaps, ends y372). Geometry in `S04bCancelDimensions`.
- FR-5 (S06_preview, board-accepted): `FreeTextScreen.previewState: FreeTextPreviewState? = null` (offsetX/Y, width/height, text, sizePt); rendered AFTER SheetOverlay = ABOVE the scrim; `FreeTextPreviewFrame` = the final FreeTextItemFrame's content at the SAME anchor/baseline (shared FreeTextFrameMetrics + FreeTextItemTextStyle — fidelity BY CONSTRUCTION), background 50% alpha, text+caption 50% alpha, dashed 2dp 6/4 border at FULL alpha, NO handle, caption per master at 50%.
- Previews: PreviewScreen.S04bc + S06p entries (ACC tooling).
- Test infra: ui/src/test/resources/robolectric.properties (sdk=34, deputy ruling — the R3 SDK-23/0-pixel trap prevention).
- Witnesses: FrAmendmentWitnessTest 7 tests (portrait row 113+12+114+12+113 = x24/149/275, ends 388; landscape 204/264/324 ends 372, w292; touch-target floors; alpha 0.5; 2dp 6/4 dash; anchor/baseline fidelity numbers; the sdk pin). Pixel/whole-screen evidence = ACC renders + T14R (mandatory chain steps).
- Gates: :ui:testDebugUnitTest + :app:testDebugUnitTest + :app:assembleDebug BUILD SUCCESSFUL (2m 2s) — full battery + smoke.
