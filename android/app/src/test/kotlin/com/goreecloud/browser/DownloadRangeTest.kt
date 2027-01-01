package com.goreecloud.browser

import com.goreecloud.browser.core.DownloadRange
import com.goreecloud.browser.core.DownloadStream
import java.io.ByteArrayOutputStream
import org.junit.Assert.*
import org.junit.Test

class DownloadRangeTest {
    private val tag = "\"revision-a\""
    private fun tail(range: String? = "bytes 4-9/10", length: String? = "6", etag: String? = tag,
                     status: Int = 206, offset: Long = 4, total: Long = 10, encoding: String? = null) =
        DownloadRange.response(offset, total, tag, status, range, length, etag, encoding)

    @Test fun onlySettledOffsetsSurviveRestart() {
        val attempts = com.goreecloud.browser.core.DownloadAttempts()
        attempts.startWriter()
        assertEquals(0L, attempts.savedOffset(123))
        attempts.cancel()
        assertEquals(0L, attempts.savedOffset(456))
        attempts.finishWriter(false)
        assertEquals(456L, attempts.savedOffset(456))
        attempts.startWriter()
        assertEquals(0L, attempts.savedOffset(789))
        attempts.finishWriter(true)
        assertEquals(900L, attempts.savedOffset(900))
    }

    @Test fun acceptsOnlyTheRequestedTail() {
        assertEquals(DownloadRange(4, 10, tag), tail())
        assertEquals(tail(), tail(length = null, total = -1))
        assertNull(tail(offset = 0))
        assertNull(tail(offset = 5))
        assertNull(tail(total = 11))
        assertNull(tail(encoding = "gzip"))
    }

    @Test fun invalidRangesAndSizesFailClosed() {
        for (r in listOf(null, "", "bytes 5-9/10", "bytes 4-3/10", "bytes 4-10/10", "bytes 4-8/10",
            "bytes 4-9/*", "bytes 4-9/10, 4-9/10", "bytes 4-9/9223372036854775808", "items 4-9/10"))
            assertNull(r, tail(r))
        for (size in listOf("5", "7", "-1", "+6", "6,6", "99999999999999999999")) assertNull(tail(length = size))
        for (status in listOf(200, 204, 304, 416)) assertNull(tail(status = status))
    }

    @Test fun changedWeakOrMissingValidatorsCannotAppend() {
        for (value in listOf(null, "W/$tag", "\"revision-b\"", "bad")) assertNull(tail(etag = value))
        for (value in listOf(null, "", "W/$tag", "bare", "\"a b\"", "\"a\\\"b\"", "\"a\nb\""))
            assertNull(DownloadRange.strong(value))
        assertNull(DownloadRange.response(4, 10, null, 206, "bytes 4-9/10", "6", null, null))
    }

    @Test fun fullReplacementResetsOffsetSizeAndValidatorTogether() {
        assertEquals(DownloadRange(0, 8, "\"new\""), tail(null, "8", "\"new\"", 200))
        assertEquals(DownloadRange(0, -1, null), tail(null, null, null, 200))
        assertEquals(DownloadRange(0, -1, null), tail(null, "8", tag, 200, encoding = "gzip"))
    }

    @Test fun oversizedBodyCannotWritePastDeclaredEnd() {
        val out = ByteArrayOutputStream()
        val stream = DownloadStream(ByteArray(7).inputStream(), 4, 10)
        assertFalse(stream.copyTo(out) { fail() })
        assertEquals(0, out.size())
        assertEquals(4L, stream.count)
    }
}
