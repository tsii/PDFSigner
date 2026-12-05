# R3 icon blind-reading tests (neutral fresh instances, no hints)

Method: fresh `openrouter/meta/muse-spark-1.3` instance per image, neutral prompt, only the 48x48 PNG path, no other files. The reader describes shapes and gives its first real-world reading. IC-7 requires "sign/signature/pen" AND "document/page", with no forbidden reading.

## Test 1 — direction_a_r2/icon_48.png (pre-production concept, commit 06ebbdf)
- Instance: exec-45e2f66e (2026-12-05)
- Reading: "A diagonal orange-yellow pen/pencil with a dark tip overlays it from upper-right to lower-center. The icon most likely represents writing, annotating or signing a document."
- Result: **PASS** (pen/signing/document present; no forbidden reading). Board pass 2 used this as IC-7 evidence.

## Test 2 — corrected production icon from commit 0c336c0 (direction_a_r2 after A2 fixes)
- Instance: exec-05e099e6 (2026-12-05)
- Reading: "I see a very small, low-resolution rounded-square icon, mostly light/whitish with blurry dark-blue lettering in the center. The shape looks like a tiny app tile; the mark inside resembles the text 'App'. It most likely represents a generic application placeholder / app icon."
- Result: **FAIL** — no pen/sign/document reading; generic application placeholder. The numeric IC/PC fixes did not preserve the reading. Production acceptance is blocked until a candidate passes.

## Follow-up
Three new candidates are being generated in `docs/fdroid/concepts/r3/icon_candidates/` with a larger, clearer pen/signature composition. Each will receive the same neutral blind test before any feature-graphic or fastlane work.
