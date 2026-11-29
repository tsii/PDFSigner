# Advisory Log

Every consultation is logged here: question, advice/recommendation, decision, where applied.

| Date (UTC) | Seat / role | Question | Recommendation / advice | Decision | Where applied |
|---|---|---|---|---|---|
| 2026-11-30 | `my/China-Deepseek-v4-pro` (complex task planning) | UI stack for PDF Signer: Jetpack Compose vs classic Views vs hybrid (constraints: N1 input latency for velocity-sensitive finger pen, PDF pan/zoom/fling with overlays, Material 3, minSdk = current stable Android, GrapheneOS/no GMS, no network permission, small APK, OSS licences) | Deliberate hybrid: Compose for app chrome + a single `AndroidView`-hosted custom View/ViewGroup owning the whole document surface (tiled software-Canvas PDF rendering, ink, overlay widgets). Risks: Compose/View IME & touch interop, double-buffering latency, large-page memory (LRU tile cache). First prototype: velocity-sensitive ink stroke with synchronous draw, benchmarked. | Adopted as binding. | `docs/PROJECT_DESCRIPTION.md` §7 (UI stack row) |
| 2026-11-30 | Wallclock seat — planned route `openrouter/moonshotai/kimi-k3.1-pro` | Wallclock pre-consultation (workstream shape) | Route failed with 401 "API key expired" (OpenRouter); no output produced | Re-issued case-by-case on the documented fallback `my/claude-opus-5-5`. **Note: the expired OpenRouter key silences all Kimi and Muse seats until renewed** — deputy, wallclock, lead, escalation (Kimi) and design work (Muse) must use their documented fallbacks until then. | `docs/ADVISORY_LOG.md` (this row); wallclock re-spawn logged in run records |
