package de.ii.pdfsigner.ui.document.fake

import de.ii.pdfsigner.core.PdfRect

/**
 * Known MediaBox geometry of the fake document used by the fake page provider
 * ([FakeTileSource]) — T3R's stand-in until the real PDF engine (T2R) lands.
 *
 * 10 pages (≥8 required), deliberately mixed:
 * - pages 0–5: A4 portrait, zero-origin MediaBox (0, 0, 841.89, 595.276 in
 *   constructor order left/bottom/top/right);
 * - page 6: A4 landscape;
 * - page 7: US Letter portrait;
 * - page 8: A4 portrait with **non-zero MediaBox origin** (36pt, 24pt) — the OW-13
 *   inheritance concern: geometry math must not assume a (0,0) origin;
 * - page 9: US Letter landscape with non-zero origin (18pt, 18pt).
 *
 * NOTE on PdfRect: constructor order is (left, bottom, top, right) — y first in the
 * upper slot. All literals below follow it.
 */
object FakeDocumentPages {

    val MEDIA_BOXES: List<PdfRect> = listOf(
        PdfRect(0f, 0f, 841.890f, 595.276f),   // 0
        PdfRect(0f, 0f, 841.890f, 595.276f),   // 1
        PdfRect(0f, 0f, 841.890f, 595.276f),   // 2
        PdfRect(0f, 0f, 841.890f, 595.276f),   // 3
        PdfRect(0f, 0f, 841.890f, 595.276f),   // 4
        PdfRect(0f, 0f, 841.890f, 595.276f),   // 5
        PdfRect(0f, 0f, 595.276f, 841.890f),   // 6  A4 landscape
        PdfRect(0f, 0f, 792f, 612f),           // 7  US Letter
        PdfRect(36f, 24f, 865.890f, 631.276f), // 8  A4, non-zero origin (OW-13)
        PdfRect(18f, 18f, 630f, 810f),         // 9  Letter landscape, non-zero origin
    )

    const val PAGE_COUNT: Int = 10
}
