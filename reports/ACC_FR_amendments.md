# Design acceptance — FR-4 (S04b_cancel) and FR-5 (S06_preview) amendment master sets
Board: UI/UX acceptance, GLM5.4 fresh instance (author = Muse seat). Delta restart after abort #18. Main 476963c.
Method: element-wise diff of each amendment SVG against its accepted parent (light↔light, dark↔dark), idiom check against S03, rationale check.

## S04b_cancel — ACCEPT
- Portrait light/dark vs S04b_signature_place: only the action-row block differs (lines 34–37 → 34–40); all 33 preceding elements byte-identical (frame, handles, hint, sheet, title, caption).
- Row: Cancel x24 w113, Delete x149 w114, Done x275 w113, y736 h48 rx24, gaps 12, 24..388 = 364 — matches rationale §4.
- Idiom = S03_pen_sheet lines 36–39 exactly: outlined `stroke #79747E/#938F99`, label `15sp #6750A4/#D0BCFF weight 500`, filled Done `#6750A4/#D0BCFF`, label `#FFFFFF/#381E72`. Dark roles consistent.
- Landscape light/dark vs S04b_landscape: only the two-column row replaced by three stacked pills x592 w292, y204/264/324, end y372; caption y382 and all other elements unchanged. Hint block ends y182 → 22 px clearance; sheet ends y388 → 16 px below caption. No overlap.
- Touch: all pills h48, w≥113 ≥ 44 dp. Labels fit (Cancel ≈ 50 px in 113).
- Semantics: Cancel outlined (non-commit, same as S03 cancel-to-browse), Delete outlined, Done filled primary → hierarchy reads Cancel < Delete < Done. Order left-to-right / top-to-bottom Cancel→Delete→Done matches rationale §5 and the client wording (return to browse like Pen/Text).
- Rationale cites exec-9cd04a49, FR-4, idiom sources S03 + S06. Accepted S04b files untouched (git status clean outside the new folders).

## S06_preview — ACCEPT (1 note, non-blocking)
- Light/dark vs S06_free_text: the final-state block (rect, 17sp text, 11sp caption, top-left handle circles) is moved from below the sheet path to above the scrim (after `rgba(0,0,0,0.32)` rect) and re-styled: `fill-opacity 0.5` on the rect, `opacity 0.5` on both texts; handle circles removed; a state annotation added. Everything else identical (top bar, page, sheet, editor rows, A-/A+).
- Fidelity: rect `x90 y300 w220 h64 rx6 dash 6 4 stroke 2` and texts `x110 y330 17sp` / `x110 y352 11sp` are byte-identical in geometry to the accepted final state → same anchor/baseline. Colours unchanged (`#EADDFF/#21005D/#6750A4`, dark `#4F378B/#EADDFF/#D0BCFF`).
- Above-scrim rendering makes the landing position readable while the editor is open; non-interactive (no handles) as specified.
- Annotation `x90 y292 11sp #49454F / dark #CAC4D0` uses existing secondary tokens from the same file; sits 8 px above the box, no overlap with the page edge (y140..620) or sheet (y640).
- Note (P3, implementation-level): the ghost caption keeps the "drag to move" wording at 50 % alpha; the implementation may hide the caption in preview state without changing the master. No master change required.
- Rationale cites exec-9cd04a49, FR-5; accepted S06 files untouched.

Iteration 1 of 3 used for both sets; no REQUIRED_CHANGES.
