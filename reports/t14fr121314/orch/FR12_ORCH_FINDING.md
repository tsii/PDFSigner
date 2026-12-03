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

## CORRECTION (2026-12-03 03:22Z) — the reproduction above is RETRACTED

Instrumented the delivery path (`FR12DBG` logcat) and re-ran the same 14-gesture pinch chain on the
round-3 build. The log shows the surface asked for and CACHED the visible tiles:

    page=0 scale=11.68 zoom=8.0 grid=2 userVis=PdfRect(left=134.8, bottom=184.2, top=307.4, right=222.1)
    watchdog missing=false pending=0 visible=2 rounds=0

`missing=false` means both visible tiles are present in the cache — they were rendered; the region
they cover (`y 184…307` of a 792 pt page, left quarter) is simply **blank paper in the W-4**. So the
white screen I measured at extreme zoom was the page's own whitespace, NOT a failed render. After a
clean start the same build draws the page with 1 813 773 page-ink pixels at a 58 px glyph median.

What that leaves: the round-1/2/3 hardening (bounded retries, transform-generation budget reset,
slow-renderer backoff, delivery-independent settled self-heal, stuck-pending heal) addresses a
mechanism that demonstrably existed in the code (a failed or dropped tile was never re-requested),
and it is now pinned by tests — but the client's exact symptom was NOT reproduced on this emulator.
The delivery note must say that honestly instead of claiming a device-proven fix.
