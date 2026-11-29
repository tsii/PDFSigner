// T2R test shim — NOT production code. Minimal android.util.Log for the JVM test battery
// and the isolated AWT-block smoke: the pdfbox-android port routes every log call through
// android.util.Log (142 classes reference it); on a plain JVM the class is absent and any
// log call would die with NoClassDefFoundError. This shim prints to stderr and returns 0,
// matching the real method's contract closely enough for the engine path. On Android
// (androidTest) the framework class is used instead.
package android.util

object Log {
    private fun render(priority: String, tag: String, msg: String) {
        System.err.println("[shim:$priority] $tag: $msg")
    }

    @JvmStatic fun v(tag: String, msg: String): Int { render("V", tag, msg); return 0 }

    @JvmStatic fun d(tag: String, msg: String): Int { render("D", tag, msg); return 0 }

    @JvmStatic fun i(tag: String, msg: String): Int { render("I", tag, msg); return 0 }

    @JvmStatic fun w(tag: String, msg: String): Int { render("W", tag, msg); return 0 }

    @JvmStatic
    fun w(tag: String, msg: String, tr: Throwable?): Int {
        render("W", tag, msg + " (" + tr + ")")
        return 0
    }

    @JvmStatic fun e(tag: String, msg: String): Int { render("E", tag, msg); return 0 }

    @JvmStatic
    fun e(tag: String, msg: String, tr: Throwable?): Int {
        render("E", tag, msg + " (" + tr + ")")
        return 0
    }

    @JvmStatic
    fun println(priority: Int, tag: String, msg: String): Int {
        render("L" + priority, tag, msg)
        return 0
    }
}
