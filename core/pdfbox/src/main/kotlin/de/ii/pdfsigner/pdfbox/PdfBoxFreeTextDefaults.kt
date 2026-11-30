package de.ii.pdfsigner.pdfbox

import com.tom_roush.pdfbox.pdmodel.PDDocument
import de.ii.pdfsigner.font.FieldFitHeuristicFallback
import de.ii.pdfsigner.font.SurroundingTextRuns
import de.ii.pdfsigner.freetext.FreeTextDefaults

/**
 * T7 — engine-backed default-size assembly for free text (duty D-F4-freetext):
 * composes the free-text [FreeTextDefaults] over the SAME port-backed stage-2/3
 * providers the form-field chain uses (T6 stages 2–3, reports/T6-stage23.md):
 *
 * - stage 2: [PdfBoxTextRuns] (one run per text-showing op, user-space rects,
 *   top-down→y-flip);
 * - stage 3: [FieldFitHeuristicFallback] (T6's ONE documented heuristic);
 * - OW-17 face mapper: [PdfBoxFontFaceMapper] over the document's AcroForm `/DR`
 *   (lenient — no AcroForm/`/DR` maps nothing).
 *
 * Stage 1 is structurally N/A for free text (see [FreeTextDefaults]). Assemble once
 * per open document — `PdfBoxTextRuns` caches per-page extraction, so repeated
 * placements on the same page are cheap.
 *
 * OW-40 caveat (inherited from `PdfBoxTextRuns`): valid for unrotated pages; rotated
 * pages need the T13/T14 surface-transform policy before stage-2 geometry is trusted.
 */
fun freeTextDefaults(document: PDDocument): FreeTextDefaults = FreeTextDefaults(
    surrounding = SurroundingTextRuns(PdfBoxTextRuns(document)::runsOn),
    heuristic = FieldFitHeuristicFallback(),
    faceMapper = PdfBoxFontFaceMapper(document.documentCatalog.acroForm),
)
