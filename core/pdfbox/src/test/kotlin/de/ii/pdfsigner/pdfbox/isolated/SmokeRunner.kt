package de.ii.pdfsigner.pdfbox.isolated

import de.ii.pdfsigner.core.Uri
import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.apache.pdfbox.pdmodel.font.PDType0Font
import org.apache.pdfbox.pdmodel.interactive.form.PDCheckBox
import org.apache.pdfbox.pdmodel.interactive.form.PDTextField
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * T2 evidence runner — executed by [de.ii.pdfsigner.pdfbox.NoAwtSmokeTest] inside a
 * URLClassLoader where `java.awt`/`javax.imageio` classes are unreachable, simulating the
 * one hard API difference between desktop JVM and Android/ART (Android ships no `java.awt`).
 *
 * **Evidence outcome (PDFBox 3.0.8, pinned 2026-11-29):** the run does NOT complete. It
 * dies with `NoClassDefFoundError: java/awt/Point` from `PDDocument.<clinit>` (bytecode
 * offset 41, `new java/awt/Point`) — an OS X JDK-8 workaround whose catch table covers
 * only `IOException` and `UnsatisfiedLinkError`, so the `NoClassDefFoundError`/`LinkageError`
 * Android throws escapes the static initializer. Plain PDFBox 3.0.8 therefore cannot even
 * load a PDF on Android; see reports/T2.md (engine evidence) and the orchestrator consult.
 *
 * If the engine is later patched or swapped such that this path becomes AWT-free, this
 * runner completes and NoAwtSmokeTest re-flips from "pins the blocker" to "proves the path".
 *
 * Self-contained on purpose: no JUnit/kotlin-test (which the isolated loader does not
 * carry); plain `check()` and a summary String result.
 */
object SmokeRunner {

    /**
     * Runs the engine smoke path without AWT. Returns `OK <summary>` on success (engine
     * patched/ported); throws `NoClassDefFoundError: java/awt/Point` from
     * `PDDocument.<clinit>` on plain PDFBox 3.0.8 — which is itself the recorded evidence.
     */
    @JvmStatic
    fun run(): String {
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
        Loader.loadPDF(filled).use { reloaded ->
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
            Loader.loadPDF(out).use { reloaded ->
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
