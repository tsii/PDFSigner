package de.ii.pdfsigner.saveshare

import android.content.Context
import android.net.Uri
import java.io.File
import java.util.UUID
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * SF-07 / F-07 witnesses: every share gets a fresh random child below the single
 * FileProvider cache root, one share's directory cannot enumerate another share's
 * bytes, and chooser/housekeeping cleanup removes all active and stale trees.
 */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [PortAssetsShadow::class])
class ShareStagingIsolationTest {

    private val context: Context get() = RuntimeEnvironment.getApplication()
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
    fun `same-name shares use distinct random child directories and content uris`() {
        val staged = mutableListOf<File>()
        val sender = ShareSender(context) { file ->
            staged += file
            val relative = file.relativeTo(shareRoot).invariantSeparatorsPath
            Uri.parse("content://share.test/$relative")
        }
        val payload = "%PDF-same-share-payload".toByteArray()

        val firstIntent = sender.shareIntent("same-name.pdf", payload)
        val secondIntent = sender.shareIntent("same-name.pdf", payload)

        assertEquals("two share writes must reach the injected URI seam", 2, staged.size)
        val first = staged[0]
        val second = staged[1]
        val firstDir = first.parentFile!!
        val secondDir = second.parentFile!!

        // cache/share/<random UUID>/<sanitised leaf>, never cache/share/<leaf>.
        assertEquals(shareRoot.canonicalFile, firstDir.parentFile!!.canonicalFile)
        assertEquals(shareRoot.canonicalFile, secondDir.parentFile!!.canonicalFile)
        assertNotEquals("each share needs its own directory", firstDir.canonicalFile, secondDir.canonicalFile)
        assertEquals("same-name.pdf", first.name)
        assertEquals("same-name.pdf", second.name)
        assertFalse("legacy flat staging must not remain", File(shareRoot, "same-name.pdf").exists())
        assertEquals(4, UUID.fromString(firstDir.name).version())
        assertEquals(4, UUID.fromString(secondDir.name).version())

        assertArrayEquals(payload, first.readBytes())
        assertArrayEquals(payload, second.readBytes())
        assertNotEquals(
            "the URI must identify the per-share child, not only the leaf",
            firstIntent.getParcelableExtra<Uri>(android.content.Intent.EXTRA_STREAM),
            secondIntent.getParcelableExtra<Uri>(android.content.Intent.EXTRA_STREAM),
        )
    }

    @Test
    fun `later share directory cannot see earlier staged files`() {
        val staged = mutableListOf<File>()
        val sender = ShareSender(context) { file ->
            staged += file
            Uri.parse("content://share.test/${file.name}")
        }
        val firstBytes = "first share private bytes".toByteArray()
        val secondBytes = "second share private bytes".toByteArray()

        sender.shareIntent("first.pdf", firstBytes)
        sender.shareIntent("second.pdf", secondBytes)

        val first = staged[0]
        val second = staged[1]
        assertTrue("staging a later share must not clear the active one", first.isFile)
        assertEquals(
            "the later share sees only its own directory",
            listOf("second.pdf"),
            second.parentFile!!.listFiles()!!.map { it.name }.sorted(),
        )
        assertFalse(File(second.parentFile, "first.pdf").exists())
        assertArrayEquals(secondBytes, second.readBytes())
        assertFalse(
            "the later directory must not expose the earlier payload",
            second.parentFile!!.listFiles()!!.any { it.readBytes().contentEquals(firstBytes) },
        )

        sender.clearStaged()
        assertFalse("chooser/housekeeping cleanup removes active and stale trees", shareRoot.exists())
    }

    @Test
    fun `canonical traversal in a direct stage name fails closed without a write`() {
        val sender = ShareSender(context) { file -> Uri.parse("content://share.test/${file.name}") }
        val escaped = File(context.cacheDir, "escaped.pdf")
        escaped.delete()

        assertThrows(java.io.IOException::class.java) {
            sender.shareIntent("../../escaped.pdf", "must not escape".toByteArray())
        }

        assertFalse("no payload may be written outside the isolated child", escaped.exists())
        assertFalse(
            "the failed share must not leave a staged file",
            shareRoot.exists() && shareRoot.walkTopDown().any { it.isFile },
        )
    }
}