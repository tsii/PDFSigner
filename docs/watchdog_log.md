# Watchdog Log — PDF Signer

One line per event: timestamp (UTC), trigger, observation, action, result. `Aktion` column uses
`dok-fix | orch-fix | wallclock` per §4.6.

| Timestamp | Trigger | Observation | Action (Aktion) | Result |
|---|---|---|---|---|
| 2026-11-29 21:26 | Date check after wallclock seat flagged ledger dates | Ledger/ADVISORY_LOG entries were dated 2026-11-30; actual date 2026-11-29 21:26 UTC | Corrected dates in DUTY_LEDGER.md and ADVISORY_LOG.md (dok-fix) | Dates accurate |
| 2026-11-29 21:26 | Wallclock seat flagged RC-2 history as unfit for fresh project | `AGENTS.md` client-directive section carried the old project's RC-2 FAIL (0/17) bullet | Removed RC-2 bullet as foreign-project history; screen-masters design standard retained (dok-fix) | AGENTS.md coherent for this project |
| 2026-11-29 21:26 | OpenRouter 401 (API key expired) | Kimi and Muse seats (deputy, wallclock, lead, escalation, design) unreachable | Substituted documented fallback `my/claude-opus-5-5` for wallclock; design seat deferred (orch-fix) | Consultation continued without blocking |
| 2026-11-29 21:26 | Watchdog seat contradiction AGENTS.md vs harness §11.3 | AGENTS.md named DeepSeek Flash Verda watchdog; harness §11.3 names GLM 5.4 (later operator directive) | Aligned AGENTS.md watchdog bullet to `my/China-GLM5.4` (dok-fix) | Single watchdog route across both files |
| 2026-11-29 21:40 | Client supplied renewed OpenRouter API key | Old key expired (401), Kimi and Muse seats down; live probe of both models via the new key returned OK | Key entered into local pi configuration (`~/.pi/agent/models.json`, mode 600, never committed/logged); registered `moonshotai/kimi-k3.1-pro` and `meta/muse-spark-1.3` with live-verified metadata (context 1,048,576; Kimi reasoning-capable; both text+image input); corrected Muse route string in AGENTS.md / ORCHESTRATOR_HARNESS.md / PLAN_CONSOLIDATED.md to `openrouter/meta/muse-spark-1.3` (dok-fix) | All Kimi and Muse seats back online; in-flight wallclock consult on Opus continues (no rerun); T12 design can use the Muse seat once T1 lands |
