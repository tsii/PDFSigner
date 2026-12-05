package de.ii.pdfsigner.pdfbox

import java.io.IOException
import java.io.InputStream

/**
 * Input-stream boundary for untrusted content (SF-01 / F-01).
 *
 * Metadata is only a preflight optimisation: this stream is the enforcement point.
 * It permits exactly [maxBytes] payload bytes and throws [IOException] when a caller
 * observes the first byte above that ceiling. A caller that stops exactly at the cap
 * still observes normal EOF, so the exact boundary remains usable.
 *
 * `skip` deliberately reports zero: skipping is optional for [InputStream] callers and
 * refusing it here prevents a skip/reset path from silently bypassing the byte budget.
 */
internal class BoundedInputStream(
    private val delegate: InputStream,
    private val maxBytes: Long,
) : InputStream() {

    init {
        require(maxBytes >= 0) { "maxBytes must be non-negative" }
    }

    private var count: Long = 0
    private var markCount: Long = 0
    private var failed: Boolean = false

    override fun read(): Int {
        if (failed) throw overLimit()
        if (count >= maxBytes) {
            val next = delegate.read()
            if (next < 0) return -1
            failed = true
            throw overLimit()
        }
        val next = delegate.read()
        if (next >= 0) count++
        return next
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (failed) throw overLimit()
        if (length == 0) return 0
        if (count >= maxBytes) {
            val next = delegate.read()
            if (next < 0) return -1
            failed = true
            throw overLimit()
        }
        val remaining = maxBytes - count
        val allowed = minOf(length.toLong(), remaining).toInt()
        val read = delegate.read(buffer, offset, allowed)
        if (read > 0) count += read
        return read
    }

    override fun skip(byteCount: Long): Long = 0L

    override fun available(): Int {
        val remaining = (maxBytes - count).coerceAtLeast(0)
        return minOf(delegate.available().toLong(), remaining).toInt()
    }

    override fun markSupported(): Boolean = delegate.markSupported()

    override fun mark(readLimit: Int) {
        delegate.mark(readLimit)
        markCount = count
    }

    override fun reset() {
        delegate.reset()
        count = markCount
    }

    override fun close() {
        delegate.close()
    }

    private fun overLimit(): IOException =
        IOException("Document exceeds the configured byte limit")
}