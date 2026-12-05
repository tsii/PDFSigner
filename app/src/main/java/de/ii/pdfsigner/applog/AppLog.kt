package de.ii.pdfsigner.applog

import android.util.Log
import de.ii.pdfsigner.BuildConfig

/**
 * SF-06 release-safe logging seam.
 *
 * Every app-authored log goes through this wrapper. Release builds emit nothing at
 * all, so document/target URIs, field names, parser-controlled strings and other
 * caller data can never reach logcat from app code. Debug builds keep stable event
 * codes and exception *class names* only; throwable messages are never rendered.
 *
 * Callers must pass fixed event codes and non-sensitive numeric/class data only.
 * Never pass a URI, display name, field name, document text or parser message.
 */
object AppLog {
    const val DEFAULT_TAG = "PDFSigner"

    fun v(message: String) = v(DEFAULT_TAG, message)
    fun d(message: String) = d(DEFAULT_TAG, message)
    fun i(message: String) = i(DEFAULT_TAG, message)
    fun w(event: String, throwable: Throwable? = null) = w(DEFAULT_TAG, event, throwable)
    fun e(event: String, throwable: Throwable? = null) = e(DEFAULT_TAG, event, throwable)

    fun v(tag: String, message: String) {
        if (BuildConfig.DEBUG) Log.v(tag, message)
    }

    fun d(tag: String, message: String) {
        if (BuildConfig.DEBUG) Log.d(tag, message)
    }

    fun i(tag: String, message: String) {
        if (BuildConfig.DEBUG) Log.i(tag, message)
    }

    fun w(tag: String, event: String, throwable: Throwable? = null) {
        if (BuildConfig.DEBUG) Log.w(tag, withClass(event, throwable))
    }

    fun e(tag: String, event: String, throwable: Throwable? = null) {
        if (BuildConfig.DEBUG) Log.e(tag, withClass(event, throwable))
    }

    /**
     * Debug-only lazy detail. The lambda is not evaluated in release builds, so
     * formatting or constructing diagnostic text cannot leak or cost anything there.
     * Callers must still keep the content non-sensitive for debug builds.
     */
    fun d(tag: String = DEFAULT_TAG, detail: () -> String) {
        if (BuildConfig.DEBUG) Log.d(tag, detail())
    }

    /** Debug-only lazy info detail; release neither evaluates nor emits it. */
    fun i(tag: String = DEFAULT_TAG, detail: () -> String) {
        if (BuildConfig.DEBUG) Log.i(tag, detail())
    }

    private fun withClass(event: String, throwable: Throwable?): String =
        if (throwable == null) event else "$event class=${throwable.javaClass.name}"
}