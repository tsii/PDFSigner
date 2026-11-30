package de.ii.pdfsigner.ui.app

import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.TileRequest
import de.ii.pdfsigner.core.TileSource
import de.ii.pdfsigner.forms.PdfBoxFormEngine
import de.ii.pdfsigner.forms.FormFieldType
import de.ii.pdfsigner.pdfbox.PdfBoxDocumentSource
import de.ii.pdfsigner.pdfbox.UriStreamOpener
import de.ii.pdfsigner.saveshare.SaveShareTestSupport
import java.io.ByteArrayInputStream
import java.nio.file.Files
import java.nio.file.Path
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * ACC3-R3 repair witnesses (Robolectric wiring tier) — the delta brief's two code
 * rules against ACC #5's R1′ finding (S02 committed-value box); the visual
 * whole-screen witnesses live in reports/reviews/renders_acc3_r3/ (emulator):
 *
 * - R1′ destructuring: the committed-value box width derives from the WIDGET's
 *   screen X extents (`userToScreen` returns (x, y); the right-edge probe binds the
 *   first component) — never the pre-repair |screenY − screenX| mix that clipped
 *   every value to a prefix. Pinned through the production one source
 *   [committedValueBoxGeometry] on the REAL form.pdf fixture widgets.
 * - Text-fit: the drawn value always fits the box — the size derives from the box
 *   height at the master's ink ratio ([committedValueFontSizeSp]) and a value longer
 *   than the box ellipsizes inside it (source pin; the composable tier has no
 *   Compose test rule — same tier as the accepted X1 manifest witness).
 */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [de.ii.pdfsigner.saveshare.PortAssetsShadow::class])
class Acc3R3WitnessTest {

    private lateinit var graph: AppGraph

    private class NoTiles(override val pageCount: Int) : TileSource {
        override fun requestTile(request: TileRequest, onReady: (de.ii.pdfsigner.core.RenderedTile?) -> Unit) {
            onReady(null)
        }
        override fun cancel(request: TileRequest) {}
    }

    @Before
    fun setUp() {
        SaveShareTestSupport.initPortAssets()
    }

    private fun openFixture(fixture: String) {
        val root = walkToWorktreeRoot()
        val pdf = Path.of(root, "fixtures", "out", fixture)
        assertTrue("fixture missing: $pdf", Files.isRegularFile(pdf))
        val formsEngine = PdfBoxFormEngine()
        val source = PdfBoxDocumentSource(
            UriStreamOpener { uri ->
                ByteArrayInputStream(Files.readAllBytes(Path.of(uri.value.removePrefix("file://"))))
            },
        )
        val document = source.openDocument(de.ii.pdfsigner.core.Uri(pdf.toUri().toString()))
        val mediaBoxes = (0 until document.pageCount).map { document.mediaBox(it) }
        val session = de.ii.pdfsigner.ui.document.real.RealDocumentSession(
            document = document,
            mediaBoxes = mediaBoxes,
            pfd = dummyPfd(),
            tileSourceOverride = NoTiles(document.pageCount),
        )
        val appContext = RuntimeEnvironment.getApplication()
        graph = AppGraph(
            appContext,
            de.ii.pdfsigner.ui.document.DocumentSurface(appContext).also { surface ->
                surface.attach(NoTiles(document.pageCount), mediaBoxes)
                surface.measure(
                    android.view.View.MeasureSpec.makeMeasureSpec(1080, android.view.View.MeasureSpec.EXACTLY),
                    android.view.View.MeasureSpec.makeMeasureSpec(1920, android.view.View.MeasureSpec.EXACTLY),
                )
                surface.layout(0, 0, 1080, 1920)
            },
        )
        graph.injectSessionForTesting(
            session,
            android.net.Uri.parse(pdf.toUri().toString()),
            OpenedDocument(
                fields = formsEngine.enumerateFields(document),
                initialValues = formsEngine.readFieldValues(document),
                freeTextEngine = de.ii.pdfsigner.freetext.FreeTextEngine(
                    de.ii.pdfsigner.pdfbox.freeTextDefaults(document.pdf),
                ),
            ),
        )
        shadowOf(android.os.Looper.getMainLooper()).idle()
    }

    private fun dummyPfd(): android.os.ParcelFileDescriptor =
        android.os.ParcelFileDescriptor::class.java
            .getConstructor(java.io.FileDescriptor::class.java)
            .newInstance(java.io.FileInputStream(java.io.File("/dev/null")).fd)

    private fun walkToWorktreeRoot(): String {
        var dir: java.io.File? = java.io.File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null) {
            if (Path.of(dir.path, "fixtures", "out").toFile().isDirectory) return dir.path
            dir = dir.parentFile
        }
        error("worktree root (fixtures/out) not found")
    }

    private fun density(): Float = RuntimeEnvironment.getApplication().resources.displayMetrics.density

    /** The first on-page widget of the fixture's TEXT field (full_name) / DROPDOWN field (country). */
    private fun widgetOf(type: FormFieldType) =
        graph.fields.first { it.type == type }.widgets.first { it.pageIndex >= 0 }

    // ---------------------------------------------------------------- R1′ destructuring

    @Test
    fun `box width derives from the widget X-extents - never the screen-Y mix (R1)`() {
        openFixture("form.pdf")
        val transform = graph.surface.surfaceTransform!!
        val density = density()
        val scale = transform.scale

        val fullName = widgetOf(FormFieldType.TEXT) // (200, 700, 440, 722) pt → 240 pt wide
        val country = widgetOf(FormFieldType.DROPDOWN) // (200, 540, 360, 562) pt → 160 pt wide

        for (widget in listOf(fullName, country)) {
            val geo = committedValueBoxGeometry(transform, widget, density)
            // The box spans the WIDGET's screen extents at the current fit:
            assertEquals(
                (widget.rect.right - widget.rect.left) * scale / density,
                geo.widthDp,
                0.5f,
            )
            assertEquals(
                (widget.rect.top - widget.rect.bottom) * scale / density,
                geo.heightDp,
                0.5f,
            )
            // The pre-repair expression bound screen Y ("val (_, right)") → width was
            // |screenY(top) − screenX(left)|: a position-dependent value unrelated to
            // the widget (45.7 dp for BOTH fields on the emulator, 34 %/50 % coverage).
            val (leftX, topY) =
                transform.userToScreen(widget.pageIndex, PdfPoint(widget.rect.left, widget.rect.top))
            val buggyWidthDp = abs(topY - leftX) / density
            assertTrue(
                "width must be the X-extents, not the Y-mix (buggy value here: $buggyWidthDp dp)",
                abs(geo.widthDp - buggyWidthDp) > 1f,
            )
        }

        // Position-independence: both fields sit at the same X (200 pt) — under the
        // bug their widths were near-identical regardless of widget width; the fix
        // tracks the widget widths (240 pt : 160 pt = 1.5).
        val fullNameGeo = committedValueBoxGeometry(transform, fullName, density)
        val countryGeo = committedValueBoxGeometry(transform, country, density)
        assertEquals(
            (fullName.rect.right - fullName.rect.left) / (country.rect.right - country.rect.left),
            fullNameGeo.widthDp / countryGeo.widthDp,
            0.02f,
        )

        // Zoom tracking: the box follows the widget through the transform, so a 2×
        // zoom doubles the screen width (the baked-content idiom).
        transform.setScale(scale * 2f)
        val zoomedGeo = committedValueBoxGeometry(transform, fullName, density)
        assertEquals(fullNameGeo.widthDp * 2f, zoomedGeo.widthDp, 1f)
        assertEquals(fullNameGeo.heightDp * 2f, zoomedGeo.heightDp, 1f)
    }

    // ---------------------------------------------------------------- text-fit rule

    @Test
    fun `value font size derives from the box height at the master ink ratio (R1)`() {
        // Master idiom (ACC#5 measurement): 13.0 dp value ink in the 34 dp filled-field
        // box; that ink is the cap extent (≈0.711 em/sp) → size ≈ 0.54 × box height in sp
        // (≈6.7 sp at the 12.5 dp fit — the value sits in the box at the master's
        // proportion, NOT the pre-repair fixed 14 sp that clipped at one zoom).
        assertEquals(12.5f * (13f / 34f) / 0.711f, committedValueFontSizeSp(12.5f), 0.05f)
        // Proportional: it tracks the box (and so the zoom) like the baked content.
        assertEquals(
            committedValueFontSizeSp(12.5f) * 2f,
            committedValueFontSizeSp(25f),
            0.05f,
        )
        // Floor: never an invisible size (the geometry floors the box at 8 dp anyway).
        assertEquals(1f, committedValueFontSizeSp(0.05f), 1e-6f)
    }

    @Test
    fun `the fixture values fit their boxes untruncated at the fit (Jane Appleseed, France)`() {
        openFixture("form.pdf")
        val transform = graph.surface.surfaceTransform!!
        val density = density()
        // (widget type, committed value) — the ACC#5 repro pair.
        val cases = listOf(
            FormFieldType.TEXT to "Jane Appleseed",
            FormFieldType.DROPDOWN to "France",
        )
        for ((type, value) in cases) {
            val geo = committedValueBoxGeometry(transform, widgetOf(type), density)
            val fontSp = committedValueFontSizeSp(geo.heightDp)
            // Conservative worst-advance bound (0.75 em/char for these ASCII
            // values) — the on-device capture measures the real ink (untruncated).
            val worstCaseWidthDp = value.length * 0.75f * fontSp
            // Box interior: minus the two 2 dp strokes and the 4 + 4 dp paddings.
            val interiorDp = geo.widthDp - 2f * 2f - 8f
            assertTrue(
                "$value needs ≤ $worstCaseWidthDp dp (worst case) but the box interior is $interiorDp dp",
                worstCaseWidthDp <= interiorDp,
            )
        }
    }

    @Test
    fun `a value longer than the box ellipsizes inside it - the overflow rule is pinned (R1)`() {
        // Source-level witness (the composable tier has no Compose test rule — same
        // tier as the accepted X1 singleTask manifest witness); the RUNTIME witness is
        // the on-device capture. CommittedValueBox must draw with the box-height size
        // rule and ELLIPSIZE, never the pre-repair fixed 14 sp + Clip.
        val source = java.io.File(
            walkToWorktreeRoot(),
            "app/src/main/java/de/ii/pdfsigner/ui/app/PdfSignerApp.kt",
        ).readText()
        val box = source.substringAfter("private fun BoxScope.CommittedValueBox")
            .substringBefore("\n/**")
        assertTrue("size must derive from the box height", box.contains("fontSize = committedValueFontSizeSp(heightDp).sp"))
        assertTrue("overflow must ellipsize inside the box", box.contains("overflow = TextOverflow.Ellipsis"))
        assertFalse("the pre-repair Clip must be gone", box.contains("TextOverflow.Clip"))
        assertFalse("no fixed 14 sp may remain", box.contains("fontSize = 14.sp"))
    }
}
