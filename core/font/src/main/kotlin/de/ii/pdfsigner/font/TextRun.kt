package de.ii.pdfsigner.font

import de.ii.pdfsigner.core.PdfRect

/**
 * ONE text run extracted from a page — the stage-2 input unit (D-F2-font, T6 stages 2–3).
 *
 * A run is one contiguous piece of page text (typically one text-showing operation /
 * one line fragment) with its axis-aligned bounding box in **PDF user-space
 * coordinates** (y pointing up, the binding coordinate contract of [PdfRect]), the
 * font size in pt, and the typeface family the run was set in.
 *
 * The type is engine-independent on purpose: the `:font` module holds the stage-2/3
 * *logic*; the engine-backed extraction (pdfbox-android `PDFTextStripper`) lives in
 * `:pdfbox` (`PdfBoxTextRuns`) and merely produces [TextRun]s.
 *
 * @property rect bounding box of the run's glyphs; for a single-line run this spans the
 *           glyph boxes above the baseline (the ignored descent makes the box slightly
 *           tighter than the full line box — irrelevant for the nearest-run metric).
 * @property sizePt the effective font size of the run in pt (`> 0` for usable runs).
 * @property family the typeface the run is set in (e.g. "Helvetica"); `null` when the
 *           engine could not name it.
 */
data class TextRun(
    val text: String,
    val rect: PdfRect,
    val sizePt: Float,
    val family: String?,
)
