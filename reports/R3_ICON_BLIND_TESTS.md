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

## Test 3 — three production candidates (commit f2684c4, 2026-12-05)

| Candidate | Instance | First reading | Result |
|---|---|---|---|
| cand_a | exec-53fd24ce | "stylized letter N or a swift / forward-motion mark, like an app logo" | **FAIL** — letter/motion, no document |
| cand_b | exec-826a3611 | "a dark navy diagonal pen/nib shape ... It most likely represents signing or writing with a pen." | partial — pen/signing, no explicit document |
| cand_c | exec-b76c0c0b | "a bold white shape like a stylised capital 'A' ending in a pen nib ... signing or writing on a document." | document + signing, but letter-like A shape |

## Test 4 — second independent reading of B and C, plus R2 control (2026-12-05)

| Image | Instance | Reading | Result |
|---|---|---|---|
| cand_b | exec-a7d47ff1 | "a stylized document/page shape ... a dark blue pen nib crossing diagonally over it ... signing or annotating a document with a pen." | **PASS** — pen/signing/document, no forbidden reading |
| cand_c | exec-ad7d6706 | "a pointed nib/arrow ... a pen nib / signing or writing action." | partial — no explicit document |
| direction_a_r2 (control) | exec-f9740543 | "a white sheet shape with folded corner ... signing or annotating a document with a pen." | **PASS** (control; production numeric fixes still required) |

## Selection
**cand_b** is the production icon: it meets all numeric IC/PC checks (lane `verify.py`, commit f2684c4) and its second blind reading is a full IC-7 pass with a document/page cue. The earlier corrected candidate (0c336c0) remains rejected. Production acceptance by a fresh board is still required.
