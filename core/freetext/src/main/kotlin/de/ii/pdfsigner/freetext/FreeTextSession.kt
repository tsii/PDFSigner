package de.ii.pdfsigner.freetext

import de.ii.pdfsigner.core.DocState
import de.ii.pdfsigner.core.FreeTextItem
import de.ii.pdfsigner.core.PdfPoint

/**
 * The minimal editing session over the document's free-text items (duty
 * D-F4-freetext): place, select, edit text, adjust size, move, remove — the engine-backed
 * edit path T13 wires its UI affordances onto (select handles, size controls, drag handle).
 *
 * The session owns the placement list and the selection; all edits go through the
 * [FreeTextEngine] (pure placements in, pure placements out) and the session is the
 * only mutable state holder. It never touches coordinates: positions arrived from
 * the surface's single transform seam.
 */
class FreeTextSession(private val engine: FreeTextEngine) {

    private val placements = ArrayList<FreeTextPlacement>()
    private var selectedIndex = -1

    /** All placed items, in placement order (snapshot — never a live view). */
    val all: List<FreeTextPlacement> get() = placements.toList()

    /** The currently selected placement, or `null` when none is selected. */
    val selected: FreeTextPlacement? get() = placements.getOrNull(selectedIndex)

    /** Tap-to-place: adds the item, selects it and returns it (§F4: tap, then type). */
    fun place(page: Int, position: PdfPoint): FreeTextPlacement {
        val placed = engine.place(page, position)
        placements.add(placed)
        selectedIndex = placements.size - 1
        return placed
    }

    /** Selects the item at [index] (the selection the edit affordances act on). */
    fun select(index: Int) {
        require(index in placements.indices) { "no free-text item at index $index" }
        selectedIndex = index
    }

    /** Edits the selected item's text; returns the updated placement. */
    fun editSelectedText(text: String): FreeTextPlacement =
        updateSelected { engine.commitText(it, text) }

    /** Sets an explicit user size on the selected item (override, re-rendered). */
    fun resizeSelected(sizePt: Float): FreeTextPlacement =
        updateSelected { engine.resize(it, sizePt) }

    /** Drops the user override of the selected item (back to the recorded default). */
    fun resetSelectedSize(): FreeTextPlacement =
        updateSelected { engine.resetSize(it) }

    /**
     * Moves the selected item to [newPosition] (the S06 drag affordance's engine
     * call): position only — no re-resolution, the placement-time default evidence
     * and the user override ride along unchanged (see [FreeTextEngine.move]).
     */
    fun moveSelected(newPosition: PdfPoint): FreeTextPlacement =
        updateSelected { engine.move(it, newPosition) }

    /** Removes the selected item (the edit path's delete affordance). */
    fun removeSelected() {
        require(selectedIndex in placements.indices) { "no free-text item selected" }
        placements.removeAt(selectedIndex)
        selectedIndex = -1
    }

    /**
     * The contract view of the session: the items exactly as they go into
     * [DocState.freeTexts] (T11 persists that state; T9 consumes it for export).
     */
    fun contractItems(): List<FreeTextItem> = placements.map { it.item }

    /** Applies [edit] to the selected placement and stores the result back. */
    private fun updateSelected(edit: (FreeTextPlacement) -> FreeTextPlacement): FreeTextPlacement {
        val index = selectedIndex
        require(index in placements.indices) { "no free-text item selected" }
        val updated = edit(placements[index])
        placements[index] = updated
        return updated
    }

    companion object {
        /** Session constructor convenience: wraps [defaults] in the [FreeTextEngine]. */
        fun withDefaults(defaults: FreeTextDefaults): FreeTextSession =
            FreeTextSession(FreeTextEngine(defaults))
    }
}
