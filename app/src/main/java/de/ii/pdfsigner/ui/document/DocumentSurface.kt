package de.ii.pdfsigner.ui.document

import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import de.ii.pdfsigner.R

/**
 * Empty custom View that will become the document surface (tiled page rendering,
 * pan/zoom and ink arrive in T3/T4).
 *
 * T1 scope: it paints a placeholder background and nothing else, so the
 * Compose host ([DocumentRoute]) can be verified end-to-end at compile level.
 * The class stays free of Compose dependencies — it is a plain Android View
 * embedded through `AndroidView`.
 */
class DocumentSurface @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private val placeholderPaint = Paint().apply {
        style = Paint.Style.FILL
        color = resolvePlaceholderColor()
    }

    private fun resolvePlaceholderColor(): Int =
        context.getColor(R.color.document_surface_background)

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Follow day/night mode without recreating the view.
        placeholderPaint.color = resolvePlaceholderColor()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), placeholderPaint)
    }
}
