package de.ii.pdfsigner.pdfbox

import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSNumber
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationWidget
import de.ii.pdfsigner.core.FontResolutionContext
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.ResolutionStage
import de.ii.pdfsigner.font.AcroFormDaParser
import de.ii.pdfsigner.font.FieldFitHeuristicFallback
import de.ii.pdfsigner.font.Stage2Outcome
import de.ii.pdfsigner.font.SurroundingTextRuns
import de.ii.pdfsigner.font.ThreeStageFontResolver
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * T6 stages 2–3 — the FULL 3-stage chain witnessed on the authoritative T0a fixtures
 * (duty D-F2-font, JVM tier on the T2R parity pattern; ART rerun booked like T9):
 *
 * - font-declared.pdf  → stage 1 (DECLARED) with the OW-17 /DR-mapped face;
 * - font-undeclared.pdf → stage 2 (SURROUNDING_TEXT) with evidence of which run won;
 * - curved-text.pdf    → stage 3 (HEURISTIC_FALLBACK): zero extractable runs (the
 *   "text" is vector stroke outlines), field-fit heuristic.
 *
 * The nearest-run metric and the heuristic math are pinned separately in :font
 * (SurroundingTextRunsTest, FieldFitHeuristicFallbackTest); this class witnesses the
 * engine-backed end-to-end chain and the /DR COSName mapping (OW-17).
 */
class FontResolutionChainTest {

    @BeforeTest
    fun initPort() = PortTestInit.init() // port font resources via the shim context (JVM tier)

    private fun chain(doc: PDDocument): ThreeStageFontResolver = ThreeStageFontResolver(
        surroundingTextStage = SurroundingTextRuns(PdfBoxTextRuns(doc)::runsOn),
        heuristicFallbackStage = FieldFitHeuristicFallback(),
        faceMapper = PdfBoxFontFaceMapper(doc.documentCatalog.acroForm),
    )

    /** Context of a named AcroForm field: page + /Rect + /DA-derived declaration. */
    private fun fieldContext(doc: PDDocument, fieldName: String): FontResolutionContext {
        val field = requireNotNull(doc.documentCatalog.acroForm).getField(fieldName)
        val widget = field.widgets.first() as PDAnnotationWidget
        val cos = widget.cosObject
        val rectArr = cos.getDictionaryObject(COSName.getPDFName("Rect")) as COSArray
        val rect = PdfRect(
            left = (rectArr.getObject(0) as COSNumber).floatValue(),
            bottom = (rectArr.getObject(1) as COSNumber).floatValue(),
            top = (rectArr.getObject(3) as COSNumber).floatValue(),
            right = (rectArr.getObject(2) as COSNumber).floatValue(),
        )
        val declaredFont = cos.getString(COSName.getPDFName("DA"))
            ?.let { AcroFormDaParser.parse(it).toDeclaredFont() }
        val page = (0 until doc.numberOfPages).firstOrNull { i ->
            doc.getPage(i).annotations.any { it.cosObject === cos }
        } ?: 0
        return FontResolutionContext(page = page, fieldRect = rect, declaredFont = declaredFont)
    }

    // ------------------------------------------------- stage 1: font-declared.pdf

    @Test
    fun `font-declared resolves at stage DECLARED with the DR-mapped face`() {
        assertEquals(T0aFixtures.FONT_DECLARED_SHA256, T0aFixtures.sha256(T0aFixtures.FONT_DECLARED))
        PDDocument.load(T0aFixtures.bytes(T0aFixtures.FONT_DECLARED)).use { doc ->
            val ctx = fieldContext(doc, "declared_field")
            assertEquals("Helv", ctx.declaredFont?.name) // DA "/Helv 16 Tf 0 g"
            assertEquals(16f, ctx.declaredFont?.sizePt ?: -1f)
            val font = chain(doc).resolve(ctx)
            assertEquals(ResolutionStage.DECLARED, font.stage)
            assertEquals(16f, font.sizePt, 0f)
            assertEquals("Helvetica", font.family) // OW-17: Helv -> /DR face, not the raw name
        }
    }

    // --------------------------------------------- stage 2: font-undeclared.pdf

    @Test
    fun `font-undeclared infers the size from the nearest surrounding run`() {
        assertEquals(T0aFixtures.FONT_UNDECLARED_SHA256, T0aFixtures.sha256(T0aFixtures.FONT_UNDECLARED))
        PDDocument.load(T0aFixtures.bytes(T0aFixtures.FONT_UNDECLARED)).use { doc ->
            val ctx = fieldContext(doc, "undeclared_field")
            assertNull(ctx.declaredFont) // no /DA at all: stage 1 hands off cleanly
            assertEquals(0, ctx.page)
            assertEquals(PdfRect(150f, 610f, 640f, 400f), ctx.fieldRect) // (l, b, t, r)

            // Stage 2 with evidence: WHICH run won?
            val stage2 = SurroundingTextRuns(PdfBoxTextRuns(doc)::runsOn)
            val outcome = stage2.inferWithEvidence(ctx, partialFamily = null)
            assertTrue(outcome is Stage2Outcome.Inferred, "expected a stage-2 hit, got $outcome")
            outcome as Stage2Outcome.Inferred
            val nearest = requireNotNull(outcome.evidence.nearestRun)
            // The three 11 pt neighbours surround the field; 18/14/8 pt decoys sit far away.
            assertEquals(11f, nearest.sizePt, 0.01f)
            assertTrue(
                nearest.text.trim() in setOf(
                    "Above the field: this line is set in 11 pt Helvetica.",
                    "Left of the field: 11 pt.",
                    "Below the field: also 11 pt Helvetica text.",
                ),
                "nearest run must be one of the 11 pt neighbours, was '${nearest.text}'",
            )
            assertTrue(outcome.evidence.candidateRuns >= 3, "page must expose its text runs")
            assertTrue(
                outcome.evidence.nearestDistancePt!! < 25f,
                "nearest run must beat the 18 pt title (>= 80pt away), was " +
                    "${outcome.evidence.nearestDistancePt}pt",
            )

            // Full chain: stage 2 result (this document has no /DR, so the run family stays).
            val font = chain(doc).resolve(ctx)
            assertEquals(ResolutionStage.SURROUNDING_TEXT, font.stage)
            assertEquals(11f, font.sizePt, 0.01f)
            assertEquals("Helvetica", font.family)
        }
    }

    // ------------------------------------------------ stage 3: curved-text.pdf

    @Test
    fun `curved-text page yields no runs and the chain falls back to the heuristic`() {
        assertEquals(T0aFixtures.CURVED_TEXT_SHA256, T0aFixtures.sha256(T0aFixtures.CURVED_TEXT))
        PDDocument.load(T0aFixtures.bytes(T0aFixtures.CURVED_TEXT)).use { doc ->
            assertNull(doc.documentCatalog.acroForm) // free-text case (F4), no field at all
            val runs = PdfBoxTextRuns(doc)
            assertEquals(0, runs.runsOn(0).size, // stage 2 finds nothing: vector "text"
                "the curved text is stroke outlines, PDFTextStripper must not invent runs")

            // Field rectangle around the curve region; nothing declared anywhere.
            val ctx = FontResolutionContext(
                page = 0,
                fieldRect = PdfRect(150f, 520f, 620f, 420f),
                declaredFont = null,
            )
            val font = chain(doc).resolve(ctx)
            assertEquals(ResolutionStage.HEURISTIC_FALLBACK, font.stage)
            assertEquals(28f, font.sizePt, 0f) // 0.7 * 100pt height, clamped at the ceiling
            assertNull(font.family) // implementation default face (contract)
        }
    }

    @Test
    fun `heuristic evidence records the fitted geometry`() {
        PDDocument.load(T0aFixtures.bytes(T0aFixtures.CURVED_TEXT)).use { doc ->
            val ctx = FontResolutionContext(
                page = 0,
                fieldRect = PdfRect(150f, 520f, 620f, 420f),
                declaredFont = null,
            )
            val (font, evidence) = FieldFitHeuristicFallback().fallbackWithEvidence(ctx, null)
            assertEquals(ResolutionStage.HEURISTIC_FALLBACK, font.stage)
            assertEquals(100f, evidence.fieldHeightPt!!, 0f)
            assertEquals(70f, evidence.rawSizePt, 0f)
        }
    }

    // ------------------------------------------- OW-17: /DR name -> face mapping

    @Test
    fun `DR mapper resolves resource names to real faces (OW-17)`() {
        PDDocument.load(T0aFixtures.bytes(T0aFixtures.FONT_DECLARED)).use { doc ->
            val mapper = PdfBoxFontFaceMapper(doc.documentCatalog.acroForm)
            assertEquals("Helvetica", mapper.map("Helv"))  // /DR /Font /Helv -> Type1 Helvetica
            assertEquals("ZapfDingbats", mapper.map("ZaDb")) // /DR /Font /ZaDb -> Type1 ZapfDingbats
            assertNull(mapper.map("F1")) // page resource name, not an AcroForm /DR entry
            assertNull(mapper.map("NotDeclared"))
            assertNull(PdfBoxFontFaceMapper(null).map("Helv")) // no AcroForm at all
        }
    }

    @Test
    fun `document without DR still resolves the standard-14 default names - non-standard names stay null`() {
        PDDocument.load(T0aFixtures.bytes(T0aFixtures.FONT_UNDECLARED)).use { doc ->
            val mapper = PdfBoxFontFaceMapper(doc.documentCatalog.acroForm)
            // Observed engine fact (T6 stages 2-3, port 2.0.27 lineage): a form without
            // /DR still resolves the STANDARD-14 default resource names via
            // acroForm.defaultResources — the port auto-populates Helv/ZaDb there (spec:
            // viewers must provide them), which self-heals the T9R appearance-less trap
            // for standard names on this engine.
            assertEquals("Helvetica", mapper.map("Helv"))
            assertNull(mapper.map("F1")) // a NON-standard name stays unmapped without /DR
        }
    }
}
