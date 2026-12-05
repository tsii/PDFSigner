package de.ii.pdfsigner.ui.document

import android.content.Context
import android.content.res.Resources
import de.ii.pdfsigner.R

/**
 * C1 OWED-DARK-PAGE: the document surface's theme tokens — ONE table, resolved from the
 * resource table (`res/values/colors.xml` + `bools.xml`, night overrides in `values-night/`),
 * consumed by [DocumentSurface] for every paint it owns.
 *
 * The binding criteria are the UI/UX board's (`reports/BOARD_C1_DARK_PAGE_VERDICT.md`):
 * - **AC-1** [window] — everything behind and around pages (inter-page gap, gutters, overscroll,
 *   the base of the peep blend) is `document_surface_background`.
 * - **AC-2** [pagePlaceholder] — a page rect from its first frame until its first tile is painted,
 *   and every empty/error state, plus the masters' skeleton bars ([skeletonBar], gated by
 *   [skeletonBars]). No hardcoded `#E8E8E8` reaches a dark screen.
 * - **AC-4** [pagePaper] / [tilePlaceholder] — a STARTED page (one tile painted) is opaque true
 *   white paper, whole, while the remaining tiles stream; before that, [placeholderTile] keeps
 *   the pending tiles from covering the placeholder treatment (night: transparent).
 * - **AC-5** [outline] / [shadow] / [outlineInset] — the `#49454F` 1 dp outline (night: a full
 *   ring INSIDE the page rect) and the 2 dp 45 % drop shadow.
 * - **AC-7** light resolves to the historical literals of the surface (white sheet, `#E8E8E8`
 *   tile placeholders, centred `#CAC4D0` hairline, 18 % shadow) — zero visual change.
 * - **AC-8** every value is re-resolved from the live resource table on each
 *   [DocumentSurface] theme resolution (construction, re-attach, configuration change).
 *
 * The JVM unit-test sandbox has no app resource table (`isIncludeAndroidResources = false`), so
 * [resolve] falls back to [LIGHT] there — the same fallbacks the surface used before this class.
 */
data class SurfaceColors(
    /** `document_surface_background` — the page window. */
    val window: Int,
    /** `page_placeholder` — a page rect before its first tile / in empty and error states. */
    val pagePlaceholder: Int,
    /** `page_paper` — a started page's whole rect (opaque white paper in both themes). */
    val pagePaper: Int,
    /** `page_tile_placeholder` — a still-pending tile inside a STARTED page. */
    val tilePlaceholder: Int,
    /** `page_placeholder_tile` — a still-pending tile of a page that has not started (night: transparent). */
    val placeholderTile: Int,
    /** `page_outline`. */
    val outline: Int,
    /** `page_shadow` — the 2 dp drop shadow under every page. */
    val shadow: Int,
    /** `page_skeleton_bar`. */
    val skeletonBar: Int,
    /** `page_placeholder_skeleton_bars` — skeleton bars on a placeholder page rect (night). */
    val skeletonBars: Boolean,
    /** `page_outline_inset` — the outline as a full 1 dp ring inside the page rect (night). */
    val outlineInset: Boolean,
) {
    companion object {
        /**
         * The resource-less sandbox table: the surface's historical hardcoded light literals
         * (page sheet white, `#E8E8E8` tile placeholder, `#CAC4D0` outline, 18 % shadow, the
         * `#EEEEEE` sandbox window) — Robolectric witnesses that run without app resources
         * keep asserting the same frame they always did.
         */
        val LIGHT = SurfaceColors(
            window = 0xFFEEEEEE.toInt(),
            pagePlaceholder = 0xFFFFFFFF.toInt(),
            pagePaper = 0xFFFFFFFF.toInt(),
            tilePlaceholder = 0xFFE8E8E8.toInt(),
            placeholderTile = 0xFFE8E8E8.toInt(),
            outline = 0xFFCAC4D0.toInt(),
            shadow = 0x2E000000,
            skeletonBar = 0xFFE8E8E8.toInt(),
            skeletonBars = false,
            outlineInset = false,
        )

        /**
         * The masters' dark page treatment over the sandbox window (the same night values the
         * resource table carries): the table Robolectric witnesses inject to pin the night
         * paint logic without a resource table. Production never uses this object.
         */
        val DARK = SurfaceColors(
            window = 0xFF141218.toInt(),
            pagePlaceholder = 0xFF2B2930.toInt(),
            pagePaper = 0xFFFFFFFF.toInt(),
            tilePlaceholder = 0xFFFFFFFF.toInt(),
            placeholderTile = 0x00000000,
            outline = 0xFF49454F.toInt(),
            shadow = 0x73000000,
            skeletonBar = 0xFF49454F.toInt(),
            skeletonBars = true,
            outlineInset = true,
        )

        /**
         * Resolves every token from the live resource table of [context] — one lookup per
         * token, so a night table that lacks one cannot silently mix themes (a missing token
         * throws and the WHOLE table falls back, never a single value).
         */
        fun resolve(context: Context): SurfaceColors = try {
            SurfaceColors(
                window = context.getColor(R.color.document_surface_background),
                pagePlaceholder = context.getColor(R.color.page_placeholder),
                pagePaper = context.getColor(R.color.page_paper),
                tilePlaceholder = context.getColor(R.color.page_tile_placeholder),
                placeholderTile = context.getColor(R.color.page_placeholder_tile),
                outline = context.getColor(R.color.page_outline),
                shadow = context.getColor(R.color.page_shadow),
                skeletonBar = context.getColor(R.color.page_skeleton_bar),
                skeletonBars = context.resources.getBoolean(R.bool.page_placeholder_skeleton_bars),
                outlineInset = context.resources.getBoolean(R.bool.page_outline_inset),
            )
        } catch (_: Resources.NotFoundException) {
            LIGHT // JVM sandbox without the app resource table
        }
    }
}
