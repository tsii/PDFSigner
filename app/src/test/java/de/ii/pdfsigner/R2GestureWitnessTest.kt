package de.ii.pdfsigner

import android.content.Context
import android.view.InputDevice
import android.view.MotionEvent
import de.ii.pdfsigner.core.InkStroke
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.StrokePoint
import de.ii.pdfsigner.ui.app.AppGraph
import de.ii.pdfsigner.ui.app.AppGraphHolder
import de.ii.pdfsigner.ui.app.AppMode
import de.ii.pdfsigner.ui.chrome.DocumentTool
import de.ii.pdfsigner.ui.document.DocumentSurface
import de.ii.pdfsigner.ui.document.signature.LoadResult
import de.ii.pdfsigner.ui.document.signature.SavedSignature
import de.ii.pdfsigner.ui.document.signature.SignaturePlacementController
import de.ii.pdfsigner.ui.document.signature.SignaturePlacementInput
import de.ii.pdfsigner.ui.document.surface.PageLayout
import de.ii.pdfsigner.ui.document.surface.PageHit
import de.ii.pdfsigner.ui.document.surface.SurfaceTransform
import ink.InkParameters
import ink.WidthProfile
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * R2-GESTURE witnesses (D-R1, deputy ruling A, orchestrator-implemented):
 *
 *  - DR-3: pinch arbitration — no active placement → the router hands multi-pointer
 *    events to the surface (doc zoom); active placement → the stream is claimed from
 *    the first POINTER_DOWN (surface zoom never starts on it); cancel stays clean.
 *    Probe-pinned (API-37 real detectors): the framework ScaleGestureDetector returns
 *    true for POINTER_DOWN even when onScaleBegin rejects — the old
 *    `scaleConsumed || gestureConsumed` claimed-and-dropped pinches in BOTH states.
 *  - DR-4: the S04c recapture flow — Sign with a stored signature shows the REVIEW
 *    variant; "Capture new" re-enters capture; "Place on page" places the STORED
 *    signature; the store keeps the one-signature invariant (save replaces).
 *  - DR-6: the velocity curve's half-speed is density-normalised into the physical
 *    signing band (the app's surface wiring), so real finger speeds produce a
 *    VISIBLE width spread; the S03 preview's own InkParameters stay at the module
 *    default (wedge unchanged).
 */
@RunWith(RobolectricTestRunner::class)
class R2GestureWitnessTest {

    private val appContext: Context get() = RuntimeEnvironment.getApplication()

    private fun signature(color: Int = 0xFF1D4ED8.toInt()): SavedSignature = SavedSignature.capture(
        listOf(
            InkStroke(
                page = 0,
                points = listOf(StrokePoint(10f, 10f, 3f), StrokePoint(60f, 40f, 3f)),
                colorArgb = color,
                baseWidth = 3.5f,
            ),
        ),
    )

    // ------------------------------------------------------------------ DR-3: pinch arbitration

    private fun twoPointerEvent(action: Int, downTime: Long, t: Long): MotionEvent {
        val props = Array(2) { i ->
            MotionEvent.PointerProperties().apply { id = i + 1; toolType = MotionEvent.TOOL_TYPE_FINGER }
        }
        val coords = Array(2) { i ->
            MotionEvent.PointerCoords().apply { x = 100f + 40f * i; y = 200f + 30f * i; pressure = 1f }
        }
        return MotionEvent.obtain(downTime, t, action, 2, props, coords, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0)
    }

    @Test
    fun `DR-3 arbitration - no placement hands the pinch to the surface, active placement claims it`() {
        val layout = PageLayout(listOf(PdfRect(0f, 0f, 612f, 792f)))
        val transform = SurfaceTransform(layout)
        val controller = SignaturePlacementController()
        val input = SignaturePlacementInput(appContext, transform, controller)

        val pointerDown =
            twoPointerEvent(MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), 0L, 50L)
        val twoPointerMove = twoPointerEvent(MotionEvent.ACTION_MOVE, 0L, 80L)

        // No placement active: the multi-pointer stream is NOT claimed — the surface's
        // own pinch zoom stays the owner (R2 brief: "none → doc zoom").
        assertFalse(
            "no active placement: the router must NOT claim the pinch (surface zooms)",
            input.onTouchEvent(pointerDown),
        )
        assertFalse(
            "no active placement: two-pointer moves are handed to the surface too",
            input.onTouchEvent(twoPointerMove),
        )

        // A placement becomes active: the multi-pointer stream is claimed from the
        // FIRST pointer-down — the surface's own zoom never starts on it (DR-3).
        controller.use(signature())
        controller.insertAt(PageHit(0, PdfPoint(50f, 50f)))
        assertNotNull("placement active", controller.activePlacement)
        assertTrue(
            "DR-3: with an active placement the multi-pointer stream is CLAIMED from the first POINTER_DOWN",
            input.onTouchEvent(pointerDown),
        )
        assertTrue(
            "DR-3: two-pointer moves during an active placement are claimed",
            input.onTouchEvent(twoPointerMove),
        )
        // Cancel stays clean: fed to the detector (scale ends -> endRescale), not claimed.
        val cancel = twoPointerEvent(MotionEvent.ACTION_CANCEL, 0L, 120L)
        assertFalse(
            "DR-3: ACTION_CANCEL is not claimed (clean for both consumers)",
            input.onTouchEvent(cancel),
        )
    }

    // ------------------------------------------------------------------ DR-4: S04c recapture

    @Test
    fun `DR-4 recapture - review variant, capture-new, place-saved, one-signature invariant`() {
        val files = appContext.filesDir
        File(files, "signature.sig").delete()
        File(files, "session.pss").delete()
        val holderField = AppGraphHolder::class.java.getDeclaredField("graph")
        holderField.isAccessible = true
        holderField.set(null, null)
        val graph = AppGraphHolder.get(appContext)

        // First-time path unchanged: no stored signature → Sign enters the CLASSIC
        // capture (not the review variant).
        graph.onToolSelect(DocumentTool.Sign)
        assertEquals(AppMode.SignCapture, graph.mode)
        assertFalse("no stored signature: classic capture (no review variant)", graph.captureRecapturing)
        graph.exitToBrowse()

        // Simulate the stored signature (the review variant keys on it).
        val first = signature()
        graph.signatureStore.save(first)
        graph.setSavedSignatureForTesting(first)

        // DR-4: Sign with a stored signature → the REVIEW variant (not placement!).
        graph.onToolSelect(DocumentTool.Sign)
        assertEquals(AppMode.SignCapture, graph.mode)
        assertFalse(
            "stored signature + no recapture: the REVIEW variant (S04c) shows",
            graph.captureRecapturing,
        )
        assertEquals("the review keeps the saved signature", first, graph.savedSignature)

        // "Capture new": re-enters the classic capture flow.
        graph.startRecapture()
        assertTrue("Capture new sets the recapturing variant", graph.captureRecapturing)
        assertFalse("recapture starts clean (no ink)", graph.captureHasInk)

        // "Place on page" (review variant): places the STORED signature.
        graph.onToolSelect(DocumentTool.Sign) // re-entry resets the flag
        assertFalse(graph.captureRecapturing)
        graph.placeSavedSignature()
        assertEquals(
            "Place on page (S04c) enters placement with the STORED signature",
            AppMode.SignPlace,
            graph.mode,
        )
        graph.exitToBrowse()

        // One-signature invariant: the store holds ONE signature; save replaces.
        val second = signature(0xFF000000.toInt())
        graph.signatureStore.save(second)
        val loaded = graph.signatureStore.load() as LoadResult.Saved
        assertEquals("save replaces: the store holds the SECOND signature", second, loaded.signature)
    }

    // ------------------------------------------------------------------ DR-6: velocity band

    @Test
    fun `DR-6 - the surface's half-speed is density-normalised into the signing band`() {
        val density = appContext.resources.displayMetrics.density
        val surface = DocumentSurface(appContext)
        val paramsMethod = DocumentSurface::class.java.getDeclaredMethod("penInkParameters")
        paramsMethod.isAccessible = true
        val params = paramsMethod.invoke(surface) as InkParameters
        assertEquals(
            "halfWidthSpeed = 630 dp/s x density (physical signing band, DR-6)",
            630f * density,
            params.halfWidthSpeed,
            0.01f,
        )
    }

    @Test
    fun `DR-6 - the physical signing band yields a visible width spread`() {
        // At density 3.0 (the client device class): the width at a slow deliberate
        // stroke (3 cm/s) vs a fast flick (25 cm/s) must differ by >= 1.8x — the
        // velocity semantics the client could not see before the recalibration
        // (the old default 900 px/s = ~4.7 cm/s put ALL real strokes far above it).
        val density = 3.0f
        val profile = WidthProfile(
            InkParameters(baseThickness = 10f, halfWidthSpeed = 630f * density),
        )
        fun cmPerSec(cm: Float) = cm * density * 160f / 2.54f // cm/s -> px/s at density
        val slow = profile.widthAt(cmPerSec(3f))
        val fast = profile.widthAt(cmPerSec(25f))
        assertTrue(
            "slow stroke visibly wider than fast (slow=$slow fast=$fast, ratio=${slow / fast})",
            slow / fast >= 1.8f,
        )
    }

    @Test
    fun `DR-6 fallback - degenerate streams never crash and hold the defined defaults`() {
        // All-duplicate timestamps: the filter holds the previous speed; the profile
        // maps zero/non-finite to the zero-speed width. The defined fallback (T4a's
        // unit battery pins the filter itself; this pins the APP parameter path).
        val density = appContext.resources.displayMetrics.density
        val profile = WidthProfile(
            InkParameters(baseThickness = 10f, halfWidthSpeed = 630f * density),
        )
        val zeroSpeedWidth = profile.widthAt(0f)
        val nanWidth = profile.widthAt(Float.NaN)
        assertEquals("non-finite speed -> zero-speed width (defined fallback)", zeroSpeedWidth, nanWidth, 0.001f)
        assertTrue(zeroSpeedWidth > 0f)
    }
}
