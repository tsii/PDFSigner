package de.ii.pdfsigner.session

import de.ii.pdfsigner.core.DocState
import de.ii.pdfsigner.core.FieldValue
import de.ii.pdfsigner.core.FreeTextItem
import de.ii.pdfsigner.core.InkStroke
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.SESSION_SCHEMA_VERSION
import de.ii.pdfsigner.core.SessionState
import de.ii.pdfsigner.core.SignaturePlacement
import de.ii.pdfsigner.core.StrokePoint
import de.ii.pdfsigner.core.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * Witness T11 — cold-restart semantics at the storage-abstraction level (D-F6-session,
 * extended per the wallclock ruling: saved WIP re-opens after a COLD process start, not
 * merely suspend/resume): save through one store instance, load through a COMPLETELY NEW
 * instance — no shared in-memory state but the persisted bytes. The on-device cold
 * process restart (real lifecycle, real file) is T13's emulator witness.
 */
class ColdRestartTest {

    @Test
    fun `save with store A, load with a fresh store B - full WIP survives`() {
        val storage = InMemorySessionStorage()
        val state = wipState()

        // Process 1: user fills the document, every state change saves.
        SessionStoreImpl(storage).save(state)

        // Process 2: cold start, a brand-new store instance reads the persisted bytes.
        val restarted = SessionStoreImpl(storage)

        assertEquals(LoadResult.Loaded(state), restarted.loadResult())
    }

    @Test
    fun `restarted WIP is editable again - clear works through the new instance`() {
        val storage = InMemorySessionStorage()
        SessionStoreImpl(storage).save(wipState())

        val restarted = SessionStoreImpl(storage)
        restarted.clear()

        assertSame(LoadResult.Empty, restarted.loadResult())
    }

    private fun wipState(): SessionState = SessionState(
        schemaVersion = SESSION_SCHEMA_VERSION,
        documentUri = Uri("content://com.android.externalstorage.documents/document/primary%3ADownload%2Fcontract.pdf"),
        doc = DocState(
            pageCount = 2,
            currentPage = 1,
            fieldValues = mapOf(
                "form1.name" to FieldValue.Text("Ada Lovelace\nsecond line ✓"),
                "form1.ok" to FieldValue.Checkbox(true),
                "form1.group" to FieldValue.Radio("choice2"),
                "form1.pick" to FieldValue.Dropdown("B"),
            ),
            inkStrokes = listOf(
                InkStroke(
                    page = 1,
                    colorArgb = 0xFF2196F3.toInt(),
                    baseWidth = 1.25f,
                    points = listOf(
                        StrokePoint(36f, 100f, 1.25f),
                        StrokePoint(40f, 98.5f, 1.0f),
                        StrokePoint(44f, 99f, 0.9f),
                    ),
                ),
            ),
            freeTexts = listOf(
                FreeTextItem(page = 0, text = "cold\nrestart", fontSizePt = 12f, position = PdfPoint(72f, 700f), family = "Times-Roman"),
            ),
            signaturePlacements = listOf(
                SignaturePlacement(page = 1, position = PdfPoint(480f, 90f), scale = 1.5f, rotationDegrees = -7.5f),
            ),
        ),
    )
}
