package de.ii.pdfsigner.ui.document.freetext

import android.graphics.RectF
import android.view.MotionEvent
import de.ii.pdfsigner.ui.document.surface.PageHit
import de.ii.pdfsigner.ui.document.surface.SurfaceTransform

/**
 * The S06 "drag to move" affordance's gesture glue (T13-R2, wiring of the FTMOVE seam
 * — reports/FTMOVE.md §7 is BINDING): converts raw [MotionEvent]s on the selected
 * free-text item's frame into a live screen-space preview and ONE release-time
 * engine move.
 *
 * **The wiring contract (FTMOVE §7):**
 * - The screen → user-space conversion runs through the surface's single transform
 *   ([SurfaceTransform.screenToUser] — OW-9; no second conversion path) EXACTLY
 *   TWICE per drag, never per frame: once at the drag START (the grab hit — the
 *   host records the anchor's offset to the grab point) and once at RELEASE (the
 *   release point — the host hands the engine the release hit plus that grab
 *   offset, so the item never jumps relative to the finger). A per-frame
 *   conversion/move was rejected deliberately: the app persists the session on
 *   every committed change, so a move per MOVE event would fire a session write
 *   per frame. The LIVE preview is a pure screen-space frame offset (the S06 frame
 *   overlay renders it) — no conversion, no engine call mid-drag, and
 *   [de.ii.pdfsigner.freetext.FreeTextEngine.place] is NEVER called during a drag
 *   (re-resolving the placement-time default is exactly the wrong behaviour the
 *   seam exists to avoid).
 * - The release hit resolves the page AND the gap: the host receives the full
 *   [PageHit] (intra-page → engine move; cross-page → remove + place, the conscious
 *   re-resolve); a release in an inter-page gap (`screenToUser` → null) does NOTHING
 *   — the item stays where it was.
 * - A DOWN outside the selected item's frame is NOT consumed — the gesture falls
 *   through to the surface's pan/zoom regime (one input regime at a time; this
 *   router is mounted only in FreeText mode).
 * - A DOWN-UP without movement on the frame is a tap, not a drag: no engine call.
 */
class FreeTextDragInput(
    private val transform: SurfaceTransform,
    private val frameRect: () -> RectF?,
    private val onPreview: (dxPx: Float, dyPx: Float) -> Unit,
    private val onDragStart: (grabHit: PageHit) -> Unit,
    private val onRelease: (releaseHit: PageHit) -> Unit,
    private val onDragEnd: () -> Unit,
) {

    private var dragging = false
    private var activePointerId = -1
    private var downX = 0f
    private var downY = 0f
    private var moved = false

    /** Feed one touch event; true when the drag gesture consumed it. */
    fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val rect = frameRect() ?: return false
                val x = event.x
                val y = event.y
                if (x < rect.left || x > rect.right || y < rect.top || y > rect.bottom) {
                    return false // not on the item — the pan/zoom regime keeps the gesture
                }
                // The drag START conversion (once per drag): resolves the grab hit. A
                // grab in a gap (frame slop poking past a page edge) is not a drag.
                val grabHit = transform.screenToUser(x, y) ?: return false
                dragging = true
                moved = false
                activePointerId = event.getPointerId(0)
                downX = x
                downY = y
                onDragStart(grabHit)
                onPreview(0f, 0f)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!dragging) return false
                val (x, y) = trackedPosition(event)
                val dx = x - downX
                val dy = y - downY
                if (dx != 0f || dy != 0f) moved = true
                onPreview(dx, dy)
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (!dragging) return false
                val (x, y) = trackedPosition(event)
                dragging = false
                activePointerId = -1
                onDragEnd()
                if (!moved) return true // a tap on the frame — nothing happens
                // THE release conversion of the drag (FTMOVE §7): once, at release,
                // through the single transform — it resolves the page and rejects gaps.
                val releaseHit = transform.screenToUser(x, y) ?: return true // gap: no move
                onRelease(releaseHit)
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                if (!dragging) return false
                dragging = false
                activePointerId = -1
                onDragEnd()
                return true
            }
            else -> return false
        }
    }

    /** Position of the tracked pointer (raw event position if it already lifted). */
    private fun trackedPosition(event: MotionEvent): Pair<Float, Float> {
        val index = event.findPointerIndex(activePointerId)
        if (index < 0) return Pair(event.x, event.y)
        return Pair(event.getX(index), event.getY(index))
    }
}
