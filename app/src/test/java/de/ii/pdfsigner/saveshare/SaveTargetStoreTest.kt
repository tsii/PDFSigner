package de.ii.pdfsigner.saveshare

import java.io.File
import java.nio.file.Files
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * SF-02 (F-02) unit witnesses for the document-bound save-target record: exact-URI
 * restore, safe legacy migration, fail-closed parsing and the atomic-write guarantee.
 * URI strings are opaque and must never be normalised into a match.
 */
@RunWith(RobolectricTestRunner::class)
class SaveTargetStoreTest {

    private lateinit var dir: File
    private lateinit var file: File
    private lateinit var store: SaveTargetStore

    private val docA = "content://docs/A.pdf"
    private val docB = "content://docs/B.pdf"
    private val targetA = "content://saf/dest/A-signed.pdf"
    private val targetB = "content://saf/dest/B-signed.pdf"

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("sf02-save-target").toFile()
        file = File(dir, "save_target.txt")
        store = SaveTargetStore(file)
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun `missing and empty records yield no target and are not written`() {
        assertNull(store.load(docA))
        assertFalse(file.exists())

        file.writeText("")
        assertNull(store.load(docA))
        assertEquals("", file.readText())
    }

    @Test
    fun `legacy bare target is ignored and left untouched until the next explicit save`() {
        val legacy = "content://legacy/old-target.pdf"
        file.writeText(legacy)

        assertNull("a bare target has no provable owner", store.load(docA))
        assertEquals("load must not rewrite or delete the legacy value", legacy, file.readText())

        // Safe migration: only a NEW explicit SAF save binds a target to a document.
        store.save(docA, targetA)
        val record = JSONObject(file.readText())
        assertEquals(1, record.getInt("version"))
        assertEquals(docA, record.getString("documentUri"))
        assertEquals(targetA, record.getString("targetUri"))
        assertEquals(targetA, store.load(docA))
        assertFalse(file.readText().contains(legacy))
    }

    @Test
    fun `malformed missing null and unsupported records all fail closed without a write`() {
        val invalid = listOf(
            "{",
            "[]",
            "not json",
            "{}",
            """{"version":1}""",
            """{"version":1,"documentUri":"$docA"}""",
            """{"version":1,"targetUri":"$targetA"}""",
            """{"version":2,"documentUri":"$docA","targetUri":"$targetA"}""",
            """{"version":"1","documentUri":"$docA","targetUri":"$targetA"}""",
            """{"version":1,"documentUri":null,"targetUri":"$targetA"}""",
            """{"version":1,"documentUri":"$docA","targetUri":null}""",
            """{"version":1,"documentUri":"","targetUri":"$targetA"}""",
        )
        for (raw in invalid) {
            file.writeText(raw)
            assertNull("must not restore from: $raw", store.load(docA))
            assertEquals("load must not modify: $raw", raw, file.readText())
        }
    }

    @Test
    fun `restore requires the exact document URI string`() {
        store.save(docA, targetA)
        assertEquals(targetA, store.load(docA))
        assertNull("another document must not inherit A's target", store.load(docB))

        // Same resource, different URI spelling: no canonicalisation/normalisation.
        val spelled = "content://docs/./A.pdf"
        assertNull(store.load(spelled))
        assertEquals("a mismatch must not rewrite the record", targetA, store.load(docA))
    }

    @Test
    fun `clearFor only removes the matching document record`() {
        store.save(docA, targetA)
        store.clearFor(docB)
        assertTrue("B must not clear A's pair", file.isFile)
        assertEquals(targetA, store.load(docA))

        store.clearFor(docA)
        assertFalse(file.exists())
        assertNull(store.load(docA))
    }

    @Test
    fun `a failed write leaves the prior valid record intact`() {
        store.save(docA, targetA)

        // Force the temp write to fail (a directory cannot be opened as a file).
        val blocker = File(dir, "save_target.txt.tmp").apply { mkdir() }
        assertTrue(blocker.isDirectory)
        val result = runCatching { store.save(docA, targetB) }
        assertTrue("the write failure must surface", result.isFailure)
        assertEquals("the prior valid pair must survive", targetA, store.load(docA))
        assertEquals(targetA, store.load(docA))

        blocker.delete()
        store.save(docA, targetB)
        assertEquals(targetB, store.load(docA))
        assertFalse("temp file must not survive a successful save", File(dir, "save_target.txt.tmp").exists())
    }
}