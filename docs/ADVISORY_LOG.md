# Advisory Log

Every consultation is logged here: question, advice/recommendation, decision, where applied.

| Date (UTC) | Seat / role | Question | Recommendation / advice | Decision | Where applied |
|---|---|---|---|---|---|
| 2026-11-30 | `my/China-Deepseek-v4-pro` (complex task planning) | UI stack for PDF Signer: Jetpack Compose vs classic Views vs hybrid (constraints: N1 input latency for velocity-sensitive finger pen, PDF pan/zoom/fling with overlays, Material 3, minSdk = current stable Android, GrapheneOS/no GMS, no network permission, small APK, OSS licences) | Deliberate hybrid: Compose for app chrome + a single `AndroidView`-hosted custom View/ViewGroup owning the whole document surface (tiled software-Canvas PDF rendering, ink, overlay widgets). Risks: Compose/View IME & touch interop, double-buffering latency, large-page memory (LRU tile cache). First prototype: velocity-sensitive ink stroke with synchronous draw, benchmarked. | Adopted as binding. | `docs/PROJECT_DESCRIPTION.md` §7 (UI stack row) |
