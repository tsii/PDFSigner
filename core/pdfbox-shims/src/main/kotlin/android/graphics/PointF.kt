// T2R test shim — NOT production code. Minimal android.graphics.PointF for the JVM
// battery and the isolated AWT-block smoke: the port's Matrix.transformPoint (used in
// appearance generation) returns one. Faithful: x/y fields, two constructors.
package android.graphics

class PointF() {

    @JvmField var x: Float = 0f

    @JvmField var y: Float = 0f

    constructor(x: Float, y: Float) : this() {
        this.x = x
        this.y = y
    }
}
