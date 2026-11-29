package de.ii.pdfsigner.pdfbox.isolated

import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDCheckBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import de.ii.pdfsigner.core.Uri
import de.ii.pdfsigner.pdfboxshims.PortShims
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * T2R evidence runner — executed by [de.ii.pdfsigner.pdfbox.NoAwtSmokeTest] inside a
 * URLClassLoader where `java.awt`/`javax.imageio`/`javax.swing` classes are unreachable,
 * simulating the one hard API difference between desktop JVM and Android/ART (Android
 * ships no `java.awt`).
 *
 * **Flipped by T2R (OW-12, RV-C on T2):** with the adopted pdfbox-android port this run
 * now COMPLETES the full engine path — load → AcroForm read/fill (appearance generation
 * via standard-14 fonts) → export round-trip → Type0 subsetting — proving the entire
 * path is java.awt-free. The port replaces AWT internally with its own shims (bytecode:
 * 0 java.awt references across all 902 classes). Plain PDFBox 3.0.8 died here at
 * `PDDocument.<clinit>` with `NoClassDefFoundError: java/awt/Point` (T2's pinned blocker).
 *
 * Because the port logs via android.util.Log and loads font resources via
 * PDFBoxResourceLoader/AssetManager, this runner bootstraps the test-only android.*
 * shims (:pdfbox-shims, also loaded by the isolated loader) from the
 * `t2r.portAssets` system property (the port's extracted AAR assets).
 *
 * Self-contained on purpose: no JUnit/kotlin-test (which the isolated loader does not
 * carry); plain `check()` and a summary String result.
 */
object SmokeRunner {

    /**
     * Runs the full engine smoke path without AWT. Returns `OK <summary>` on success —
     * the T2R path-proof that the adopted port's engine path never touches java.awt.
     */
    @JvmStatic
    fun run(): String {
        // Bootstrap the android.* shims for the port (Log + AssetManager over the port's
        // own extracted AAR assets), then init the port's resource loader.
        val assetsDir = File(System.getProperty("t2r.portAssets") ?: error("t2r.portAssets not set"))
        check(assetsDir.isDirectory) { "no port assets at $assetsDir — run tools/pdfbox_port_assets.sh" }
        PDFBoxResourceLoader.init(PortShims.context(assetsDir))

        val uri = Uri("content://isolated/form.pdf")
        val fixture = de.ii.pdfsigner.pdfbox.TestPdfs.acroForm()
        val source = de.ii.pdfsigner.pdfbox.PdfBoxDocumentSource { u ->
            check(u == uri) { "unexpected uri ${u.value}" }
            ByteArrayInputStream(fixture)
        }

        val document = source.openDocument(uri)
        check(document.pageCount == 1) { "pageCount ${document.pageCount}" }

        val acroForm = document.pdf.documentCatalog.acroForm
        check(acroForm.fields.size == 2) { "fields ${acroForm.fields.size}" }
        val nameField = acroForm.getField("FullName") as PDTextField
        val agreedField = acroForm.getField("Agreed") as PDCheckBox
        nameField.setValue("Ada Lovelace")
        agreedField.check()
        val onValue = agreedField.onValue
        check(agreedField.isChecked) { "checkbox not on" }

        val filled = ByteArrayOutputStream().also { document.pdf.save(it) }.toByteArray()
        source.close()

        var fields = 0
        var nameOk = false
        var checkOk = false
        PDDocument.load(filled).use { reloaded ->
            fields = reloaded.documentCatalog.acroForm.fields.size
            nameOk = reloaded.documentCatalog.acroForm.getField("FullName").valueAsString == "Ada Lovelace"
            checkOk = reloaded.documentCatalog.acroForm.getField("Agreed").valueAsString == onValue
        }
        check(fields == 2 && nameOk && checkOk) { "round-trip failed: fields=$fields name=$nameOk check=$checkOk" }

        // Type0 subset embedding — also part of the evidenced path.
        val ttf = File("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf")
        check(ttf.exists()) { "no system TTF for subsetting evidence" }
        var subsetBytes = -1
        PDDocument().use { doc ->
            doc.addPage(PDPage(PDRectangle(612f, 792f)))
            val font = PDType0Font.load(doc, ttf.inputStream(), true)
            PDPageContentStream(doc, doc.getPage(0)).use { cs ->
                cs.beginText(); cs.setFont(font, 12f); cs.newLineAtOffset(72f, 700f)
                cs.showText("Subset without AWT"); cs.endText()
            }
            val out = ByteArrayOutputStream().also { doc.save(it) }.toByteArray()
            PDDocument.load(out).use { reloaded ->
                val page = reloaded.getPage(0)
                val fontName = page.resources.fontNames.first()
                val rereadFont = page.resources.getFont(fontName) as PDType0Font
                subsetBytes = rereadFont.fontDescriptor.fontFile2.toByteArray().size
            }
        }
        check(subsetBytes in 1 until ttf.length().toInt()) { "subset not smaller: $subsetBytes" }

        return "OK pages=1 fields=$fields name=$nameOk checkbox=$checkOk subsetBytes=$subsetBytes ttfBytes=${ttf.length()}"
    }
}
