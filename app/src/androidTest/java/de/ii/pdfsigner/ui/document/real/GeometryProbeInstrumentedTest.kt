package de.ii.pdfsigner.ui.document.real

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import de.ii.pdfsigner.core.Uri as CoreUri
import de.ii.pdfsigner.pdfbox.PdfBoxDocumentSource
import java.io.File
import java.io.FileInputStream
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * FIRST-EMULATOR-PROBE for the signature-geometry fix (plan §3.4 / review amendment 5).
 *
 * Records the platform `android.graphics.pdf.PdfRenderer` page dimensions against the
 * PDFBox-resolved raw MediaBox / CropBox / Rotate / UserUnit for the fw4 geometry
 * variants. The tile-source dimension guard is written from THIS evidence, not from an
 * assumption about CropBox/UserUnit support.
 *
 * Output: one JSON document on logcat (tag `GEOM_PROBE`) and in the target app's
 * `files/signature_geometry_probe.json` (pulled into reports/signature_geometry_probe.json).
 */
@RunWith(AndroidJUnit4::class)
class GeometryProbeInstrumentedTest {

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun initEngine() {
        PDFBoxResourceLoader.init(context.applicationContext)
    }

    private fun rect(r: com.tom_roush.pdfbox.pdmodel.common.PDRectangle): JSONObject =
        JSONObject()
            .put("left", r.lowerLeftX.toDouble())
            .put("bottom", r.lowerLeftY.toDouble())
            .put("right", r.upperRightX.toDouble())
            .put("top", r.upperRightY.toDouble())
            .put("width", r.width.toDouble())
            .put("height", r.height.toDouble())

    private fun pageInfo(page: PDPage, rendererW: Int, rendererH: Int): JSONObject {
        val media = page.mediaBox
        val crop = page.cropBox
        val rotation = ((page.rotation % 360) + 360) % 360
        val userUnit = page.userUnit
        // The two hypotheses the guard must choose between (raw units, then x UserUnit).
        val rawVisualW = if (rotation == 90 || rotation == 270) media.height else media.width
        val rawVisualH = if (rotation == 90 || rotation == 270) media.width else media.height
        val cropVisualW = if (rotation == 90 || rotation == 270) crop.height else crop.width
        val cropVisualH = if (rotation == 90 || rotation == 270) crop.width else crop.height
        return JSONObject()
            .put("mediaBox", rect(media))
            .put("cropBox", rect(crop))
            .put("rotation", rotation)
            .put("userUnit", userUnit.toDouble())
            .put("rendererWidthPt", rendererW)
            .put("rendererHeightPt", rendererH)
            .put(
                "hypotheses",
                JSONObject()
                    .put("mediaRotatedRaw", JSONObject().put("w", rawVisualW.toDouble()).put("h", rawVisualH.toDouble()))
                    .put("mediaRotatedUserUnit", JSONObject().put("w", (rawVisualW * userUnit).toDouble()).put("h", (rawVisualH * userUnit).toDouble()))
                    .put("cropRotatedRaw", JSONObject().put("w", cropVisualW.toDouble()).put("h", cropVisualH.toDouble()))
                    .put("cropRotatedUserUnit", JSONObject().put("w", (cropVisualW * userUnit).toDouble()).put("h", (cropVisualH * userUnit).toDouble())),
            )
            .put(
                "matches",
                JSONObject()
                    .put("mediaRaw", rendererW == rawVisualW.toInt() && rendererH == rawVisualH.toInt())
                    .put("mediaUserUnit", rendererW == (rawVisualW * userUnit).toInt() && rendererH == (rawVisualH * userUnit).toInt())
                    .put("cropRaw", rendererW == cropVisualW.toInt() && rendererH == cropVisualH.toInt())
                    .put("cropUserUnit", rendererW == (cropVisualW * userUnit).toInt() && rendererH == (cropVisualH * userUnit).toInt()),
            )
    }

    @Test
    fun probeRotatedCroppedUserUnitRendererGeometry() {
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        val fixtures = listOf(
            "fw4.pdf",
            "fw4-r90.pdf",
            "fw4-r180.pdf",
            "fw4-r270.pdf",
            "fw4-crop.pdf",
            "fw4-offset-r180.pdf",
            "fw4-mixed-geometry.pdf",
            "fw4-userunit.pdf",
        )
        val root = JSONObject()
            .put("probe", "signature-geometry-renderer-space")
            .put("device", android.os.Build.MODEL)
            .put("sdk", android.os.Build.VERSION.SDK_INT)
            .put("utc", java.time.Instant.now().toString())
        val files = JSONArray()
        for (name in fixtures) {
            val file = File(context.cacheDir, name)
            assets.open(name).use { input -> file.outputStream().use { input.copyTo(it) } }
            val source = PdfBoxDocumentSource { FileInputStream(file) }
            val document = source.openDocument(CoreUri(Uri.fromFile(file).toString()))
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PlatformRendererDocument(pfd).use { renderer ->
                    val pages = JSONArray()
                    for (i in 0 until document.pageCount) {
                        renderer.openPage(i).use { page ->
                            pages.put(pageInfo(document.pdf.getPage(i), page.widthPt, page.heightPt))
                        }
                    }
                    files.put(
                        JSONObject()
                            .put("asset", name)
                            .put("pageCount", document.pageCount)
                            .put("rendererPageCount", renderer.pageCount)
                            .put("pages", pages),
                    )
                }
            }
            source.close()
        }
        root.put("files", files)
        val json = root.toString(2)
        Log.i("GEOM_PROBE", json)
        val out = File(context.filesDir, "signature_geometry_probe.json")
        out.writeText(json)
        // Also the external files dir (adb pull without run-as on userdebug images).
        runCatching {
            File(context.getExternalFilesDir(null), "signature_geometry_probe.json").writeText(json)
        }
        assertTrue("probe wrote ${out.length()} bytes", out.length() > 0)
    }
}