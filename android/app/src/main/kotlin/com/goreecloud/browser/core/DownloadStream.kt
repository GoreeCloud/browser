package com.goreecloud.browser.core

import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.atomic.AtomicBoolean

/** One writer owns the offset. A cancelled read must not deliver another buffer. */
internal class DownloadStream(private val input: InputStream, offset: Long, private val total: Long = -1) : AutoCloseable {
    private val closed = AtomicBoolean()
    @Volatile private var cancelled = false
    var count = offset
        private set

    fun cancel() { cancelled = true }

    fun copyTo(out: OutputStream, progress: (Long) -> Unit): Boolean {
        val part = ByteArray(64 * 1024)
        while (!cancelled) {
            val n = input.read(part)
            if (cancelled) return false
            if (n < 0) return total < 0 || count == total
            if (total >= 0 && n > total - count) return false
            out.write(part, 0, n)
            count += n
            progress(count)
        }
        return false
    }

    override fun close() {
        if (closed.compareAndSet(false, true)) input.close()
    }
}
