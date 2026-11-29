// T2R test shim — NOT production code. Minimal android.graphics.RectF for the JVM
// battery and the isolated AWT-block smoke: the port's flatten path takes the bounds of a
// transformed appearance box through it (PDAcroForm.getTransformedAppearanceBBox).
package android.graphics

class RectF() {

    @JvmField var left: Float = 0f
    @JvmField var top: Float = 0f
    @JvmField var right: Float = 0f
    @JvmField var bottom: Float = 0f

    constructor(left: Float, top: Float, right: Float, bottom: Float) : this() {
        this.left = left
        this.top = top
        this.right = right
        this.bottom = bottom
    }

    fun width(): Float = right - left

    fun height(): Float = bottom - top

    fun isEmpty(): Boolean = left >= right || top >= bottom
}
