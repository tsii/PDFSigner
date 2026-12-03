# FR-12 — orchestrator-side device finding (2026-12-03 03:05Z, emulator-5560, frozen candidate ddcc4b9 / APK 20be9786…)

## Result: the white-area defect REPRODUCES on the frozen candidate — the retry fix (c039fd3) does NOT cover this path.

Method: fw4.pdf page 1 open in Browse → 22 chained MTInject pinch-in gestures centred on the f1_01 field
(per-gesture factor ≈1.14, measured via glyph height 9 px → 27 px) → settle.

Observed (evidence files in this directory):
- `s03_zoomMax.png` (light): the page rectangle (x111–1125, y423–1836) is **uniformly white, fill ratio 1.0**;
  ink only in the app bar (y0–400) and the bottom bar (y1800–2400). Zero page ink.
- `s05_dark.png` / `s06_now.png` (dark, after a uimode activity recreate): page crop (1409×951) mean **255.0,
  min 255, max 255** — pure white, 22 text px total. So the blank survives an activity recreate.
- `s07_after_pan.png`: after ONE vertical swipe (viewport change) the same page crop has mean 240.8 and
  **76 030 text px** — the content is back.

## Conclusion
The tiles are not rendered for the settled deep-zoom viewport and **nothing re-requests them**, so the blank
persists indefinitely (across recomposition and even an activity recreate) until a NEW viewport-changing
gesture arrives. Exactly the client's report. The delivered retry logic is bounded at 3 attempts
(150/300/450 ms) and then gives up permanently for that tile at that transform.

## Minimal fix direction (for the lane)
1. Reset/extend the retry budget on every viewport change (transform generation) instead of a per-tile
   permanent give-up, and
2. Raise the retry schedule to a slow-renderer-tolerant backoff (e.g. 6 attempts: 150/300/600/1200/2400/4800 ms),
   and
3. On "settled" (gesture end + delivery drain), re-request any still-missing visible tile once.
Keep the happy path unchanged (no retry when a tile succeeds).
