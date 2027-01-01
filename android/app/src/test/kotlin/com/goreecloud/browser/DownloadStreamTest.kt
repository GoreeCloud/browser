package com.goreecloud.browser

import com.goreecloud.browser.core.DownloadStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.*
import org.junit.Test

class DownloadStreamTest {
    @Test fun cancelledBeforeStartReadsNothing() {
        val input = ByteArrayInputStream(byteArrayOf(1, 2))
        val stream = DownloadStream(input, 7)
        stream.cancel()
        assertFalse(stream.copyTo(ByteArrayOutputStream()) { fail() })
        assertEquals(2, input.available())
        assertEquals(7L, stream.count)
    }

    @Test fun interruptionDuringReadDiscardsReturnedBytes() {
        lateinit var stream: DownloadStream
        val input = object : ByteArrayInputStream(byteArrayOf(1, 2)) {
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                val n = super.read(b, off, len)
                stream.cancel()
                return n
            }
        }
        stream = DownloadStream(input, 3)
        val out = ByteArrayOutputStream()
        assertFalse(stream.copyTo(out) { fail() })
        assertEquals(0, out.size())
        assertEquals(3L, stream.count)
    }

    @Test fun closingBlockedReadDoesNotPublishItsLastByteOrCloseTwice() {
        val reading = CountDownLatch(1)
        val closed = CountDownLatch(1)
        val calls = AtomicInteger()
        val input = object : InputStream() {
            override fun read(): Int = error("Expected buffered reads")
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                reading.countDown()
                check(closed.await(5, TimeUnit.SECONDS))
                b[off] = 1
                return 1
            }
            override fun close() {
                calls.incrementAndGet()
                closed.countDown()
            }
        }
        val stream = DownloadStream(input, 9)
        val worker = Executors.newSingleThreadExecutor()
        try {
            val result = worker.submit<Boolean> { stream.use { it.copyTo(ByteArrayOutputStream()) { fail() } } }
            assertTrue(reading.await(5, TimeUnit.SECONDS))
            stream.cancel()
            stream.close()
            assertFalse(result.get(5, TimeUnit.SECONDS))
            assertEquals(9L, stream.count)
            assertEquals(1, calls.get())
        } finally {
            closed.countDown()
            worker.shutdownNow()
        }
    }

    @Test fun manualRetryUsesOnlyCommittedBytes() {
        val bytes = ByteArray(150000) { (it % 251).toByte() }
        val out = ByteArrayOutputStream()
        val first = DownloadStream(bytes.inputStream(), 0)
        assertFalse(first.copyTo(out) { first.cancel() })
        val offset = first.count.toInt()
        assertTrue(offset in 1 until bytes.size)
        assertEquals(offset, out.size())
        val retry = DownloadStream(bytes.inputStream(offset, bytes.size - offset), first.count)
        assertTrue(retry.copyTo(out) {})
        assertEquals(bytes.size.toLong(), retry.count)
        assertArrayEquals(bytes, out.toByteArray())
    }
}
