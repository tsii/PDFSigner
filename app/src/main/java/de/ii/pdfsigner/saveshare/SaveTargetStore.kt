package de.ii.pdfsigner.saveshare

import java.io.File
import java.io.IOException
import org.json.JSONObject

/**
 * SF-02 (F-02): the persisted SAF save target **bound to the document it was chosen
 * for**. The old format stored one bare target URI, so a target picked for document A
 * was restored for every later document and a re-save could truncate A's file while B
 * was open.
 *
 * The record is one small versioned JSON object:
 *
 * ```json
 * {"version":1,"documentUri":"<exact open URI string>","targetUri":"<exact SAF target URI string>"}
 * ```
 *
 * Both URI strings are opaque: they are never parsed, canonicalised, decoded or
 * logged, and a restore requires an exact [String] match of the currently open
 * document URI. Legacy bare-URI files, malformed JSON, missing/null fields and
 * unsupported versions all fail closed (no target). A legacy file is ignored and
 * left in place until the next successful explicit SAF save overwrites it with a
 * bound record; a re-save can therefore never guess that the current document owns
 * an old target.
 *
 * Writes are temp-file + atomic rename in the same directory (the session-store
 * discipline): a failed write cannot replace a prior valid record with a partial
 * one.
 */
internal class SaveTargetStore(private val file: File) {

    /** The current record's exact document URI, or null when no valid record exists. */
    private data class Record(val documentUri: String, val targetUri: String)

    /**
     * Returns the saved target only for an exact [documentUri] match. Never writes:
     * unreadable/legacy/foreign records are simply not restorable.
     */
    fun load(documentUri: String): String? {
        val record = readRecord() ?: return null
        return if (record.documentUri == documentUri) record.targetUri else null
    }

    /**
     * Persists [documentUri] + [targetUri] atomically. Throws [IOException] (or a
     * JSON failure) on a failed write; the previous record stays intact.
     */
    fun save(documentUri: String, targetUri: String) {
        require(documentUri.isNotEmpty()) { "documentUri must not be empty" }
        require(targetUri.isNotEmpty()) { "targetUri must not be empty" }
        val json = JSONObject()
            .put("version", VERSION)
            .put("documentUri", documentUri)
            .put("targetUri", targetUri)
            .toString()
        val dir = file.parentFile ?: throw IOException("save target has no parent directory")
        if (!dir.isDirectory && !dir.mkdirs()) {
            throw IOException("cannot create save target directory")
        }
        val temp = tempFile()
        // Write the complete record first. If this throws, the live record is untouched.
        temp.writeText(json, Charsets.UTF_8)
        if (!temp.renameTo(file)) {
            temp.delete()
            throw IOException("cannot atomically replace save target record")
        }
    }

    /** Clears the record unconditionally (forgetWip). */
    fun clear() {
        file.delete()
        tempFile().delete()
    }

    /**
     * Clears the record only when it belongs to [documentUri]. Used when the current
     * document has no in-memory target: another document's persisted pair must survive
     * (warm A -> B -> A must not lose A's target merely because B was opened).
     */
    fun clearFor(documentUri: String) {
        val record = readRecord() ?: return
        if (record.documentUri == documentUri) clear()
    }

    private fun tempFile(): File = File(file.parentFile, file.name + ".tmp")

    private fun readRecord(): Record? {
        if (!file.isFile) return null
        val text = try {
            file.readText(Charsets.UTF_8)
        } catch (_: Exception) {
            return null
        }
        if (text.isBlank()) return null
        return try {
            val json = JSONObject(text)
            val version = json.opt("version")
            if (version !is Int || version != VERSION) return null
            val documentUri = json.opt("documentUri")
            val targetUri = json.opt("targetUri")
            if (documentUri !is String || documentUri.isEmpty()) return null
            if (targetUri !is String || targetUri.isEmpty()) return null
            Record(documentUri, targetUri)
        } catch (_: Exception) {
            null
        }
    }

    private companion object {
        const val VERSION = 1
    }
}