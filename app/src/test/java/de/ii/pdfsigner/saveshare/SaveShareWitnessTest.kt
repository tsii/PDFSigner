package de.ii.pdfsigner.saveshare

import android.content.Intent
import android.net.Uri
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSStream
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.common.PDStream
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDCheckBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDChoice
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDRadioButton
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import com.tom_roush.pdfbox.text.PDFTextStripper
import de.ii.pdfsigner.core.DocState
import de.ii.pdfsigner.core.ExportMode
import de.ii.pdfsigner.core.FieldValue
import de.ii.pdfsigner.core.FreeTextItem
import de.ii.pdfsigner.core.InkStroke
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.StrokePoint
import de.ii.pdfsigner.core.Uri as CoreUri
import de.ii.pdfsigner.export.PdfBoxExporter
import de.ii.pdfsigner.export.SignatureInkProvider
import de.ii.pdfsigner.pdfbox.PdfBoxDocumentSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * T10 — the **wallclock-gate witnesses** (duty D-F5-share): the full chain
 * export → SAF write → reopen → per-mode render-semantics check, on the REAL
 * framework ContentResolver stack of the Robolectric tier (a registered
 * [TestSafProvider] is the only double — the same registration path Robolectric
 * uses for manifest providers), plus the save/share contracts and the
 * permissions audit.
 *
 * **Gate ruling (docs/WALLCLOCK.md, T10):** export form.pdf filled in BOTH modes →
 * write to a real (Robolectric) ContentResolver destination → REOPEN the saved bytes
 * through the production ingestion path (`PdfBoxDocumentSource` over the
 * ContentResolver-backed [resolverOpener]) →
 *  - **flattened:** NO widgets + values present (baked, extractable);
 *  - **editable:** widgets + /V + /AS + persistent /AP.
 *
 * The visual side-by-side render is the emulator tier (T13/T14) — this tier pins the
 * document semantics the render would show.
 */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [PortAssetsShadow::class])
class SaveShareWitnessTest {

    /** The manifest's provider authority placeholder (\${applicationId} resolved at merge time). */
    private val manifestAuthorityPlaceholder: String =
        "\$" + "{applicationId}"

    @Before
    fun setUp() {
        SaveShareTestSupport.initPortAssets()
        TestSafProvider.reset()
        Robolectric.setupContentProvider(TestSafProvider::class.java, TestSafProvider.AUTHORITY)
    }

    // ------------------------------------------------------------- shared fixtures

    /** Custody: the authoritative T0a form.pdf (stateful OW-22-fixed set, `b49fab4`). */
    private val formPdf: ByteArray by lazy {
        val bytes = SaveShareTestSupport.formPdfBytes()
        assertEquals(SaveShareTestSupport.FORM_SHA256, SaveShareTestSupport.sha256(bytes))
        bytes
    }

    /** The T9-proven filled state over form.pdf (all 4 fillable field types + ink + free text). */
    private fun filledFormState() = DocState(
        pageCount = 1,
        currentPage = 0,
        fieldValues = mapOf(
            "full_name" to FieldValue.Text("Ada Lovelace"),
            "subscribe" to FieldValue.Checkbox(true),
            "colour" to FieldValue.Radio("red"),
            "country" to FieldValue.Dropdown("France"),
        ),
        inkStrokes = listOf(
            InkStroke(
                page = 0,
                points = listOf(
                    StrokePoint(72f, 700f, 2f),
                    StrokePoint(140f, 660f, 2f),
                    StrokePoint(220f, 690f, 2f),
                ),
                colorArgb = 0xFF1B5AC8.toInt(),
                baseWidth = 2f,
            ),
        ),
        freeTexts = listOf(
            FreeTextItem(
                page = 0,
                text = "Saved via SAF",
                fontSizePt = 11f,
                position = PdfPoint(72f, 120f),
                family = "Times-Roman",
            ),
        ),
        signaturePlacements = emptyList(),
    )

    /**
     * The engine under test: the production wiring (exporter reads the source through
     * the ContentResolver, displayName `form.pdf`) with the ONE test double the
     * resources-off Robolectric tier needs (the share-staging content-Uri factory —
     * FileProvider needs the manifest provider entry through PackageManager, which
     * this tier cannot serve; the static path-validity witness below pins the
     * file_paths.xml ↔ staging-dir ↔ authority agreement instead).
     */
    private fun engine(): SaveShareEngine {
        val context = SaveShareTestSupport.appContext()
        val source = TestSafProvider.stageSource("form.pdf", formPdf)
        val exporter = PdfBoxExporter(
            opener = resolverOpener(context),
            signatureInk = SignatureInkProvider { emptyList() },
        )
        val shareSender = ShareSender(context) { staged ->
            Uri.parse("content://${TestSafProvider.AUTHORITY}/shared/${staged.name}")
        }
        return SaveShareEngine(
            context = context,
            exporter = exporter,
            sourceUri = CoreUri(source.toString()),
            displayName = "form.pdf",
            shareSender = shareSender,
        )
    }

    /** The production ingestion path: reopen the SAVED bytes through the real resolver. */
    private fun reopen(saved: Uri): PDDocument =
        PdfBoxDocumentSource(resolverOpener(SaveShareTestSupport.appContext()))
            .openDocument(CoreUri(saved.toString())).pdf

    private fun readBack(uri: Uri): ByteArray =
        SaveShareTestSupport.appContext().contentResolver.openInputStream(uri)!!.use { it.readBytes() }

    // ------------------------------------------------------------- the gate (flattened)

    /**
     * GATE (flattened): export form.pdf filled → save to a real ContentResolver
     * destination → REOPEN via the production ingestion path → NO widgets, NO fields,
     * values present as baked page content; byte-exact sha256 round-trip.
     */
    @Test
    fun `flattened export saved via saf reopens with no widgets and baked values`() {
        val engine = engine()
        val payload = engine.export(filledFormState(), ExportMode.FLATTENED_FINAL)

        assertEquals(4, payload.result.fills.size)
        assertTrue("no OW-38 fallback expected on form.pdf", payload.result.fills.none { it.rawValueFallback })
        assertTrue("no warnings expected (Times-Roman is a known family)", payload.warnings.isEmpty())

        // File-name convention: original + mode suffix (S07 master: contract-signed.pdf).
        assertEquals("form-signed.pdf", payload.suggestedFileName)

        // The SAF picker intent carries the suggested name (T13 launches it).
        val createIntent = engine.createDocumentIntent(payload)
        assertEquals(Intent.ACTION_CREATE_DOCUMENT, createIntent.action)
        assertEquals(ExportNaming.PDF_MIME, createIntent.type)
        assertEquals("form-signed.pdf", createIntent.getStringExtra(Intent.EXTRA_TITLE))

        // SAVE through the real ContentResolver stack.
        val target = TestSafProvider.uriFor("export-target")
        assertEquals(target, engine.save(target, payload))
        assertTrue(
            "save must request write+truncate (\"wt\")",
            TestSafProvider.openedModes.contains("/export-target" to "wt"),
        )

        // sha256 write round-trip: the destination holds exactly the exported bytes.
        assertEquals(SaveShareTestSupport.sha256(payload.bytes), SaveShareTestSupport.sha256(readBack(target)))

        // REOPEN the SAVED bytes via the production ingestion path (PdfBoxDocumentSource).
        reopen(target).use { pdf ->
            val form = pdf.documentCatalog.acroForm
            val fields = form?.fields ?: emptyList()
            assertEquals("a final PDF must not keep editable fields", 0, fields.size)

            val page = pdf.getPage(0)
            assertEquals("no widget or other annotation may survive flatten", 0, page.annotations.size)

            // Values present: baked into the page content, extractable.
            val text = PDFTextStripper().getText(pdf)
            assertTrue("text field value must be baked (was: <$text>)", "Ada Lovelace" in text)
            assertTrue("dropdown value must be baked", "France" in text)
            assertTrue("free text must be baked", "Saved via SAF" in text)
        }
    }

    // ------------------------------------------------------------- the gate (editable)

    /**
     * GATE (editable): export form.pdf filled → save to a real ContentResolver
     * destination → REOPEN via the production ingestion path → widgets real, /V set,
     * /AS states present, /AP appearance streams PERSISTED in the saved bytes
     * (OW-54 reopen evidence), ink + free text attached as annotations.
     */
    @Test
    fun `editable export saved via saf reopens with widgets values states and persistent aps`() {
        val engine = engine()
        val payload = engine.export(filledFormState(), ExportMode.PREFILLED_EDITABLE_FORM)
        assertEquals("form-editable.pdf", payload.suggestedFileName)

        val target = TestSafProvider.uriFor("export-target-editable")
        engine.save(target, payload)
        assertEquals(SaveShareTestSupport.sha256(payload.bytes), SaveShareTestSupport.sha256(readBack(target)))

        reopen(target).use { pdf ->
            val form = pdf.documentCatalog.acroForm
            assertTrue("editable export must keep the AcroForm", form != null)
            assertEquals("stale NeedAppearances would render blank on Android viewers", false, form!!.needAppearances)

            // Text: real widget, /V value, /AP appearance persisted.
            val text = form.getField("full_name") as PDTextField
            assertEquals("Ada Lovelace", text.valueAsString)
            assertTrue("text /AP must persist", normalAppearanceLength(text.widgets.first().cosObject) > 0)

            // Checkbox (OW-54): /V + /AS + BOTH /AP states with non-empty streams persisted.
            val checkbox = form.getField("subscribe") as PDCheckBox
            assertTrue("checkbox /V must read back checked", checkbox.isChecked)
            val cbWidget = checkbox.widgets.first().cosObject
            assertEquals("Yes", (cbWidget.getDictionaryObject(COSName.AS) as COSName).name)
            val cbStates = (cbWidget.getDictionaryObject(COSName.AP) as COSDictionary)
                .getDictionaryObject(COSName.N) as COSDictionary
            assertEquals(setOf("Yes", "Off"), cbStates.keySet().map { it.name }.toSet())
            for (stateName in listOf("Yes", "Off")) {
                val stream = cbStates.getDictionaryObject(COSName.getPDFName(stateName)) as COSStream
                assertTrue(
                    "checkbox '$stateName' appearance stream must survive save+reopen",
                    PDStream(stream).toByteArray().isNotEmpty(),
                )
            }

            // Radio: value + per-kid /AS persisted (selected red, other kid Off).
            val radio = form.getField("colour") as PDRadioButton
            assertEquals("red", radio.valueAsString)
            val kidStates = radio.widgets.map { (it.cosObject.getDictionaryObject(COSName.AS) as COSName).name }
            assertEquals(listOf("red", "Off"), kidStates)

            // Dropdown value readable without the bracket quirk.
            val combo = form.getField("country") as PDChoice
            assertEquals(listOf("France"), combo.getValue())

            // Ink + free text attached as page annotations, ink with hand-built /AP.
            val page = pdf.getPage(0)
            val ink = page.annotations.filter {
                (it.cosObject.getDictionaryObject(COSName.SUBTYPE) as? COSName)?.name == "Ink"
            }
            assertEquals(1, ink.size)
            assertTrue("ink annotation needs its hand-built /AP", ink.first().cosObject.getDictionaryObject(COSName.AP) != null)
            val freeText = page.annotations.filter {
                (it.cosObject.getDictionaryObject(COSName.SUBTYPE) as? COSName)?.name == "FreeText"
            }
            assertEquals(1, freeText.size)
            val contents = freeText.first().cosObject.getDictionaryObject(COSName.CONTENTS) as? com.tom_roush.pdfbox.cos.COSString
            assertEquals("Saved via SAF", contents?.string)
            assertTrue("free-text annotation needs its hand-built /AP", freeText.first().cosObject.getDictionaryObject(COSName.AP) != null)
        }
    }

    // ------------------------------------------------------------- re-save + permissions

    /**
     * Re-save overwrite semantics: the SAME Uri is remembered and fully overwritten
     * (`"wt"` truncate requested on every write); the persistable permission is taken
     * on first save (read+write) — the T13 "save again" path needs no new picker grant.
     */
    @Test
    fun `re-save overwrites the same uri and the persistable permission is taken`() {
        val context = SaveShareTestSupport.appContext()
        val engine = engine()
        val flattened = engine.export(filledFormState(), ExportMode.FLATTENED_FINAL)
        val editable = engine.export(filledFormState(), ExportMode.PREFILLED_EDITABLE_FORM)

        val target = TestSafProvider.uriFor("resave-target")
        engine.save(target, flattened)
        engine.reSave(editable)

        // The destination now holds EXACTLY the second payload — truncate semantics,
        // not append/merge.
        val readBack = readBack(target)
        assertEquals(SaveShareTestSupport.sha256(editable.bytes), SaveShareTestSupport.sha256(readBack))
        assertTrue(
            "the re-openable content must NOT be the first payload",
            SaveShareTestSupport.sha256(readBack) != SaveShareTestSupport.sha256(flattened.bytes),
        )

        // Both writes requested write+truncate.
        assertEquals(
            listOf("/resave-target" to "wt", "/resave-target" to "wt"),
            TestSafProvider.openedModes.filter { it.first == "/resave-target" && it.second.startsWith("w") },
        )

        // Persistable permission taken (read + write) on the target — through the real
        // ContentResolver API (the shadow records it).
        val permission = context.contentResolver.persistedUriPermissions.single { it.uri == target }
        assertTrue("read permission must persist", permission.isReadPermission)
        assertTrue("write permission must persist", permission.isWritePermission)
    }

    // ------------------------------------------------------------- share contract

    /**
     * Share-intent contract: ACTION_SEND, `application/pdf`, EXTRA_STREAM content
     * grant, FLAG_GRANT_READ_URI_PERMISSION; bytes staged under the FileProvider
     * cache-path scope (`cacheDir/share/`); staging cleared on housekeeping.
     */
    @Test
    fun `share intent carries stream grant and stages bytes in the fileprovider scope`() {
        val context = SaveShareTestSupport.appContext()
        val engine = engine()
        val payload = engine.export(filledFormState(), ExportMode.FLATTENED_FINAL)

        val intent = engine.shareIntent(payload)
        assertEquals(Intent.ACTION_SEND, intent.action)
        assertEquals("application/pdf", intent.type)
        assertTrue(
            "the share grant flag must be set for the receiving app",
            intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0,
        )
        val stream = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
        assertTrue("EXTRA_STREAM must be a content grant, was $stream", stream?.scheme == "content")

        // Staged exactly inside the FileProvider cache-path scope declared in
        // res/xml/file_paths.xml (name="share", path="share/"), one random child
        // below that root rather than at the legacy flat path.
        val stageRoot = File(context.cacheDir, ShareSender.STAGE_PATH)
        val stagedFiles = stageRoot.walkTopDown().filter { it.isFile }.toList()
        assertEquals("exactly one staged share file", 1, stagedFiles.size)
        val staged = stagedFiles.single()
        assertEquals("form-signed.pdf", staged.name)
        assertEquals(
            "the staged file must be cache/share/<random-child>/<leaf>",
            stageRoot.canonicalFile,
            staged.parentFile!!.parentFile!!.canonicalFile,
        )
        assertFalse(
            "the leaf must not be directly at the old cache/share root",
            staged.parentFile!!.canonicalFile == stageRoot.canonicalFile,
        )
        assertEquals(SaveShareTestSupport.sha256(payload.bytes), SaveShareTestSupport.sha256(staged.readBytes()))

        engine.clearStagedShares()
        assertFalse("housekeeping must clear the staging tree", stageRoot.exists())
    }

    // ------------------------------------------------------------- static wiring audits

    /**
     * Both chooser entry points use StartActivityForResult and invoke the same
     * result-agnostic cleanup callback: chooser completion and cancellation both
     * remove active and stale staging trees.
     */
    @Test
    fun `both share chooser entries clean staging on completion and cancellation`() {
        val source = File(
            SaveShareTestSupport.worktreeRoot,
            "app/src/main/java/de/ii/pdfsigner/ui/app/PdfSignerApp.kt",
        ).readText()
        val compact = source.replace(Regex("\\s+"), " ")
        val callback = "rememberLauncherForActivityResult( " +
            "ActivityResultContracts.StartActivityForResult(), ) { graph.onShareCompleted() }"
        assertEquals(
            "S07 and S02 must each clean on every chooser result",
            2,
            Regex(Regex.escape(callback)).findAll(compact).count(),
        )
    }

    /**
     * FileProvider path validity (static tier witness): `res/xml/file_paths.xml`
     * declares EXACTLY one `<cache-path name="share" path="share/"/>` — the staging
     * scope [ShareSender] writes into. SF-07 random child directories stay beneath
     * this same root, so every nested staged file remains covered without an extra
     * provider scope. (The runtime `FileProvider.getUriForFile` resolution needs the
     * manifest provider entry via PackageManager — emulator tier, T13/T14.)
     */
    @Test
    fun `file_paths xml declares exactly the share staging cache path`() {
        val xml = File(SaveShareTestSupport.worktreeRoot, "app/src/main/res/xml/file_paths.xml")
        assertTrue("file_paths.xml must exist", xml.isFile)
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xml)
        assertEquals("paths", doc.documentElement.tagName)
        val cachePaths = (0 until doc.documentElement.childNodes.length)
            .map { doc.documentElement.childNodes.item(it) }
            .filter { it.nodeName == "cache-path" }
        assertEquals("exactly one cache-path entry — no extra share scopes", 1, cachePaths.size)
        val entry = cachePaths.single()
        assertEquals(ShareSender.STAGE_DIR_NAME, entry.attributes.getNamedItem("name").nodeValue)
        assertEquals(ShareSender.STAGE_PATH, entry.attributes.getNamedItem("path").nodeValue)
    }

    /**
     **Permissions audit (duty D-N7-permissions):** the manifest after T10 declares
     *  - ZERO `<uses-permission>` entries (SAF + share sheet need none — they operate
     *    purely on grants);
     *  - NO network permission anywhere (the INTERNET prohibition is intact);
     *  - exactly the additive FileProvider block: not exported, grantUriPermissions,
     *    `${applicationId}.fileprovider` authority (== [ShareSender.defaultAuthority],
     *    runtime packageName == applicationId), meta-data → `@xml/file_paths`;
     *  - nothing else changed (the additive-only proof is the pinned git diff in
     *    reports/T10.md).
     */
    @Test
    fun `manifest declares no permission keeps internet out and only the additive provider`() {
        val context = SaveShareTestSupport.appContext()
        val manifest = File(SaveShareTestSupport.worktreeRoot, "app/src/main/AndroidManifest.xml")
            .readText()
        // Comments stripped first: the manifest's own permission-policy comment names
        // <uses-permission> while declaring none.
        val declared = Regex("<!--[\\s\\S]*?-->").replace(manifest, "")
        assertEquals(
            "SAF + share sheet operate on grants — no <uses-permission> may be declared",
            0,
            Regex("<uses-permission").findAll(declared).count(),
        )
        assertTrue("the INTERNET prohibition must stay intact (N7)", "INTERNET" !in manifest)

        // The additive FileProvider block — and nothing else changed (the additive-only
        // proof is the pinned git diff in reports/T10.md).
        val provider = Regex("<provider[\\s\\S]*?</provider>", RegexOption.DOT_MATCHES_ALL)
            .find(manifest) ?: error("FileProvider <provider> entry missing")
        val block = provider.value
        assertTrue("provider must be the androidx FileProvider", "androidx.core.content.FileProvider" in block)
        assertTrue("provider must not be exported", "android:exported=\"false\"" in block)
        assertTrue("provider must grant the one-off share permission", "android:grantUriPermissions=\"true\"" in block)
        val authorityInManifest = "android:authorities=\"" +
            manifestAuthorityPlaceholder + ShareSender.AUTHORITY_SUFFIX + "\""
        assertTrue(
            "authority must match ShareSender's runtime default",
            authorityInManifest in block,
        )
        assertEquals(
            ShareSender.defaultAuthority(context),
            context.packageName + ShareSender.AUTHORITY_SUFFIX,
        )
        assertTrue("meta-data must point at the share paths resource", "@xml/file_paths" in manifest)
    }

    // ------------------------------------------------------------- helper

    /** Non-empty byte length of a widget's /AP /N stream (0 = absent), T9 pattern. */
    private fun normalAppearanceLength(widget: COSDictionary): Int {
        val ap = widget.getDictionaryObject(COSName.AP) as? COSDictionary ?: return 0
        val normal = ap.getDictionaryObject(COSName.N) ?: return 0
        return try {
            when (normal) {
                is COSStream -> PDStream(normal).toByteArray().size
                else -> 0
            }
        } catch (e: Exception) {
            0
        }
    }
}
