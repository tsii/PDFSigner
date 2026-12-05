package de.ii.pdfsigner.ui.document.surface

import de.ii.pdfsigner.applog.AppLog
import de.ii.pdfsigner.core.TileRequest

/**
 * FR-15 diagnostic log lines (reports/FR15_E2E_PLAN.md — the field spec there is the
 * binding contract; consolidated in reports/FR15_DIAG_COMPARISON.md §4.1).
 *
 * Two tags, one per pipeline layer, so the client's next logcat discriminates the
 * residual device question in one shot:
 *  - [RENDER_TAG] (provider, ONE line per actual native render — LRU cache hits emit
 *    nothing): `tile=<page>:<tileX>:<tileY> zoom=<zoom> px=<w>x<h> outcome=<o> ms=<t>
 *    queueDepth=<n>` with `outcome ∈ {ok, blank, exception:<class>, dims}`.
 *    `blank` = all-white render at density 8 (verification pending); `exception` =
 *    the Throwable class that escaped the render; `dims` = the rotate/crop
 *    renderer-space mismatch policy skip.
 *  - [AUDIT_TAG] (surface, on viewport settle and on watchdog ticks with missing
 *    tiles): `gen=<g> zoom=<z> scale=<s> visible=<n> cachedVisible=<n> pending=<n>
 *    healRounds=<r> cacheBytes=<b>`.
 *
 * Reading guide (E2E plan, "Honest boundary"): `outcome=blank` ⇒ blank-success
 * mechanism present and handled; `outcome=exception:<class>` ⇒ native failure present
 * and handled; `cachedVisible < visible` with all-`ok` deliveries ⇒ eviction deficit
 * still biting; `queueDepth` large or render lines stopping ⇒ backlog / thread death.
 *
 * Pure formatters (JVM-testable) + thin `AppLog.i` emitters (Robolectric witnesses via
 * ShadowLog, T8).
 */
object Fr15TileLog {

    const val RENDER_TAG = "FR15TileRender"
    const val AUDIT_TAG = "FR15TileAudit"

    const val OUTCOME_OK = "ok"
    const val OUTCOME_BLANK = "blank"
    const val OUTCOME_DIMS = "dims"

    /** `exception:<class>` — e.g. `exception:java.lang.OutOfMemoryError`. */
    fun outcomeException(t: Throwable): String = "exception:" + t.javaClass.name

    /** Provider line — one per actual render (never per cache hit). */
    fun renderLine(
        request: TileRequest,
        pxW: Int,
        pxH: Int,
        outcome: String,
        renderMs: Long,
        queueDepth: Int,
    ): String =
        "tile=${request.page}:${request.tileX}:${request.tileY} " +
            "zoom=${"%.1f".format(request.zoom)} " +
            "px=$pxW" + "x" + "$pxH " +
            "outcome=$outcome " +
            "ms=$renderMs " +
            "queueDepth=$queueDepth"

    /** Surface audit line — settle + watchdog-with-missing snapshots. */
    fun auditLine(
        gen: Int,
        zoom: Float,
        scale: Float,
        visible: Int,
        cachedVisible: Int,
        pending: Int,
        healRounds: Int,
        cacheBytes: Long,
    ): String =
        "gen=$gen " +
            "zoom=${"%.1f".format(zoom)} " +
            "scale=${"%.2f".format(scale)} " +
            "visible=$visible " +
            "cachedVisible=$cachedVisible " +
            "pending=$pending " +
            "healRounds=$healRounds " +
            "cacheBytes=$cacheBytes"

    fun render(
        request: TileRequest,
        pxW: Int,
        pxH: Int,
        outcome: String,
        renderMs: Long,
        queueDepth: Int,
    ) {
        AppLog.i(RENDER_TAG) { renderLine(request, pxW, pxH, outcome, renderMs, queueDepth) }
    }

    fun audit(
        gen: Int,
        zoom: Float,
        scale: Float,
        visible: Int,
        cachedVisible: Int,
        pending: Int,
        healRounds: Int,
        cacheBytes: Long,
    ) {
        AppLog.i(AUDIT_TAG) { auditLine(gen, zoom, scale, visible, cachedVisible, pending, healRounds, cacheBytes) }
    }
}
