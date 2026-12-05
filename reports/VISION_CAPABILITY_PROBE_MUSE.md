# Vision capability probe — Muse 1.3 Spark (2026-12-04)

## Setup
- Purpose: controlled smoke test whether `openrouter/meta/muse-spark-1.3` can actually see image input in this harness.
- Probe image: `artifacts/vision_probe/probe_a.png` (generated with Pillow from a fixed seed; not committed, git-ignored), sha256
  `96a503a5f2081f96fc7b6be319dd34422f78e20ed54ae132da7f395c25456158`, 720 x 480 px.
- The test instances received only the neutral file path and no description of the content. They were asked to use the read tool once and to state `SEES_IMAGES: YES/NO` plus a precise description. Ground truth was known programmatically.
- Ground truth: beige background (245,245,220); red rectangle with black outline top-left; green triangle with black outline top-center; blue ellipse/circle with black outline bottom-right; bold black text "MUSE-4729" lower-center. Text-region dark-pixel check: 5591 pixels (non-vacuous).

## Result — Muse 1.3 Spark (`openrouter/meta/muse-spark-1.3`, exec-22a391b8)
Verbatim answer:

> SEES_IMAGES: YES
> Background pale cream/off-white.
> Top-left: red rectangle with black outline, landscape orientation.
> Top-center: green triangle with black outline, pointing up.
> Bottom-right: blue circle with black outline.
> Center text in bold black: "MUSE-4729", partially overlapping the blue circle.
> Image is wide, roughly ~700x470 px aspect.

Score: all three shapes, their colours and positions correct; background colour correct within naming tolerance; text read exactly; aspect ratio correct. **VERDICT: SEES_IMAGES = YES (5/5 content features).** The earlier absence of a vision proof for the marketing seat is hereby closed: Muse 1.3 Spark did receive and interpret image pixels in this harness.

## Control — Qwen3.8 Flash Next (`my/my-qwen38-flash-next`, exec-17c88c93)
Same neutral prompt and same image. Verbatim answer:

> SEES_IMAGES: NO
> The harness dropped the image payload ("tool image omitted: model does not support images"), so no pixel content reached me. I cannot see the image content and will not invent a description.

This is a harness/route delivery result for this subagent configuration, not evidence that the underlying Qwen model is inherently blind. It nevertheless means the earlier 2026-11-24 Qwen vision-route evidence does not transfer to this exact subagent path without re-validation. In particular, `SEES_IMAGES: YES` in a main-chat read does not prove that a spawned subagent on the same model receives image payloads.

## Consequences for the marketing material
- The R1/R2 marketing seat (Muse 1.3 Spark) was image-capable in this harness; the earlier lack of a vision proof is corrected, not the asset provenance.
- The marketing images were still produced/composited programmatically, and no independent design-board visual verdict was obtained. The client feedback about presentation quality therefore remains a design/iteration issue, not a blindness issue.
- Any future vision-routed subagent must be smoke-tested on its actual provider/route before its visual verdict is relied upon.
