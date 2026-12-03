# FR-15 client evidence — white areas at high pinch zoom (real device, 2026-12-03)

**Source:** client message 2026-12-03 ~12:50 UTC, three attached screenshots, sight pass recorded
via the vision bridge (technical vision input; the client device is GrapheneOS on Pixel 10 Pro XL,
build `de2b4342…` = commit `53ce895` incl. round-3 self-heal).

## Client report (translated, original German preserved in the conversation)

> The two bugs from the last round are only partially fixed. I can now select the form fields, that
> is great. I can also type into them. What does NOT work well is pinch-zooming INTO the documents.
> From a certain zoom level parts of the PDF simply turn white. Interestingly, the text input fields
> [annotations] on top remain visible. I attach three graphics so you can have an expert examine them.

## Key diagnostic signals from the screenshots (vision-bridge sight pass)

1. **Image 1 (08:33, fit/near-fit):** W-4 page 1 fully rendered, normal state. Zoom slider handle
   mid-left. No defect.
2. **Image 2 (08:33, zoomed):** the UPPER part of the viewport is a **uniform white area** — the page
   region between "Step 1" content and the "Step 2" text block is blank; the text block itself renders
   below it. The client's own text annotations and all overlays (zoom slider, go-to-page, Pen/Text/Sign)
   remain visible. A small picture-in-picture overlay in the lower left (rounded panel showing the whole
   phone screen) is present — likely the OS screenshot/partial-capture preview from the client's capture
   method, NOT an app surface; not chased further.
3. **Image 3 (08:34, zoomed further):** page area is blank white with a light gray band at the bottom
   (page-edge/workspace background showing through); the three client-added purple text annotations
   ("dhakd", "bdbdbh", "hshb") remain rendered ON TOP of the white area.

## What this proves

- The **Compose overlay layer keeps drawing** (annotations, chrome) while the **tile-rendered page
  content is missing** → the defect is in the PDF tile pipeline (request/render/deliver/cache), not in
  the view/overlay stack.
- It occurs **above a certain zoom level** on the client's REAL device; our emulator-5560 could not
  reproduce it (instrumented run: visible tiles cached, `missing=false`; the earlier "whitespace at
  extreme zoom" reading was for OUR renders — the client's screenshots show mid-page regions going
  white that contain Step-1/Step-2 text in the fit view → genuinely missing tiles).
- Round-3 self-heal (bounded, max 5 heal rounds per viewport generation) did NOT prevent it on the
  real device → the tile requests either fail on the real renderer at that zoom (native render failure
  → null delivery) and exhaust the heal budget, or the requests are considered satisfied/stale and the
  heal never fires for the affected tiles.

## Emulator observations (ours, for contrast)

- emulator-5560 (gfxstream): deep-zoom renders always delivered tiles; no reproduction.
- Device difference candidates: native PdfRenderer bitmap allocation at high tile pixel sizes,
  memory pressure, different max texture/bitmap limits, vendor renderer failure modes.
