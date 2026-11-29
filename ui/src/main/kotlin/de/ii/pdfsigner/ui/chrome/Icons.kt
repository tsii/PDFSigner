package de.ii.pdfsigner.ui.chrome

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import de.ii.pdfsigner.ui.theme.PdfSignerDimensions

/**
 * Glyphs of the masters as ImageVectors. The SVGs draw each icon as a path
 * inside a 24 dp box (brief §Iconography); the exact path data is embedded here
 * so renders match the masters glyph-for-glyph without the Material Symbols
 * font asset (N2 footprint) or the material-icons-extended dependency. Tinting
 * follows `LocalContentColor` (material3) via `Icon`.
 *
 * Source elements (light and dark files carry identical paths):
 * - back     S02 <path d='M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20v-2z'>
 * - share    S02 <path d='M18 16.08c-.76 …'> (share glyph)
 * - overflow S02 three <circle cx='380' cy='46|52|58' r='2.2'> → dots at y 6/12/18 of the 24 box
 * - edit     S07 <path d='M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04…'>
 * - caret    S05 <path d='M7 10 l5 5 5 -5 z'>
 * - pager    S02 <path d='M15 6 l-8 6 8 6 z'> / <path d='M9 6 l8 6 -8 6 z'>
 */
object PdfSignerIcons {
    /** Top-bar back (all document screens). */
    val Back: ImageVector by lazy {
        masterVector("PsBack", "M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20v-2z", autoMirror = true)
    }

    /** Top-bar share (S02/S04b/S06 only). */
    val Share: ImageVector by lazy {
        masterVector(
            "PsShare",
            "M18 16.08c-.76 0-1.44.3-1.96.77L8.91 12.7c.05-.23.09-.46.09-.7s-.04-.47-.09-.7l7.05-4.11" +
                "c.54.5 1.25.81 2.04.81 1.66 0 3-1.34 3-3s-1.34-3-3-3-3 1.34-3 3c0 .24.04.47.09.7L8.04 9.81" +
                "C7.5 9.31 6.79 9 6 9c-1.66 0-3 1.34-3 3s1.34 3 3 3c.79 0 1.5-.31 2.04-.81l7.12 4.16c-.05.21-.08.43-.08.65 " +
                "0 1.61 1.31 2.92 2.92 2.92 1.61 0 2.92-1.31 2.92-2.92s-1.31-2.92-2.92-2.92z",
        )
    }

    /** Top-bar overflow (three 2.2 dp dots at y 6/12/18). */
    val MoreVert: ImageVector by lazy {
        fun dot(cy: Float): String {
            val top = cy - 2.2f
            return "M12 ${top}a2.2 2.2 0 1 0 0 4.4a2.2 2.2 0 1 0 0-4.4z"
        }
        masterVector("PsMoreVert", dot(6f) + dot(12f) + dot(18f))
    }

    /** S07 filename trailing icon. */
    val Edit: ImageVector by lazy {
        masterVector(
            "PsEdit",
            "M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04c.39-.39.39-1.02 0-1.41" +
                "l-2.34-2.34c-.39-.39-1.02-.39-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z",
        )
    }

    /** S05 dropdown caret at the field end. */
    val DropDown: ImageVector by lazy { masterVector("PsDropDown", "M7 10l5 5 5-5z", autoMirror = true) }

    /** S02 pager previous page. */
    val PagerPrevious: ImageVector by lazy { masterVector("PsPagerPrevious", "M15 6l-8 6 8 6z", autoMirror = true) }

    /** S02 pager next page. */
    val PagerNext: ImageVector by lazy { masterVector("PsPagerNext", "M9 6l8 6-8 6z", autoMirror = true) }
}

private fun masterVector(name: String, pathData: String, autoMirror: Boolean = false): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = PdfSignerDimensions.IconSize,
        defaultHeight = PdfSignerDimensions.IconSize,
        viewportWidth = 24f,
        viewportHeight = 24f,
        autoMirror = autoMirror,
    )
        .addPath(pathData = addPathNodes(pathData), fill = SolidColor(Color.Black))
        .build()
