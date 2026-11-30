- [2026-11-30T01:12:39Z] FTF-a1 START — attempt begins: add FreeTextItem.family (additive, BOUNDED, wallclock Option A); next: read frozen contract, T7 :freetext seam, T11 :session PssCodec, OW-55/56 docs, then implement contract+propagation+codec+tests.
- [2026-11-30T01:14:08Z] FTF-a1 READING DONE — frozen contract, T7 :freetext seam (engine.place/rebuildItem, FreeTextSession.contractItems), T11 PssCodec (hand-rolled binary, NO internal payload version yet — introduced per ruling), OW-55/56 rows, REVIEW_T7_freetext P2-1/P2-2 read. Design: family as trailing nullable data-class member; codec payload v2 via leading marker 'PSVF'+int32 version, legacy payloads (no marker) decode via codec-internal legacy branch → family=null.
- [2026-11-30T01:14:53Z] FTF-a1 IMPLEMENTED — contract family field + :freetext seam (engine.place/rebuildItem carry family; 3 test files updated) + PssCodec payload v2 (PSVF marker + int32 version 2, family presence-tag in freeText records, codec-internal legacy branch → family=null) + new PssCodecFamilyTest (5 witnesses). Starting the one Gradle battery run.
- [2026-11-30T01:16:21Z] FTF-a1 BATTERIES — first run failed (cross-module smart cast + missing test import + legacy branch still parsing family bytes); fixed; final run (--rerun-tasks): :freetext 26 tests, :session 30 tests, :core test task (no test sources, compile-only) — 0 failures. :ui/:app untouched (grep: type references only, no FreeTextItem constructions → additive default keeps them compiling). Committing.

## Summary (FTF-a1)

1. **Contract (OW-55):** `FreeTextItem.family: String? = null`, trailing defaulted member — every pre-existing construction compiles unchanged; KDoc: resolved/effective face (face-mapped at placement), null = unresolved (legacy/fallback).
2. **Propagation seam:** `FreeTextEngine.place` now writes `resolution.family` into the item; `FreeTextPlacement.rebuildItem` preserves `placement.family` across text/size edits — the contract item in `DocState.freeTexts` carries the face T9/T11 consume. Tests: engine/session/placement-round-trip assert `item.family == placement.family` ("Helvetica" witness, null fallback witness).
3. **Session (OW-56):** PssCodec payload v2 — free-text records gain a family presence tag (0 = null, 1 = string); NO SESSION_SCHEMA_VERSION bump (stays 1).
4. New `PssCodecFamilyTest` (5 witnesses): family round-trip (null + non-null), marker/version/envelope assertion, legacy v1 payload decode → family null, store-level legacy load + lazy re-save upgrade, newer-format refusal. Full-state round-trip/cold-restart tests extended with families.
5. Scope respected: :forms/:ui/app untouched; RULE 14: no scans; offline.

### Codec-version mechanics chosen (flag per ruling)
- The ruling presumed an existing internal payload version — PssCodec had NONE; I **introduced** one (`PssCodec.PSSE_PAYLOAD_VERSION = 2`, public const).
- Payload v2 = 4-byte marker `"PSVF"` + int32 version `2` before the old layout; free-text records extended with the family tag.
- Legacy detection: first 4 bytes of a legacy payload are a URI byte length; `0x50535646` (~1.3 GB URI) is structurally impossible → marker peek is collision-free (absurd edge = truncation refusal, never a guess).
- "Migration/load path" = codec-internal: legacy payloads decode through the `legacyFormat` branch with family = null (pre-OW-55 behaviour); unknown newer versions are refused (`SessionFormatException`, no guessing). Upgrade is lazy: next save writes v2; envelope schema version untouched, so the OW-7 migration chain is not involved.
