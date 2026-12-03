# FR-13/FR-14 integration

- Replaced the all-fields mask with a per-field text/choice editor and reading-order Previous/Next controls.
- Done commits only the active text draft; Cancel discards drafts; option selection commits immediately.
- Text size defaults through `FormTextSizes`/`resolvedTextSize`; A-/A+ uses `TextSizeLadder`; sizes reset on document reopen.
- Field hit-testing now precedes empty-page text placement while retaining free-text and signature-placement priority.
- Offline gate: `:ui:testDebugUnitTest :app:testDebugUnitTest :app:frHarnessTest :session:test :forms:test :export:test :app:assembleDebug` — BUILD SUCCESSFUL.
- **Incomplete:** widget-anchored over-scrim ghost, auto-pan/focus and S08-accurate controls are not wired.
- **Incomplete:** retained sizes are applied to the live form engine but are not passed to the exporter, which reopens the source PDF; exported custom sizes therefore are not guaranteed.
- The gate does not establish visual acceptance or cover these missing paths. Not ready for handover.

## FINAL
- Added widget-rect over-scrim ghost using the surface transform and document clip.
- Added Form field title, label, shared S06 stepper, navigation and Cancel/Done controls.
- Added focus and sheet-position-driven pan; bounded surface scrolling can still leave bottom-of-document widgets obscured.
- Threaded in-memory committed sizes to the exporter for both modes; no session-format change.
- Descoped dedicated new export/geometry witnesses and visual matching-state acceptance; existing green tests do not establish either.
- Offline gate: all seven requested tasks BUILD SUCCESSFUL; D8 warns API 37 unsupported (maximum 36).
- Not ready for handover: auto-pan edge cases and S08 visual acceptance remain unverified.
