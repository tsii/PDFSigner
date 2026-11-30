package de.ii.pdfsigner.forms

import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSStream
import com.tom_roush.pdfbox.cos.COSString
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDAcroForm
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import de.ii.pdfsigner.core.FieldValue
import de.ii.pdfsigner.core.ResolutionStage
import de.ii.pdfsigner.core.Uri
import de.ii.pdfsigner.font.DeclaredFontUnresolvedReason
import de.ii.pdfsigner.pdfbox.PdfBoxDocumentSource
import de.ii.pdfsigner.pdfbox.PortForms
import de.ii.pdfsigner.pdfbox.TestPdfs
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * T5 — AcroForm field engine witness battery (duties D-F2-fields + D-F2-sigfield).
 *
 * Fixture attribution (T0a-fix landed, reports/T0a-fix.md: form.pdf is the STATEFUL
 * project fixture now, sha256 64b1b1c2… — checkbox `subscribe` checked by default
 * (/V /Yes, real /AP states Off/Yes), radio `colour` /V /blue; OW-22 closed). All
 * expectations below are aligned to that fixture's actual state (OW-36 re-anchor):
 *
 * | Witness | Fixture | Why |
 * |---|---|---|
 * | all-types enumeration; text/dropdown read-fill-read-back; sig detection + tap hook; write-back; pre-existing-/AP checkbox fill (OW-36 witness) | `fixtures/out/form.pdf` (T0a-fix, sha256 64b1b1c2…) | the real project fixture; its text/dropdown/signature fields are state-ful and, since T0a-fix, its checkbox `subscribe` ships a real /AP — the only committed fixture that does |
 * | checkbox fill+clear; radio select on /D-state dict | `TestPdfs.acroFormAllTypes` (T2R, cross-author hand-written) | cross-author evidence: /V /Off + /MK CA (checkbox) and full /AP on/off states under /D (radio) |
 * | radio 3-kid per-option select | `PortForms.newAllTypesDoc` (T2R, port-authored in-test) | only fixture with a multi-kid radio group (Red/Green/Blue) |
 * | checkbox /AP synthesis (T9R trap 2) | `PortForms.newAllTypesDoc` checkbox `Agreed` (port-authored, /AP-less) | form.pdf's `subscribe` grew a real /AP with T0a-fix, so the synthesis branch needs the /AP-less port-authored checkbox; proves the engine repairs the state-less defect at fill time |
 * | stage-1-unresolved text deferral | port-authored in-test doc, no /DA | no committed AcroForm fixture declares a stage-1-unresolvable font (T6's font fixtures are not form fixtures) |
 *
 * Emulator tap tests (tap → fill per type, tap sig → pen on the real surface) land with
 * the T13 surface wiring, as briefed.
 */
class PdfBoxFormEngineTest {

    private val engine = PdfBoxFormEngine()

    @BeforeTest
    fun initPort() = FormsTestInit.init()

    // ------------------------------------------------------------------ helpers

    /** Opens raw bytes through the production source seam (the public way to a document). */
    private fun open(bytes: ByteArray) =
        PdfBoxDocumentSource { _ -> ByteArrayInputStream(bytes) }
            .openDocument(Uri("fixture://in-memory"))

    /**
     * Runs [block] on the opened document and releases the underlying PDDocument after
     * (PdfBoxDocument itself is not Closeable — ownership sits with the source, the
     * engine handle only hands out the PDDocument).
     */
    private fun <R> withForm(bytes: ByteArray, block: (de.ii.pdfsigner.pdfbox.PdfBoxDocument) -> R): R {
        val doc = open(bytes)
        try {
            return block(doc)
        } finally {
            doc.pdf.close()
        }
    }

    /** Saves + reloads the engine document, returning the reloaded PDDocument (caller closes). */
    private fun reload(pdf: PDDocument): PDDocument {
        val saved = ByteArrayOutputStream().also { pdf.save(it) }.toByteArray()
        return PDDocument.load(saved)
    }

    /** The first widget's /AP dictionary of [qualifiedName] in [pdf]. */
    private fun appearanceDict(pdf: PDDocument, qualifiedName: String): COSDictionary? {
        val widget = pdf.documentCatalog.acroForm.getField(qualifiedName).widgets.first()
        return widget.cosObject.getDictionaryObject(COSName.AP) as? COSDictionary
    }

    /** The first widget's current /AS state name ("" when absent). */
    private fun currentState(pdf: PDDocument, qualifiedName: String): String {
        val widget = pdf.documentCatalog.acroForm.getField(qualifiedName).widgets.first()
        return (widget.cosObject.getDictionaryObject(COSName.AS) as? COSName)?.name ?: ""
    }

    /** Decoded bytes of an /AP state's appearance stream in [states] under name [state]. */
    private fun stateStreamBytes(states: COSDictionary, state: String): ByteArray {
        val stream = assertNotNull(
            states.getDictionaryObject(COSName.getPDFName(state)) as? COSStream,
            "state '$state' must name an appearance stream",
        )
        return ByteArrayOutputStream().also { stream.createInputStream().copyTo(it) }.toByteArray()
    }

    /** On-state names in an /AP state dict, looking at /N then /D. */
    private fun onStatesOf(ap: COSDictionary?): List<String> {
        for (key in listOf(COSName.N, COSName.D)) {
            val states = ap?.getDictionaryObject(key) as? COSDictionary ?: continue
            val on = states.keySet().map { it.name }.filter { it != "Off" }
            if (on.isNotEmpty()) return on
        }
        return emptyList()
    }

    // ------------------------------------------------------------------ 1. enumeration

    /**
     * D-F2-fields witness — enumeration on the project fixture `form.pdf` (T0a-fix
     * stateful set, sha256 64b1b1c2…): all five field types read with qualified-name
     * keys, correct types, user-space widget geometry (cross-checked against the
     * fixture's object layout) and options.
     */
    @Test
    fun `enumeration reads all five field types from the project fixture form pdf`() {
        withForm(FormsTestInit.formPdf) { doc ->
            val fields = engine.enumerateFields(doc)

            assertEquals(
                listOf("full_name", "subscribe", "colour", "country", "signature"),
                fields.map { it.qualifiedName },
            )
            assertEquals(
                listOf(
                    FormFieldType.TEXT,
                    FormFieldType.CHECKBOX,
                    FormFieldType.RADIO,
                    FormFieldType.DROPDOWN,
                    FormFieldType.SIGNATURE,
                ),
                fields.map { it.type },
            )

            // Geometry in PDF user space (hit-testing stays the surface's single-transform
            // job — the engine only provides the rects). Cross-checked with the fixture
            // bytes: /Rect [200.0 700.0 440.0 722.0] on page 0.
            val fullName = fields.first { it.qualifiedName == "full_name" }
            assertEquals(1, fullName.widgets.size)
            assertEquals(0, fullName.widgets[0].pageIndex)
            assertEquals(200f, fullName.widgets[0].rect.left)
            assertEquals(700f, fullName.widgets[0].rect.bottom)
            assertEquals(722f, fullName.widgets[0].rect.top)
            assertEquals(440f, fullName.widgets[0].rect.right)

            // Options: dropdown /Opt, radio /Opt.
            assertEquals(
                listOf("Germany", "France", "Italy", "Spain"),
                fields.first { it.qualifiedName == "country" }.options,
            )
            assertEquals(
                listOf("red", "blue"),
                fields.first { it.qualifiedName == "colour" }.options,
            )

            // Current values (T0a-fix stateful fixture, sha256 64b1b1c2…): `subscribe`
            // checked by default (/V /Yes), radio `colour` pre-selected /blue (/V /blue);
            // signature never a FieldValue.
            // T0a-fix custody update (b49fab4): the merged stateful form.pdf ships the
            // checkbox PRE-SELECTED (/V /Yes /AS /Yes — "renders checkbox (checked)",
            // reports/T0a-fix.md). The old Checkbox(false) expectation described the
            // superseded OW-22 state-less fixture; found red by T7's regression battery.
            assertEquals(FieldValue.Checkbox(true), fields.first { it.qualifiedName == "subscribe" }.value)
            // Same custody update: the stateful radio ships PRE-SELECTED blue
            // (fixture bytes: `/V /blue`, blue kid `/AS /blue`).
            assertEquals(FieldValue.Radio("blue"), fields.first { it.qualifiedName == "colour" }.value)
            assertNull(fields.first { it.qualifiedName == "signature" }.value)
        }
    }

    /** Cross-author enumeration witness: the hand-written T2R fixture parses identically. */
    @Test
    fun `enumeration reads the cross author fixture with on-states as radio options`() {
        withForm(TestPdfs.acroFormAllTypes()) { doc ->
            val fields = engine.enumerateFields(doc)
            assertEquals(
                listOf("FullName", "Agreed", "Color", "Salutation", "SigField"),
                fields.map { it.qualifiedName },
            )
            assertEquals(
                listOf("Red"), fields.first { it.qualifiedName == "Color" }.options,
                "radio without /Opt exposes the kid's /AP on-states as options",
            )
            assertEquals(FieldValue.Radio("Red"), fields.first { it.qualifiedName == "Color" }.value)
            assertEquals(FieldValue.Dropdown("Mrs"), fields.first { it.qualifiedName == "Salutation" }.value)
        }
    }

    // ------------------------------------------------------------------ 2. text

    /**
     * D-F2-fields text witness (fixture `form.pdf`): read → fill → read-back with
     * stage-1 font resolution evidence (DECLARED, /Helv 12 Tf), and an export-ready
     * value (save + reload round-trip — the shape T9's exporter consumes).
     */
    @Test
    fun `text field reads fills and reads back with declared font evidence`() {
        withForm(FormsTestInit.formPdf) { doc ->
            // Read: the fixture's prefilled value.
            assertEquals(FieldValue.Text("Jane Doe"), engine.readFieldValues(doc)["full_name"])

            val receipt = engine.fill(doc, "full_name", FieldValue.Text("Ada Lovelace"))

            assertEquals("full_name", receipt.qualifiedName)
            val evidence = assertIs<FontResolutionEvidence.Resolved>(receipt.fontResolution)
            assertEquals(ResolutionStage.DECLARED, evidence.font.stage)
            assertEquals(12f, evidence.font.sizePt)
            assertEquals("Helv", evidence.font.family)
            assertContains(evidence.evidence, "Tf")

            // Read-back through the engine seam.
            assertEquals(FieldValue.Text("Ada Lovelace"), engine.readFieldValues(doc)["full_name"])

            // Export-ready (T9R feed-forward): value + generated appearance survive save+reload.
            reload(doc.pdf).use { reloaded ->
                val field = reloaded.documentCatalog.acroForm.getField("full_name") as PDTextField
                assertEquals("Ada Lovelace", field.valueAsString)
                assertNotNull(field.widgets.first().normalAppearanceStream)
            }
        }
    }

    /**
     * D-F2-font stage-1 hand-off witness: a text field whose declaration does not
     * resolve (port-authored in-test docs: colour-only /DA, and the port's
     * synthesized "/Helv 0 Tf" default when no DA is set) records the
     * DeferredToStages23 evidence with the stage-1 reason; the fill still applies —
     * the engine never blocks on the T6 stubs and never invents a font.
     */
    @Test
    fun `text fill with unresolved stage one records deferral evidence and still fills`() {
        // Case 1: colour-only DA ("0 g"), no font declaration at all.
        withForm(noDeclarationTextPdf(fieldDa = "0 g")) { doc ->
            val receipt = engine.fill(doc, "Bare", FieldValue.Text("Plain"))

            val evidence = assertIs<FontResolutionEvidence.DeferredToStages23>(receipt.fontResolution)
            assertEquals(DeclaredFontUnresolvedReason.NO_DECLARATION, evidence.stage1Reason)
            assertNull(evidence.partialFamily)
            assertContains(evidence.evidence, "stub")

            assertEquals(FieldValue.Text("Plain"), engine.readFieldValues(doc)["Bare"])
        }

        // Case 2: no DA anywhere — the port synthesizes its "/Helv 0 Tf 0 g" default
        // (auto-size marker, proven by this very test); stage 1 flags the size and
        // preserves the declared family for the stage-2 hand-off.
        withForm(noDeclarationTextPdf(fieldDa = null)) { doc ->
            val receipt = engine.fill(doc, "Bare", FieldValue.Text("Plain"))

            val evidence = assertIs<FontResolutionEvidence.DeferredToStages23>(receipt.fontResolution)
            assertEquals(DeclaredFontUnresolvedReason.NON_POSITIVE_SIZE, evidence.stage1Reason)
            assertEquals("Helv", evidence.partialFamily)

            assertEquals(FieldValue.Text("Plain"), engine.readFieldValues(doc)["Bare"])
        }
    }

    /**
     * OW-38: the receipt's `rawValueFallback` flag marks exactly the Tf-less-DA
     * raw-/V fallback (T9 info gap, REVIEW_T5_forms finding 3) — true when the
     * port's appearance generator rejects the /DA and the engine records /V raw,
     * false for normal fills, including normal font-resolution deferrals
     * (case 2's synthesized "/Helv 0 Tf" default still generates an appearance).
     */
    @Test
    fun `fill receipt flags exactly the Tf-less-DA raw value fallback`() {
        // Fallback case: colour-only /DA ("0 g", no Tf) → setValue throws → raw /V.
        withForm(noDeclarationTextPdf(fieldDa = "0 g")) { doc ->
            val receipt = engine.fill(doc, "Bare", FieldValue.Text("Plain"))
            assertTrue(receipt.rawValueFallback)
            assertEquals(FieldValue.Text("Plain"), engine.readFieldValues(doc)["Bare"])
        }

        // Normal deferral, no fallback: no /DA anywhere → the port synthesizes its
        // "/Helv 0 Tf 0 g" default, setValue succeeds — deferral is font-evidence only.
        withForm(noDeclarationTextPdf(fieldDa = null)) { doc ->
            val receipt = engine.fill(doc, "Bare", FieldValue.Text("Plain"))
            assertFalse(receipt.rawValueFallback)
        }

        // Normal fill with declared font evidence on the committed project fixture
        // (form.pdf's /DA "/Helv 12 Tf" resolves at stage 1 — no fallback, no deferral).
        withForm(FormsTestInit.formPdf) { doc ->
            val receipt = engine.fill(doc, "full_name", FieldValue.Text("Grace Hopper"))
            assertFalse(receipt.rawValueFallback)
        }
    }

    // ------------------------------------------------------------------ 3. checkbox

    /**
     * D-F2-fields checkbox witness (cross-author fixture `Agreed`): set and clear with
     * correct /AS handling — the widget's current appearance state names the on (resp.
     * Off) state after every fill (T9R trap: export bakes /AS, not just /V).
     */
    @Test
    fun `checkbox sets clears and names the appearance state on the cross author fixture`() {
        withForm(TestPdfs.acroFormAllTypes()) { doc ->
            engine.fill(doc, "Agreed", FieldValue.Checkbox(true))

            assertEquals(FieldValue.Checkbox(true), engine.readFieldValues(doc)["Agreed"])
            val onName = currentState(doc.pdf, "Agreed")
            assertTrue(onName.isNotEmpty() && onName != "Off",
                "checked fill must set /AS to the on-state, was '$onName'")

            engine.fill(doc, "Agreed", FieldValue.Checkbox(false))

            assertEquals(FieldValue.Checkbox(false), engine.readFieldValues(doc)["Agreed"])
            assertEquals("Off", currentState(doc.pdf, "Agreed"))
        }
    }

    /**
     * T9R trap-2 witness (the /AP-less checkbox `Agreed` of the port-authored
     * `PortForms.newAllTypesDoc` — form.pdf's `subscribe` grew a real /AP with
     * T0a-fix, so the synthesis branch needs an /AP-less fixture; RV-C T5 finding,
     * OW-36): the engine synthesizes the on/off appearance states at fill time —
     * the checked state no longer vanishes in a later flatten.
     */
    @Test
    fun `checkbox fill on an AP-less port fixture synthesizes appearance states`() {
        withForm(PortFormBytes.allTypes()) { doc ->
            // Fixture pre-state: the port-authored checkbox ships without /AP.
            assertNull(appearanceDict(doc.pdf, PortForms.CHECK),
                "the synthesis witness needs an /AP-less checkbox fixture")

            engine.fill(doc, PortForms.CHECK, FieldValue.Checkbox(true))

            assertEquals(FieldValue.Checkbox(true), engine.readFieldValues(doc)[PortForms.CHECK])
            val ap = assertNotNull(appearanceDict(doc.pdf, PortForms.CHECK),
                "state-less checkbox must gain a synthesized /AP")
            val normal = assertNotNull(ap.getDictionaryObject(COSName.N) as? COSDictionary,
                "synthesized /AP /N must exist")
            assertTrue(normal.keySet().any { it.name != "Off" }, "must carry an on-state")
            assertTrue(normal.keySet().any { it.name == "Off" }, "must carry the Off state")
            val asName = currentState(doc.pdf, PortForms.CHECK)
            assertContains(normal.keySet().map { it.name }, asName,
                "/AS must name a synthesized state")

            // Clear also works on the repaired field.
            engine.fill(doc, PortForms.CHECK, FieldValue.Checkbox(false))

            assertEquals(FieldValue.Checkbox(false), engine.readFieldValues(doc)[PortForms.CHECK])
            assertEquals("Off", currentState(doc.pdf, PortForms.CHECK))
        }
    }

    /**
     * OW-36 pre-existing-/AP checkbox witness (RV-C T5 finding: at T5's pin every
     * checkbox fixture was /AP-less, so only the synthesis branch was tested — the
     * no-synthesis fill path had no witness). form.pdf's `subscribe` NOW carries a
     * real /AP (T0a-fix, sha256 64b1b1c2…: /V /Yes checked by default, /N states
     * Off/Yes), so this proves the engine RESPECTS an existing /AP: fills only move
     * /V and /AS — the fixture's own /AP dictionary, state names and appearance
     * stream bytes survive untouched (no synthesis path taken).
     */
    @Test
    fun `checkbox fill on a pre-existing AP keeps the fixture appearance without synthesis`() {
        withForm(FormsTestInit.formPdf) { doc ->
            // Fixture pre-state: checked, with the fixture's own appearance states.
            assertEquals(FieldValue.Checkbox(true), engine.readFieldValues(doc)["subscribe"])
            val apBefore = assertNotNull(appearanceDict(doc.pdf, "subscribe"))
            val normalBefore = assertNotNull(apBefore.getDictionaryObject(COSName.N) as? COSDictionary)
            assertEquals(setOf("Off", "Yes"), normalBefore.keySet().map { it.name }.toSet(),
                "the T0a-fix fixture ships its own Off/Yes states")
            assertEquals("Yes", currentState(doc.pdf, "subscribe"))
            val onStreamBefore = stateStreamBytes(normalBefore, "Yes")

            // Fill both ways — every fill must take the no-synthesis path.
            engine.fill(doc, "subscribe", FieldValue.Checkbox(false))
            assertEquals(FieldValue.Checkbox(false), engine.readFieldValues(doc)["subscribe"])
            assertEquals("Off", currentState(doc.pdf, "subscribe"))

            engine.fill(doc, "subscribe", FieldValue.Checkbox(true))
            assertEquals(FieldValue.Checkbox(true), engine.readFieldValues(doc)["subscribe"])
            assertEquals("Yes", currentState(doc.pdf, "subscribe"))

            // No synthesis: the fixture's /AP is the SAME COS object with the SAME
            // state names and stream bytes — only /V and /AS moved.
            val apAfter = assertNotNull(appearanceDict(doc.pdf, "subscribe"))
            val normalAfter = assertNotNull(apAfter.getDictionaryObject(COSName.N) as? COSDictionary)
            assertTrue(apAfter === apBefore,
                "a pre-existing /AP must be preserved, not replaced by a synthesized one")
            assertTrue(normalAfter === normalBefore,
                "the fixture's /N state dict must be the same COS object after the fill")
            assertEquals(setOf("Off", "Yes"), normalAfter.keySet().map { it.name }.toSet())
            assertTrue(
                onStreamBefore.contentEquals(stateStreamBytes(normalAfter, "Yes")),
                "the fixture's own on-state stream bytes must survive the fills",
            )
        }
    }

    // ------------------------------------------------------------------ 4. radio

    /**
     * D-F2-fields radio witness (port-authored `PortForms` 3-kid group): per-option
     * select — /V persists, the selected kid's /AS names its on-state, the other kids
     * sit on Off (T9R trap 3: flatten bakes the CURRENT appearance state, not /V).
     */
    @Test
    fun `radio selects an option and refreshes every kid appearance state`() {
        withForm(PortFormBytes.allTypes()) { doc ->
            engine.fill(doc, PortForms.RADIO, FieldValue.Radio("Green"))

            assertEquals(FieldValue.Radio("Green"), engine.readFieldValues(doc)[PortForms.RADIO])
            val kids = doc.pdf.documentCatalog.acroForm.getField(PortForms.RADIO).widgets
            assertEquals(3, kids.size)
            for (kid in kids) {
                val ap = kid.cosObject.getDictionaryObject(COSName.AP) as COSDictionary
                val kidOn = onStatesOf(ap).firstOrNull() ?: ""
                val expected = if (kidOn == "Green") "Green" else "Off"
                assertEquals(
                    expected,
                    (kid.cosObject.getDictionaryObject(COSName.AS) as? COSName)?.name,
                    "kid on='$kidOn' must carry /AS '$expected' after the fill",
                )
            }
        }

        // Per-option select: a different option moves the selection.
        withForm(PortFormBytes.allTypes()) { doc ->
            engine.fill(doc, PortForms.RADIO, FieldValue.Radio("Blue"))
            assertEquals(FieldValue.Radio("Blue"), engine.readFieldValues(doc)[PortForms.RADIO])
        }
    }

    /**
     * D-F2-fields radio witness (cross-author `TestPdfs.acroFormAllTypes`, the
     * /D-states radio): selecting on a generator that keeps states under /D works —
     * the engine mirrors /D→/N and refreshes the kid's /AS (T9R trap 3).
     */
    @Test
    fun `radio select on D-only state dict mirrors to N and reads back`() {
        withForm(TestPdfs.acroFormAllTypes()) { doc ->
            assertEquals(FieldValue.Radio("Red"), engine.readFieldValues(doc)["Color"])

            engine.fill(doc, "Color", FieldValue.Radio("Red"))

            assertEquals(FieldValue.Radio("Red"), engine.readFieldValues(doc)["Color"])
            val ap = assertNotNull(appearanceDict(doc.pdf, "Color"))
            val normal = assertNotNull(ap.getDictionaryObject(COSName.N) as? COSDictionary,
                "/D states must be mirrored into /N for the appearance machinery")
            assertTrue(normal.keySet().any { it.name == "Red" })
            assertEquals("Red", currentState(doc.pdf, "Color"))
        }
    }

    // ------------------------------------------------------------------ 5. dropdown

    /**
     * D-F2-fields dropdown witness (fixture `form.pdf`): the read seam is UNBRACKETED
     * (the port's `PDChoice.getValueAsString()` quirk "[Mrs]" never crosses it),
     * option select applies, and the value survives save+reload (export-ready).
     */
    @Test
    fun `dropdown reads unbracketed fills and reads back`() {
        withForm(FormsTestInit.formPdf) { doc ->
            // Read seam: plain option, never "[Germany]" (T2R quirk (a) / T9R trap 4).
            assertEquals(FieldValue.Dropdown("Germany"), engine.readFieldValues(doc)["country"])

            engine.fill(doc, "country", FieldValue.Dropdown("France"))

            assertEquals(FieldValue.Dropdown("France"), engine.readFieldValues(doc)["country"])

            reload(doc.pdf).use { reloaded ->
                val country = reloaded.documentCatalog.acroForm.getField("country")
                assertEquals(listOf("France"), country.let { it as com.tom_roush.pdfbox.pdmodel.interactive.form.PDChoice }.getValue())
            }
        }
    }

    // ------------------------------------------------------------------ 6. signature tap hook

    /**
     * D-F2-sigfield witness (fixture `form.pdf`): tapping the signature field makes
     * exactly one [de.ii.pdfsigner.core.SurfaceLayer.activatePen] contract call
     * (RecordingSurfaceLayer test double — T13 wires the real surface and lands the
     * emulator tap test); tapping a fillable field never activates the pen.
     */
    @Test
    fun `signature field tap calls activatePen once and only for signature fields`() {
        withForm(FormsTestInit.formPdf) { doc ->
            val surface = RecordingSurfaceLayer()

            val outcome = engine.onFieldTapped(doc, "signature", surface)
            assertIs<TapOutcome.PenActivated>(outcome)
            assertEquals(1, surface.activatePenCalls)

            // Non-signature taps route to the fill interaction, never the pen.
            val other = engine.onFieldTapped(doc, "full_name", surface)
            assertIs<TapOutcome.FillInteraction>(other)
            assertEquals(FormFieldType.TEXT, other.field.type)
            assertEquals(1, surface.activatePenCalls)
        }
    }

    // ------------------------------------------------------------------ 7. write-back for export

    /**
     * T9 hand-over witness (fixture `form.pdf`): a filled DocState-shaped FieldValue
     * map re-applies to a freshly loaded document via [PdfBoxFormEngine.applyFieldValues]
     * and every value persists through save+reload — exactly the call the exporter
     * makes for the editable export mode (§F5 mode 2).
     */
    @Test
    fun `applyFieldValues re-applies a filled value map for export`() {
        val values = mapOf(
            "full_name" to FieldValue.Text("Ada Lovelace"),
            "subscribe" to FieldValue.Checkbox(true),
            "country" to FieldValue.Dropdown("France"),
        )
        withForm(FormsTestInit.formPdf) { doc ->
            val receipts = engine.applyFieldValues(doc, values)
            assertEquals(3, receipts.size)
            assertEquals(values.keys, receipts.map { it.qualifiedName }.toSet())

            val saved = ByteArrayOutputStream().also { doc.pdf.save(it) }.toByteArray()
            withForm(saved) { reloaded ->
                val reread = engine.readFieldValues(reloaded)
                assertEquals(FieldValue.Text("Ada Lovelace"), reread["full_name"])
                assertEquals(FieldValue.Checkbox(true), reread["subscribe"])
                assertEquals(FieldValue.Dropdown("France"), reread["country"])
            }
        }
    }

    /** Bad input is rejected loudly (evidence rule: never guess). */
    @Test
    fun `fills with wrong type or unknown option are rejected`() {
        withForm(FormsTestInit.formPdf) { doc ->
            assertFailsWithMessage("no AcroForm field") {
                engine.fill(doc, "missing", FieldValue.Text("x"))
            }
            assertFailsWithMessage("does not match") {
                engine.fill(doc, "full_name", FieldValue.Checkbox(true))
            }
            assertFailsWithMessage("not 'Atlantis'") {
                engine.fill(doc, "country", FieldValue.Dropdown("Atlantis"))
            }
        }
    }

    // ------------------------------------------------------------------ in-test fixtures

    /**
     * Port-authored in-test doc: a text field whose declaration does not resolve.
     * `fieldDa` = a /DA without a `Tf` (colour-only → NO_DECLARATION), or null = no
     * DA anywhere, in which case the port synthesizes its "/Helv 0 Tf 0 g" default
     * (auto-size marker → NON_POSITIVE_SIZE). No committed AcroForm fixture covers
     * these cases (T6's font fixtures are not form fixtures).
     */
    private fun noDeclarationTextPdf(fieldDa: String?): ByteArray {
        val doc = PDDocument()
        return doc.use {
            val page = PDPage(PDRectangle(612f, 792f))
            doc.addPage(page)
            val acroForm = PDAcroForm(doc)
            doc.documentCatalog.acroForm = acroForm
            val text = PDTextField(acroForm).apply { setPartialName("Bare") }
            if (fieldDa != null) {
                text.cosObject.setItem(COSName.DA, COSString(fieldDa))
            }
            text.widgets.first().rectangle = PDRectangle(72f, 700f, 300f, 20f)
            page.annotations.add(text.widgets.first())
            // T2R quirk (c): fields built in 2.x must be registered via setFields.
            acroForm.setFields(listOf(text))
            ByteArrayOutputStream().also { doc.save(it) }.toByteArray()
        }
    }
}

/** Port-authored fixture bytes (kept separate for fixture-attribution clarity). */
private object PortFormBytes {
    fun allTypes(): ByteArray {
        val doc = PortForms.newAllTypesDoc()
        return doc.use { ByteArrayOutputStream().also { doc.save(it) }.toByteArray() }
    }
}

/** Asserts the block throws IllegalArgumentException with [expected] in the message. */
private inline fun assertFailsWithMessage(expected: String, block: () -> Unit) {
    try {
        block()
        throw AssertionError("expected an IllegalArgumentException containing '$expected'")
    } catch (e: IllegalArgumentException) {
        if (expected !in (e.message ?: "")) {
            throw AssertionError("message '${e.message}' does not contain '$expected'", e)
        }
    }
}
