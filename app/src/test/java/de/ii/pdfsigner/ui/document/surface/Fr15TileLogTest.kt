package de.ii.pdfsigner.ui.document.surface

import de.ii.pdfsigner.core.TileRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FR-15 T8 witness (log-shape contract, reports/FR15_E2E_PLAN.md): the exact field
 * sets of the two diagnostic lines. The client's logcat filters and the E2E scripts
 * parse these fields — field names, order and outcome vocabulary are the contract.
 * The emission paths are pinned in [de.ii.pdfsigner.ui.document.Fr15SurfaceWitnessTest]
 * (audit) and [de.ii.pdfsigner.ui.document.real.Fr15ProviderWitnessTest] (render).
 */
class Fr15TileLogTest {

    @Test
    fun `render line carries tile key zoom px outcome ms and queueDepth`() {
        val line = Fr15TileLog.renderLine(
            TileRequest(2, 1, 3, 8f), 1024, 512,
            Fr15TileLog.OUTCOME_OK, renderMs = 42, queueDepth = 3,
        )
        assertEquals(
            "tile=2:1:3 zoom=8.0 px=1024x512 outcome=ok ms=42 queueDepth=3",
            line,
        )
    }

    @Test
    fun `outcome vocabulary is ok blank dims and exception class`() {
        assertEquals("ok", Fr15TileLog.OUTCOME_OK)
        assertEquals("blank", Fr15TileLog.OUTCOME_BLANK)
        assertEquals("dims", Fr15TileLog.OUTCOME_DIMS)
        assertEquals(
            "exception:java.lang.OutOfMemoryError",
            Fr15TileLog.outcomeException(java.lang.OutOfMemoryError()),
        )
        val line = Fr15TileLog.renderLine(
            TileRequest(0, 0, 0, 4f), 512, 512,
            Fr15TileLog.outcomeException(java.lang.OutOfMemoryError()), 5, 0,
        )
        assertTrue(line.contains("outcome=exception:java.lang.OutOfMemoryError"))
    }

    @Test
    fun `audit line carries gen zoom scale visible cachedVisible pending healRounds cacheBytes`() {
        val line = Fr15TileLog.auditLine(
            gen = 7, zoom = 8f, scale = 4.532f, visible = 12, cachedVisible = 9,
            pending = 2, healRounds = 1, cacheBytes = 61_234_567L,
        )
        assertEquals(
            "gen=7 zoom=8.0 scale=4.53 visible=12 cachedVisible=9 pending=2 " +
                "healRounds=1 cacheBytes=61234567",
            line,
        )
    }
}
