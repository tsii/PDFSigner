# FR-13/FR-14 integration

- Replaced the all-fields mask with a per-field text/choice editor and reading-order Previous/Next controls.
- Done commits only the active text draft; Cancel discards drafts; option selection commits immediately.
- Text size defaults through `FormTextSizes`/`resolvedTextSize`; A-/A+ uses `TextSizeLadder`; sizes reset on document reopen.
- Field hit-testing now precedes empty-page text placement while retaining free-text and signature-placement priority.
- Offline gate: `:ui:testDebugUnitTest :app:testDebugUnitTest :app:frHarnessTest :session:test :forms:test :export:test :app:assembleDebug` — BUILD SUCCESSFUL.
- **Incomplete:** widget-anchored over-scrim ghost, auto-pan/focus and S08-accurate controls are not wired.
- **Incomplete:** retained sizes are applied to the live form engine but are not passed to the exporter, which reopens the source PDF; exported custom sizes therefore are not guaranteed.
- The gate does not establish visual acceptance or cover these missing paths. Not ready for handover.
