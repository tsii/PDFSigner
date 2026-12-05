package de.ii.pdfsigner.applog

import de.ii.pdfsigner.BuildConfig
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLog

/** SF-06A: release emits nothing; debug keeps stable event/class evidence only. */
@RunWith(RobolectricTestRunner::class)
class AppLogTest {

    private val canary = "content://private/Alice-contract.pdf"

    @Before
    fun resetLog() {
        ShadowLog.reset()
    }

    private fun appLogs() = ShadowLog.getLogs().filter { it.tag == AppLog.DEFAULT_TAG }

    @Test
    fun `warning keeps event and exception class but never the throwable message`() {
        AppLog.w("open_failed", RuntimeException(canary))

        val logs = appLogs()
        if (BuildConfig.DEBUG) {
            assertTrue(logs.any { it.msg.contains("open_failed") })
            assertTrue(logs.any { it.msg.contains("java.lang.RuntimeException") })
            assertTrue(logs.none { it.msg.contains(canary) })
        } else {
            assertTrue(logs.isEmpty())
        }
    }

    @Test
    fun `lazy detail is evaluated in debug and not evaluated or emitted in release`() {
        var evaluated = false
        AppLog.d {
            evaluated = true
            canary
        }

        if (BuildConfig.DEBUG) {
            assertTrue(evaluated)
            assertTrue(appLogs().any { it.msg.contains(canary) })
        } else {
            assertFalse(evaluated)
            assertTrue(appLogs().isEmpty())
        }
    }

    @Test
    fun `lazy info is evaluated in debug and not evaluated or emitted in release`() {
        var evaluated = false
        AppLog.i {
            evaluated = true
            canary
        }

        if (BuildConfig.DEBUG) {
            assertTrue(evaluated)
            assertTrue(appLogs().any { it.msg.contains(canary) })
        } else {
            assertFalse(evaluated)
            assertTrue(appLogs().isEmpty())
        }
    }

    @Test
    fun `plain debug event is gated by variant`() {
        AppLog.i("session_restored")
        val logs = appLogs()
        if (BuildConfig.DEBUG) {
            assertTrue(logs.any { it.msg == "session_restored" })
        } else {
            assertTrue(logs.isEmpty())
        }
    }
}