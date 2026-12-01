# S06_preview rationale (amended master)

Design seat only. No acceptance, review, or validation judgement is expressed here.

1. Amendment to accepted S06 free-text masters (portrait 412x916, light + dark); final browse appearance, frame geometry (x90 y300 w220 h64 rx6, dash 6 4) and editor sheet are pixel-true to S06.
2. Authorization: planner-approved L0, chain exec-9cd04a49; client feature request FR-5 (50% opacity placement preview while placing free text).
3. Change: new placement-preview state — dashed box at the exact target rect with fill-opacity 0.5; text at the same anchor/baseline as final (x110 y330, 17sp, opacity 0.5); size caption at the same position (x110 y352, 11sp, opacity 0.5).
4. Preview renders above the sheet scrim at true 50% alpha so the landing position reads while the editor is open; after Done the full-opacity final appears at the identical rect and baseline.
5. Handles omitted in preview (non-interactive; nothing draggable yet); dashed frame geometry unchanged.
6. State annotation in 11sp secondary at y292: "placement preview - 50% - final lands exactly here".
7. Precedent: S07a-style amendment set; accepted S06 files untouched.
