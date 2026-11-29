package dev.pdfsigner.fixtures

import org.apache.pdfbox.Loader
import org.apache.pdfbox.cos.COSArray
import org.apache.pdfbox.cos.COSDictionary
import org.apache.pdfbox.cos.COSName
import org.apache.pdfbox.cos.COSStream
import org.apache.pdfbox.cos.COSString
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDDocumentInformation
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.PDResources
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.apache.pdfbox.pdmodel.font.PDType1Font
import org.apache.pdfbox.pdmodel.font.Standard14Fonts
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAppearanceDictionary
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAppearanceStream
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationWidget
import org.apache.pdfbox.pdmodel.interactive.form.PDAcroForm
import org.apache.pdfbox.pdmodel.interactive.form.PDCheckBox
import org.apache.pdfbox.pdmodel.interactive.form.PDChoice
import org.apache.pdfbox.pdmodel.interactive.form.PDComboBox
import org.apache.pdfbox.pdmodel.interactive.form.PDRadioButton
import org.apache.pdfbox.pdmodel.interactive.form.PDSignatureField
import org.apache.pdfbox.pdmodel.interactive.form.PDTerminalField
import org.apache.pdfbox.pdmodel.interactive.form.PDTextField
import org.apache.pdfbox.pdmodel.interactive.form.PDVariableText
import org.apache.pdfbox.text.PDFTextStripper
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import java.time.Instant
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone
import kotlin.math.cos
import kotlin.math.sin

/**
 * T0a — Deterministic PDF test fixtures for the PDF Signer project.
 *
 * Generates 5 PDFs (deputy ruling A: the 5 enumerated files are authoritative):
 *  - multipage.pdf        >=5 pages, distinct page numbers (D-F1-multipage fixture)
 *  - form.pdf             all AcroForm field types: text, checkbox (checked), radio
 *                          group ("blue" selected), dropdown/choice, signature field
 *                          with real widget state — explicit /AP appearances, /AS and
 *                          /V (D-F2-fields / D-F2-sigfield)
 *  - font-declared.pdf    text field with declared font properties (stage 1, D-F2-font)
 *  - font-undeclared.pdf  text field without declared font, surrounded by text runs (stage 2)
 *  - curved-text.pdf      text as vector paths only, no font operators anywhere (stage 3)
 *
 * Determinism: fixed creation/modification dates, fixed name-derived document /ID,
 * same byte output on every run. The main() verifies this by generating everything
 * twice (once into a temp dir) and comparing SHA-256 hashes before exiting green,
 * and appends every invocation's hashes to a cross-JVM hash log
 * (reports/T0a_hash_log.md, OW-27).
 */
private val HELVETICA = PDType1Font(Standard14Fonts.FontName.HELVETICA)
private val HELVETICA_BOLD = PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD)
private val ZAPF_DINGBATS = PDType1Font(Standard14Fonts.FontName.ZAPF_DINGBATS)

/** Fixed creation date: 2026-01-01 00:00:00 UTC (deterministic across runs and timezones). */
private fun fixedCalendar(): Calendar = GregorianCalendar(TimeZone.getTimeZone("UTC")).apply {
    clear()
    set(2026, Calendar.JANUARY, 1, 0, 0, 0)
}

/**
 * Saves with a fixed, name-derived document /ID.
 *
 * PDFBox 3.x stamps a RANDOM /ID into the trailer at save time, which breaks
 * byte-for-byte determinism. Setting our own 16-byte ID (SHA-256 of the file
 * name, deterministic) makes COSWriter reuse it. Two identical entries are
 * written (original + modification ID, both fixed).
 */
private fun saveDeterministic(doc: PDDocument, target: File) {
    val idBytes = MessageDigest.getInstance("SHA-256")
        .digest("pdfsigner-t0a/${target.name}".toByteArray()).copyOf(16)
    val id = COSArray()
    id.add(COSString(idBytes))
    id.add(COSString(idBytes))
    doc.document.trailer.setItem(COSName.ID, id)
    doc.save(target)
}

private fun newDocument(): PDDocument {
    val doc = PDDocument()
    val info = PDDocumentInformation()
    info.creationDate = fixedCalendar()
    info.modificationDate = fixedCalendar()
    info.producer = "PDF Signer fixture generator (Apache PDFBox 3.0.3)"
    info.creator = "PDF Signer T0a fixture generator"
    info.title = "PDF Signer test fixture"
    doc.documentInformation = info
    return doc
}

private fun newPage(doc: PDDocument): PDPage {
    val page = PDPage(PDRectangle.A4)
    doc.addPage(page)
    return page
}

private fun text(
    cs: PDPageContentStream,
    value: String,
    x: Float,
    y: Float,
    font: PDType1Font = HELVETICA,
    size: Float = 11f,
) {
    cs.beginText()
    cs.setFont(font, size)
    cs.newLineAtOffset(x, y)
    cs.showText(value)
    cs.endText()
}

// ---------------------------------------------------------------------------
// 1) multipage.pdf
// ---------------------------------------------------------------------------

private fun generateMultipage(target: File) {
    newDocument().use { doc ->
        val pages = 6
        for (n in 1..pages) {
            val page = newPage(doc)
            PDPageContentStream(doc, page).use { cs ->
                text(cs, "PDF Signer Fixture - Multipage", 72f, 790f, HELVETICA_BOLD, 14f)
                text(cs, "Total pages: $pages", 72f, 770f, HELVETICA, 10f)
                // Distinct, easily machine-readable page number
                text(cs, "Page $n", 72f, 740f, HELVETICA_BOLD, 24f)
                text(cs, "This is body text on page $n.", 72f, 710f, HELVETICA, 11f)
                for (line in 1..(4 + n)) {
                    text(
                        cs,
                        "Lorem ipsum dolor sit amet, consectetur adipiscing elit (page $n, line $line).",
                        72f,
                        (680f - line * 16f),
                        HELVETICA,
                        11f,
                    )
                }
            }
        }
        saveDeterministic(doc, target)
    }
}

// ---------------------------------------------------------------------------
// 2) form.pdf — all AcroForm field types
// ---------------------------------------------------------------------------

private fun placeWidget(widget: PDAnnotationWidget, page: PDPage, x: Float, y: Float, w: Float, h: Float) {
    widget.rectangle = PDRectangle(x, y, w, h)
    widget.page = page
    widget.setPrinted(true)
    page.annotations.add(widget)
}

/**
 * OW-22: builds a deterministic widget appearance stream — one fixed content string,
 * bounding box [w]x[h] pt, optional [resources] (only the checkbox "on" state needs
 * the ZapfDingbats font for the check mark).
 */
private fun appearanceStream(
    doc: PDDocument,
    w: Float,
    h: Float,
    content: String,
    resources: PDResources? = null,
): PDAppearanceStream {
    val ap = PDAppearanceStream(doc)
    ap.bBox = PDRectangle(w, h)
    if (resources != null) ap.resources = resources
    ap.stream.createOutputStream().use { it.write(content.toByteArray()) }
    return ap
}

/**
 * OW-22: wires a widget's normal-appearance dictionary onto the widget:
 * `/AP << /N << /<state> << appearance stream >> ... >> >>`.
 *
 * The /AP and /N dictionaries are marked DIRECT: PDFBox's COSWriter otherwise
 * serializes them as separate indirect objects (`/AP 15 0 R` -> `<< /N 16 0 R >>`
 * -> `<< states >>`), and poppler 22.12 (pdftoppm) only resolves the /AS state
 * name when /N is a direct subdictionary — with the indirect chain it treats the
 * /N reference as a stream and silently draws nothing. With direct dictionaries
 * every plain viewer tested (poppler 22.12 pdftoppm, Ghostscript 10) renders the
 * appearance. The appearance streams themselves stay indirect (required for
 * streams and handled by all viewers).
 */
private fun setNormalAppearances(widget: PDAnnotationWidget, states: Map<String, PDAppearanceStream>) {
    val normal = COSDictionary()
    normal.setDirect(true)
    for ((state, ap) in states) normal.setItem(COSName.getPDFName(state), ap.cosObject)
    val apDict = PDAppearanceDictionary()
    apDict.cosObject.setDirect(true)
    apDict.cosObject.setItem(COSName.N, normal)
    widget.appearance = apDict
}

/** Checkbox: empty 20x20 pt border box ("off" visual state). */
private const val CHECKBOX_OFF =
    "q\n0.75 w\n0.375 0.375 19.25 19.25 re\nS\nQ\n"

/** Checkbox: border box + ZapfDingbats check mark (character "4", 13 pt). */
private const val CHECKBOX_ON =
    "q\n0.75 w\n0.375 0.375 19.25 19.25 re\nS\nBT\n/ZaDb 13 Tf\n0 g\n4.0 4.2 Td\n(4) Tj\nET\nQ\n"

/** Radio: 18x18 pt circle outline ("off" visual state). */
private const val RADIO_OFF =
    "q\n0.75 w\n0 g\n9 0.375 m\n13.75 0.375 17.625 4.25 17.625 9 c\n17.625 13.75 13.75 17.625 9 17.625 c\n" +
        "4.25 17.625 0.375 13.75 0.375 9 c\n0.375 4.25 4.25 0.375 9 0.375 c\ns\nQ\n"

/** Radio: circle outline + filled inner dot ("on" visual state). */
private const val RADIO_ON =
    "q\n0.75 w\n0 g\n9 0.375 m\n13.75 0.375 17.625 4.25 17.625 9 c\n17.625 13.75 13.75 17.625 9 17.625 c\n" +
        "4.25 17.625 0.375 13.75 0.375 9 c\n0.375 4.25 4.25 0.375 9 0.375 c\ns\n" +
        "9 4.6 m\n11.77 4.6 13.4 6.23 13.4 9 c\n13.4 11.77 11.77 13.4 9 13.4 c\n" +
        "6.23 13.4 4.6 11.77 4.6 9 c\n4.6 6.23 6.23 4.6 9 4.6 c\nf\nQ\n"

private fun generateForm(target: File) {
    newDocument().use { doc ->
        val page = newPage(doc)
        val acroForm = PDAcroForm(doc)
        doc.documentCatalog.acroForm = acroForm

        // Shared default resources for appearance generation (deterministic standard-14 fonts)
        val dr = PDResources()
        dr.put(COSName.getPDFName("Helv"), HELVETICA)
        dr.put(COSName.getPDFName("ZaDb"), ZAPF_DINGBATS)
        acroForm.defaultResources = dr
        acroForm.defaultAppearance = "/Helv 11 Tf 0 g"

        // OW-23: a document with a signature field conventionally flags
        // /SigFlags 3 (SignaturesExist | AppendOnly).
        acroForm.setSignaturesExist(true)
        acroForm.setAppendOnly(true)

        // OW-22 decision — /NeedAppearances is deliberately NOT set (absent = false):
        // every widget carries explicit, complete /AP normal appearances for all of
        // its states, so even the plainest viewer renders the /AS state without
        // regenerating anything. /NeedAppearances true would ask the viewer to rebuild
        // appearances itself, which plain viewers (and the app under test) may not
        // implement, and would invite compliant viewers to discard the hand-built
        // ones. Absent-/AP + NeedAppearances=true is the fallback of real-world forms
        // that cannot ship appearances — we can, so we ship them instead.

        PDPageContentStream(doc, page).use { cs ->
            text(cs, "PDF Signer Fixture - AcroForm (all field types)", 72f, 790f, HELVETICA_BOLD, 14f)
            // Labels for the fields below
            text(cs, "Full name (text field):", 72f, 705f)
            text(cs, "Subscribe (checkbox):", 72f, 655f)
            text(cs, "Colour (radio group):", 72f, 605f)
            text(cs, "red", 130f, 660f, HELVETICA, 9f)
            text(cs, "blue", 230f, 660f, HELVETICA, 9f)
            text(cs, "Country (dropdown / choice):", 72f, 545f)
            text(cs, "Sign here (signature field):", 72f, 455f)
        }

        // Text field
        val textField = PDTextField(acroForm)
        textField.partialName = "full_name"
        acroForm.fields.add(textField)
        textField.defaultAppearance = "/Helv 12 Tf 0 g"
        placeWidget(textField.widgets[0], page, 200f, 700f, 240f, 22f)
        textField.setValue("Jane Doe")

        // Checkbox (PDButton has no DA property in PDFBox 3 -> set /DA on the COS dict)
        val checkBox = PDCheckBox(acroForm)
        checkBox.partialName = "subscribe"
        acroForm.fields.add(checkBox)
        checkBox.cosObject.setItem(COSName.DA, COSString("/ZaDb 12 Tf 0 g"))
        placeWidget(checkBox.widgets[0], page, 200f, 650f, 20f, 20f)

        // OW-22: real checkbox state — build the on/off normal appearances FIRST
        // (PDFBox's PDCheckBox.check() reads the on-state name from the widget /AP;
        // without /AP it silently set the empty name), then check() sets /V and
        // the widget's /AS to the "on" name ("Yes").
        val cbRes = PDResources()
        cbRes.put(COSName.getPDFName("ZaDb"), ZAPF_DINGBATS)
        setNormalAppearances(
            checkBox.widgets[0],
            mapOf(
                "Off" to appearanceStream(doc, 20f, 20f, CHECKBOX_OFF),
                "Yes" to appearanceStream(doc, 20f, 20f, CHECKBOX_ON, cbRes),
            ),
        )
        checkBox.check()

        // Radio group (2 options)
        val radio = PDRadioButton(acroForm)
        radio.partialName = "colour"
        radio.exportValues = listOf("red", "blue")
        radio.setWidgets(listOf(PDAnnotationWidget(), PDAnnotationWidget()))
        acroForm.fields.add(radio)
        radio.cosObject.setItem(COSName.DA, COSString("/ZaDb 12 Tf 0 g"))
        placeWidget(radio.widgets[0], page, 115f, 630f, 18f, 18f)
        placeWidget(radio.widgets[1], page, 215f, 630f, 18f, 18f)

        // OW-22: per-option appearances — each kid's /AP normal dictionary carries the
        // shared "Off" state plus its own on-state named by the export value, so
        // setValue("blue") resolves the kid on-names from /AP and sets /V=/blue with
        // the kids' /AS (/Off on "red", /blue on "blue"). Without /AP this was a
        // silent no-op (/V stayed the empty name).
        val radioOff = appearanceStream(doc, 18f, 18f, RADIO_OFF)
        val radioOn = appearanceStream(doc, 18f, 18f, RADIO_ON)
        setNormalAppearances(radio.widgets[0], mapOf("Off" to radioOff, "red" to radioOn))
        setNormalAppearances(radio.widgets[1], mapOf("Off" to radioOff, "blue" to radioOn))
        radio.setValue("blue")

        // Dropdown / choice
        val combo = PDComboBox(acroForm)
        combo.partialName = "country"
        acroForm.fields.add(combo)
        combo.options = listOf("Germany", "France", "Italy", "Spain")
        combo.defaultAppearance = "/Helv 12 Tf 0 g"
        placeWidget(combo.widgets[0], page, 200f, 540f, 160f, 22f)
        combo.setValue("Germany")

        // Signature field
        val sigField = PDSignatureField(acroForm)
        sigField.partialName = "signature"
        acroForm.fields.add(sigField)
        placeWidget(sigField.widgets[0], page, 200f, 430f, 260f, 80f)

        saveDeterministic(doc, target)
    }
}

// ---------------------------------------------------------------------------
// 3a) font-declared.pdf — stage 1: field declares its font properties
// ---------------------------------------------------------------------------

private fun generateFontDeclared(target: File) {
    newDocument().use { doc ->
        val page = newPage(doc)
        val acroForm = PDAcroForm(doc)
        doc.documentCatalog.acroForm = acroForm
        val dr = PDResources()
        dr.put(COSName.getPDFName("Helv"), HELVETICA)
        dr.put(COSName.getPDFName("ZaDb"), PDType1Font(Standard14Fonts.FontName.ZAPF_DINGBATS))
        acroForm.defaultResources = dr

        PDPageContentStream(doc, page).use { cs ->
            text(cs, "PDF Signer Fixture - Font declared (stage 1)", 72f, 790f, HELVETICA_BOLD, 14f)
            text(cs, "Body text at 12 pt surrounds the field below.", 72f, 750f, HELVETICA, 12f)
            text(cs, "The field's /DA declares Helvetica 16 Tf, so filling must use 16 pt.", 72f, 530f, HELVETICA, 12f)
        }

        val field = PDTextField(acroForm)
        field.partialName = "declared_field"
        acroForm.fields.add(field)
        // Stage-1 signal: explicit, valid font declaration (font name + size).
        field.defaultAppearance = "/Helv 16 Tf 0 g"
        placeWidget(field.widgets[0], page, 100f, 620f, 300f, 26f)
        // Value left empty on purpose: the app under test fills it and must honour the DA.

        saveDeterministic(doc, target)
    }
}

// ---------------------------------------------------------------------------
// 3b) font-undeclared.pdf — stage 2: infer from surrounding text runs
// ---------------------------------------------------------------------------

private fun generateFontUndeclared(target: File) {
    newDocument().use { doc ->
        val page = newPage(doc)
        val acroForm = PDAcroForm(doc)
        doc.documentCatalog.acroForm = acroForm

        PDPageContentStream(doc, page).use { cs ->
            text(cs, "PDF Signer Fixture - Font undeclared (stage 2)", 72f, 790f, HELVETICA_BOLD, 14f)
            // Surrounding text runs at 11 pt (nearest to the field rectangle)
            text(cs, "Above the field: this line is set in 11 pt Helvetica.", 100f, 660f, HELVETICA, 11f)
            // OW-26: label shortened so it ends at ~x=102 — well clear of the widget
            // rect (x >= 150); the previous "Left of the field: 11 pt." run ended at
            // ~x=161 and overlapped the rect by ~11 pt.
            text(cs, "Left: 11 pt.", 40f, 630f, HELVETICA, 11f)
            text(cs, "Below the field: also 11 pt Helvetica text.", 100f, 590f, HELVETICA, 11f)
            // Distant, different sizes that must NOT win over the nearest runs
            text(cs, "Title at 18 pt, far away.", 72f, 720f, HELVETICA_BOLD, 18f)
            text(cs, "Small print at 8 pt, far away.", 72f, 550f, HELVETICA, 8f)
        }

        val field = PDTextField(acroForm)
        field.partialName = "undeclared_field"
        acroForm.fields.add(field)
        placeWidget(field.widgets[0], page, 150f, 610f, 250f, 30f)
        // Stage-2 signal: NO /DA at all — font properties must be inferred
        // from the surrounding text runs (expected: Helvetica ~11 pt).
        field.cosObject.removeItem(COSName.DA)

        saveDeterministic(doc, target)
    }
}

// ---------------------------------------------------------------------------
// 3c) curved-text.pdf — stage 3: no font operators, letters are vector paths
// ---------------------------------------------------------------------------

/**
 * Minimal polyline "font": each glyph is a list of polylines in a unit box
 * (x in [0, 0.8], y in [0, 1], y up). Only path operators are emitted.
 */
private val GLYPHS: Map<Char, List<List<FloatArray>>> = mapOf(
    'P' to listOf(listOf(ar(0f, 0f), ar(0f, 1f), ar(0.55f, 1f), ar(0.8f, 0.85f), ar(0.8f, 0.65f), ar(0.55f, 0.55f), ar(0f, 0.55f))),
    'D' to listOf(listOf(ar(0f, 0f), ar(0f, 1f), ar(0.5f, 1f), ar(0.85f, 0.75f), ar(0.85f, 0.25f), ar(0.5f, 0f), ar(0f, 0f))),
    'F' to listOf(listOf(ar(0f, 0f), ar(0f, 1f), ar(0.75f, 1f)), listOf(ar(0f, 0.55f), ar(0.6f, 0.55f))),
    'S' to listOf(listOf(ar(0.8f, 0.9f), ar(0.2f, 1f), ar(0f, 0.8f), ar(0.35f, 0.55f), ar(0.65f, 0.5f), ar(0.8f, 0.25f), ar(0.4f, 0f), ar(0f, 0.15f))),
    'I' to listOf(listOf(ar(0.2f, 1f), ar(0.8f, 1f)), listOf(ar(0.5f, 1f), ar(0.5f, 0f)), listOf(ar(0.2f, 0f), ar(0.8f, 0f))),
    'G' to listOf(listOf(ar(0.8f, 0.85f), ar(0.35f, 1f), ar(0f, 0.65f), ar(0f, 0.35f), ar(0.35f, 0f), ar(0.8f, 0.15f), ar(0.8f, 0.4f), ar(0.45f, 0.4f))),
    'N' to listOf(listOf(ar(0f, 0f), ar(0f, 1f), ar(0.8f, 0f), ar(0.8f, 1f))),
    'E' to listOf(listOf(ar(0.7f, 1f), ar(0f, 1f), ar(0f, 0f), ar(0.7f, 0f)), listOf(ar(0f, 0.5f), ar(0.55f, 0.5f))),
    'R' to listOf(listOf(ar(0f, 0f), ar(0f, 1f), ar(0.55f, 1f), ar(0.8f, 0.85f), ar(0.8f, 0.65f), ar(0.55f, 0.55f), ar(0f, 0.55f)), listOf(ar(0.55f, 0.55f), ar(0.8f, 0f))),
    'C' to listOf(listOf(ar(0.8f, 0.85f), ar(0.3f, 1f), ar(0f, 0.7f), ar(0f, 0.3f), ar(0.3f, 0f), ar(0.8f, 0.15f))),
    'U' to listOf(listOf(ar(0f, 1f), ar(0f, 0.2f), ar(0.2f, 0f), ar(0.6f, 0f), ar(0.8f, 0.2f), ar(0.8f, 1f))),
    'V' to listOf(listOf(ar(0f, 1f), ar(0.4f, 0f), ar(0.8f, 1f))),
    'T' to listOf(listOf(ar(0f, 1f), ar(0.8f, 1f)), listOf(ar(0.4f, 1f), ar(0.4f, 0f))),
    'X' to listOf(listOf(ar(0f, 1f), ar(0.8f, 0f)), listOf(ar(0f, 0f), ar(0.8f, 1f))),
    ' ' to emptyList(),
)

private fun ar(x: Float, y: Float) = floatArrayOf(x, y)

/**
 * Draws [text] along a circular arc (letters stand upright, tangentially spaced)
 * using only path operators — no font, no text-showing operators at all.
 */
private fun drawCurvedText(
    cs: PDPageContentStream,
    text: String,
    cx: Float,
    cy: Float,
    radius: Float,
    startAngleDeg: Double,
    size: Float,
) {
    val advance = size * 0.95f
    cs.setLineWidth(size * 0.07f)
    var theta = Math.toRadians(startAngleDeg)
    for (ch in text.uppercase()) {
        val up = floatArrayOf(cos(theta).toFloat(), sin(theta).toFloat())   // letter up = radial
        val tangent = floatArrayOf(sin(theta).toFloat(), -cos(theta).toFloat()) // left-to-right along arc
        val baseX = cx + radius * up[0]
        val baseY = cy + radius * up[1]
        for (polyline in GLYPHS[ch] ?: emptyList()) {
            for ((i, pt) in polyline.withIndex()) {
                val gx = baseX + pt[0] * size * tangent[0] + pt[1] * size * up[0]
                val gy = baseY + pt[0] * size * tangent[1] + pt[1] * size * up[1]
                if (i == 0) cs.moveTo(gx, gy) else cs.lineTo(gx, gy)
            }
        }
        theta -= advance / radius
    }
    cs.stroke()
}

private fun generateCurvedText(target: File) {
    newDocument().use { doc ->
        val page = newPage(doc)
        PDPageContentStream(doc, page).use { cs ->
            // Text rendered purely as vector paths along curves: stage-3 fixture.
            // Nothing here uses Tf/Tj/TJ — the words "PDF SIGNER" and "CURVED TEXT"
            // are polylines, so no font can be resolved from the content stream.
            drawCurvedText(cs, "PDF SIGNER", cx = 297f, cy = 300f, radius = 260f, startAngleDeg = 120.0, size = 26f)
            drawCurvedText(cs, "CURVED TEXT", cx = 297f, cy = 620f, radius = 160f, startAngleDeg = 115.0, size = 18f)
        }
        saveDeterministic(doc, target)
    }
}

// ---------------------------------------------------------------------------
// Determinism verification + sha256 list
// ---------------------------------------------------------------------------

private fun sha256(file: File): String =
    MessageDigest.getInstance("SHA-256").digest(file.readBytes())
        .joinToString("") { "%02x".format(it) }

private fun generateAll(outDir: File) {
    outDir.mkdirs()
    generateMultipage(File(outDir, "multipage.pdf"))
    generateForm(File(outDir, "form.pdf"))
    generateFontDeclared(File(outDir, "font-declared.pdf"))
    generateFontUndeclared(File(outDir, "font-undeclared.pdf"))
    generateCurvedText(File(outDir, "curved-text.pdf"))
}

private fun checkMultipage(file: File) {
    Loader.loadPDF(file).use { doc ->
        check(doc.numberOfPages >= 5) { "multipage.pdf must have >= 5 pages, got ${doc.numberOfPages}" }
        val extracted = PDFTextStripper().getText(doc)
        for (n in 1..doc.numberOfPages) {
            check(extracted.contains("Page $n")) { "multipage.pdf missing page number $n" }
        }
    }
}

private fun checkForm(file: File) {
    Loader.loadPDF(file).use { doc ->
        val acroForm = doc.documentCatalog.acroForm
        check(acroForm != null) { "form.pdf has no AcroForm" }
        val fields = acroForm.fields
        check(fields.filterIsInstance<PDTextField>().size == 1) { "missing text field" }
        check(fields.filterIsInstance<PDCheckBox>().size == 1) { "missing checkbox" }
        val radio = fields.filterIsInstance<PDRadioButton>()
        check(radio.size == 1 && radio[0].widgets.size == 2) { "missing radio group with 2 options" }
        check(fields.filterIsInstance<PDChoice>().size == 1) { "missing dropdown/choice field" }
        check(fields.filterIsInstance<PDSignatureField>().size == 1) { "missing signature field" }

        // OW-23: /SigFlags 3 (SignaturesExist | AppendOnly) — sig field present.
        val sigFlags = acroForm.cosObject.getInt(COSName.SIG_FLAGS)
        check(sigFlags == 3) { "form.pdf: AcroForm /SigFlags must be 3, got $sigFlags" }

        // OW-22: stateful checkbox — /AP with Off+Yes states (non-empty streams),
        // /V == /AS == "Yes", and the active state resolves to a real appearance.
        val cb = fields.filterIsInstance<PDCheckBox>()[0]
        val cbStates = normalAppearanceStates(cb.widgets[0], "checkbox 'subscribe'")
        check(cbStates.keys.map { it.name }.containsAll(listOf("Off", "Yes"))) {
            "form.pdf: checkbox /AP must carry Off + Yes states, got ${cbStates.keys.map { it.name }}"
        }
        check(cbStates.values.all { it.stream.toByteArray().isNotEmpty() }) {
            "form.pdf: checkbox appearance streams must be non-empty"
        }
        check(cb.getValue() == "Yes") { "form.pdf: checkbox /V must be 'Yes', got '${cb.getValue()}'" }
        val cbAs = cb.widgets[0].appearanceState
        check(cbAs?.name == "Yes") { "form.pdf: checkbox widget /AS must be 'Yes', got '${cbAs?.name}'" }
        check(cbStates.containsKey(cbAs)) { "form.pdf: checkbox /AS must name an existing appearance" }

        // OW-22: stateful radio — per-kid /AP (Off + own export value), /V == "blue",
        // kid 0 /AS == Off, kid 1 /AS == blue, active state resolves to a real appearance.
        val rd = radio[0]
        val rd0States = normalAppearanceStates(rd.widgets[0], "radio kid 0 ('red')")
        val rd1States = normalAppearanceStates(rd.widgets[1], "radio kid 1 ('blue')")
        check(rd0States.keys.map { it.name }.containsAll(listOf("Off", "red"))) {
            "form.pdf: radio kid 0 /AP must carry Off + red states"
        }
        check(rd1States.keys.map { it.name }.containsAll(listOf("Off", "blue"))) {
            "form.pdf: radio kid 1 /AP must carry Off + blue states"
        }
        check(rd0States.values.all { it.stream.toByteArray().isNotEmpty() } &&
            rd1States.values.all { it.stream.toByteArray().isNotEmpty() }) {
            "form.pdf: radio appearance streams must be non-empty"
        }
        check(rd.getValue() == "blue") { "form.pdf: radio /V must be 'blue', got '${rd.getValue()}'" }
        check(rd.widgets[0].appearanceState?.name == "Off") { "form.pdf: radio kid 0 /AS must be 'Off'" }
        val rd1As = rd.widgets[1].appearanceState
        check(rd1As?.name == "blue") { "form.pdf: radio kid 1 /AS must be 'blue', got '${rd1As?.name}'" }
        check(rd1States.containsKey(rd1As)) { "form.pdf: radio kid 1 /AS must name an existing appearance" }

        // OW-22 fill round-trip (set -> persist -> read back -> visual state):
        // uncheck the checkbox and select "red" on a reloaded copy, save, reload and
        // verify /V, /AS and that /AS still names an existing appearance stream.
        val rtDir = Files.createTempDirectory("t0a-form-roundtrip").toFile()
        try {
            val saved = File(rtDir, "form-roundtrip.pdf")
            Loader.loadPDF(file).use { edit ->
                val af = edit.documentCatalog.acroForm!!
                af.fields.filterIsInstance<PDCheckBox>()[0].unCheck()
                af.fields.filterIsInstance<PDRadioButton>()[0].setValue("red")
                edit.save(saved)
            }
            Loader.loadPDF(saved).use { re ->
                val af = re.documentCatalog.acroForm!!
                val cb2 = af.fields.filterIsInstance<PDCheckBox>()[0]
                val rd2 = af.fields.filterIsInstance<PDRadioButton>()[0]
                check(cb2.getValue() == "Off") { "round-trip: checkbox /V must be 'Off', got '${cb2.getValue()}'" }
                val cb2As = cb2.widgets[0].appearanceState
                check(cb2As?.name == "Off") { "round-trip: checkbox /AS must be 'Off', got '${cb2As?.name}'" }
                check(normalAppearanceStates(cb2.widgets[0], "checkbox").containsKey(cb2As)) {
                    "round-trip: checkbox /AS must name an existing appearance"
                }
                check(rd2.getValue() == "red") { "round-trip: radio /V must be 'red', got '${rd2.getValue()}'" }
                check(rd2.widgets[0].appearanceState?.name == "red") { "round-trip: radio kid 0 /AS must be 'red'" }
                check(rd2.widgets[1].appearanceState?.name == "Off") { "round-trip: radio kid 1 /AS must be 'Off'" }
                check(normalAppearanceStates(rd2.widgets[0], "radio kid 0").containsKey(rd2.widgets[0].appearanceState)) {
                    "round-trip: radio /AS must name an existing appearance"
                }
            }
        } finally {
            rtDir.deleteRecursively()
        }
    }
}

/** OW-22: a widget's normal-appearance state map (state name -> appearance stream). */
private fun normalAppearanceStates(widget: PDAnnotationWidget, who: String): Map<COSName, PDAppearanceStream> {
    val normal = widget.appearance?.normalAppearance
    check(normal != null && normal.isSubDictionary) { "form.pdf: widget $who has no /AP normal appearance dictionary" }
    return normal.subDictionary
}

private fun checkCurvedText(file: File) {
    Loader.loadPDF(file).use { doc ->
        for (page in doc.pages) {
            val contents = page.cosObject.getDictionaryObject(COSName.CONTENTS)
            check(contents is COSStream) { "curved-text.pdf: expected a single content stream" }
            val stream = contents as COSStream
            // OW-24: the witness must be compression-independent. PDFBox's writer
            // Flate-compresses streams by default (the committed stream carries
            // /Filter /FlateDecode), so createInputStream() — which decodes any
            // /Filter — is the right way to inspect the operators. Additionally,
            // forbid /Font resources outright, which is compression-proof.
            val ops = stream.createInputStream().readBytes().decodeToString()
            for (op in listOf("Tf", "Tj", "TJ", "TL", "Tz", "Tm")) {
                check(!ops.contains(op)) { "curved-text.pdf content stream contains font operator '$op'" }
            }
            val fonts = page.resources?.fontNames
            check(fonts == null || fonts.none()) {
                "curved-text.pdf: page must declare no /Font resources"
            }
        }
    }
}

private fun checkFontDeclared(file: File) {
    Loader.loadPDF(file).use { doc ->
        val field = doc.documentCatalog.acroForm.fields.filterIsInstance<PDVariableText>()[0]
        val da = field.defaultAppearance
        check(da != null && da.contains("16")) { "font-declared.pdf: field DA must declare 16 pt, got '$da'" }
    }
}

private fun checkFontUndeclared(file: File) {
    Loader.loadPDF(file).use { doc ->
        val fields = doc.documentCatalog.acroForm.fields
        check(fields.size == 1) { "font-undeclared.pdf must contain exactly one field" }
        val da = fields[0].cosObject.getItem(COSName.DA)
        check(da == null) { "font-undeclared.pdf: field must not declare a /DA, got '$da'" }
        val extracted = PDFTextStripper().getText(doc)
        check(extracted.contains("11 pt")) { "font-undeclared.pdf missing surrounding 11 pt text runs" }
    }
}

fun main(args: Array<String>) {
    val outDir = File(args.getOrNull(0) ?: "out")
    generateAll(outDir)

    if ("--no-verify" in args) {
        println("generated (unverified) into ${outDir.absolutePath}")
        return
    }

    // Determinism witness: regenerate into a temp dir and compare hashes.
    val tmpDir = Files.createTempDirectory("t0a-determinism").toFile()
    try {
        generateAll(tmpDir)
        for (name in listOf("multipage.pdf", "form.pdf", "font-declared.pdf", "font-undeclared.pdf", "curved-text.pdf")) {
            val a = sha256(File(outDir, name))
            val b = sha256(File(tmpDir, name))
            check(a == b) { "NOT DETERMINISTIC: $name differs between runs ($a vs $b)" }
        }
    } finally {
        tmpDir.deleteRecursively()
    }

    // Structural self-checks on the committed-quality output.
    checkMultipage(File(outDir, "multipage.pdf"))
    checkForm(File(outDir, "form.pdf"))
    checkFontDeclared(File(outDir, "font-declared.pdf"))
    checkFontUndeclared(File(outDir, "font-undeclared.pdf"))
    checkCurvedText(File(outDir, "curved-text.pdf"))

    // sha256sum-compatible list (GNU format: "<hash>  <filename>")
    val names = listOf("multipage.pdf", "form.pdf", "font-declared.pdf", "font-undeclared.pdf", "curved-text.pdf")
    val hashes = names.associateWith { sha256(File(outDir, it)) }
    val lines = names.joinToString("") { name -> "${hashes[name]}  $name\n" }
    File(outDir, "sha256sum").writeText(lines)

    // OW-27: persist this invocation's hashes to the cross-JVM hash log.
    appendHashLog(names, hashes)

    println("T0a fixtures generated (deterministic, verified twice):")
    print(lines)
    println("OK: 5 PDFs + sha256sum written to ${outDir.absolutePath}")
}

/**
 * OW-27: appends one row per JVM invocation to the cross-JVM hash log so the
 * byte-identity claim is evidenced on disk, not only in stdout. Every row holds the
 * full SHA-256 of all five fixtures; rows produced by the same generator revision
 * must agree. Default path `../reports/T0a_hash_log.md` assumes CWD = fixtures/.
 */
private fun appendHashLog(names: List<String>, hashes: Map<String, String>) {
    val logFile = File("../reports/T0a_hash_log.md")
    logFile.parentFile?.mkdirs()
    val stamp = Instant.now().toString()
    val jvm = "${System.getProperty("java.vm.name")} ${System.getProperty("java.version")}"
    val pid = ProcessHandle.current().pid()
    val header = """
        # T0a fixture hash log (OW-27) — cross-JVM invocation evidence

        One row per independent JVM invocation of `GenerateFixtures`. All rows produced by
        the same generator revision must carry identical hashes (byte-deterministic output;
        see also `fixtures/out/sha256sum`).

        | run (UTC) | pid | JVM | multipage.pdf | form.pdf | font-declared.pdf | font-undeclared.pdf | curved-text.pdf |
        |---|---|---|---|---|---|---|---|
    """.trimIndent()
    val row = "| $stamp | $pid | $jvm | " + names.joinToString(" | ") { hashes[it]!! } + " |"
    if (logFile.exists()) logFile.appendText(row + "\n") else logFile.writeText(header + "\n" + row + "\n")
    println("hash log: appended pid $pid row to ${logFile.absolutePath}")
}
