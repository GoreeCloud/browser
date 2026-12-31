package com.goreecloud.browser

import com.goreecloud.browser.core.DownloadAttempts
import com.goreecloud.browser.core.RequestGate
import org.junit.Assert.*
import org.junit.Test

class DownloadAttemptsTest {
    private val attempts = DownloadAttempts()
    private val connection = RequestGate.Connection(1, 1)

    @Test fun pauseOrRemovalRejectsLateResponses() {
        val first = requireNotNull(attempts.request(connection))
        attempts.cancel()
        assertFalse(attempts.claim(first))
    }

    @Test fun oldFailureCannotConsumeNewRetryOnSameConnection() {
        val old = requireNotNull(attempts.request(connection))
        attempts.cancel()
        val next = requireNotNull(attempts.request(connection))
        assertFalse(attempts.claim(old))
        assertTrue(attempts.claim(next))
        assertFalse(attempts.claim(next))
    }

    @Test fun retryWaitsForFinalOffsetAndKeepsItsOriginalConnection() {
        attempts.startWriter()
        assertNull(attempts.request(connection))
        val retry = requireNotNull(attempts.finishWriter(false))
        assertEquals(connection, retry.connection)
        assertNotEquals(RequestGate.Connection(1, 2), retry.connection)
        assertTrue(attempts.claim(retry))
        attempts.startWriter()
        assertNull(attempts.finishWriter(true))
    }

    @Test fun pauseCanCancelAQueuedRetry() {
        attempts.startWriter()
        assertNull(attempts.request(connection))
        attempts.cancel()
        assertNull(attempts.finishWriter(false))
    }

    @Test fun completedFileNeverStartsAQueuedRetry() {
        attempts.startWriter()
        assertNull(attempts.request(connection))
        assertNull(attempts.finishWriter(true))
    }
}
