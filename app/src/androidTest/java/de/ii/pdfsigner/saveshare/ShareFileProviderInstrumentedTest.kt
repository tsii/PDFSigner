package de.ii.pdfsigner.saveshare

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * SF-07 ART witness (run in the exclusive emulator wave): production
 * FileProvider.getUriForFile resolves the random nested child and the grant can read
 * exactly the staged payload. This lane only compiles it; emulator execution is
 * intentionally outside this implementation task.
 */
@RunWith(AndroidJUnit4::class)
class ShareFileProviderInstrumentedTest {

    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context: Context get() = instrumentation.targetContext
    private val sender by lazy { ShareSender(context) }
    private val shareRoot: File get() = File(context.cacheDir, ShareSender.STAGE_PATH)

    @Before
    fun clearBefore() {
        shareRoot.deleteRecursively()
    }

    @After
    fun clearAfter() {
        shareRoot.deleteRecursively()
    }

    @Test
    fun `production file provider resolves nested share and reads exact payload`() {
        val payload = instrumentation.context.assets.open("fw4.pdf").use { it.readBytes() }

        val intent = sender.shareIntent("nested-witness.pdf", payload)

        assertEquals(Intent.ACTION_SEND, intent.action)
        assertEquals(ExportNaming.PDF_MIME, intent.type)
        assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        @Suppress("DEPRECATION")
        val uri = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
        assertEquals("content", uri?.scheme)

        val staged = shareRoot.walkTopDown().filter { it.isFile }.toList()
        assertEquals("exactly one staged file", 1, staged.size)
        val file = staged.single()
        assertEquals("nested-witness.pdf", file.name)
        assertEquals(shareRoot.canonicalFile, file.parentFile!!.parentFile!!.canonicalFile)
        assertEquals(4, UUID.fromString(file.parentFile!!.name).version())
        assertFalse(File(shareRoot, "nested-witness.pdf").exists())

        val readBack = context.contentResolver.openInputStream(uri!!)?.use { it.readBytes() }
            ?: error("FileProvider returned no input stream for $uri")
        assertArrayEquals(payload, readBack)
        assertEquals(sha256(payload), sha256(readBack))

        sender.clearStaged()
        assertFalse("the nested staging tree must be removed", shareRoot.exists())
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }
}