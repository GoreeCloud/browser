package com.goreecloud.browser

import com.goreecloud.browser.core.DownloadFile
import com.goreecloud.browser.core.DownloadFile.Next
import com.goreecloud.browser.core.DownloadFile.Row
import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadFileTest {
    @Test fun onlyAWholePendingFileIsPublished() {
        assertEquals(Next.Publish, DownloadFile.finish(Row.Pending, 10, 10))
        for (stored in listOf(-1L, 0L, 9L, 11L)) assertEquals(Next.StartOver, DownloadFile.finish(Row.Pending, stored, 10))
    }

    @Test fun aMissingFileIsNotAnEmptyOne() = assertEquals(Next.StartOver, DownloadFile.finish(Row.Pending, -1, 0))

    @Test fun aPublishedFileIsDoneAndNeverWrittenAgain() {
        for (stored in listOf(null, 0L, 9L, 10L)) assertEquals(Next.Done, DownloadFile.finish(Row.Published, stored, 10))
    }

    @Test fun uncertaintyChangesNothing() {
        assertEquals(Next.Wait, DownloadFile.finish(Row.Unknown, 10, 10))
        assertEquals(Next.Wait, DownloadFile.finish(Row.Pending, null, 10))
        assertEquals(Next.Wait, DownloadFile.finish(Row.Pending, 10, -1))
        assertEquals(Next.NewFile, DownloadFile.finish(Row.Gone, null, 10))
    }

    @Test fun rangesStartOnlyInsideAKnownFile() {
        val tag = "\"one\""
        assertEquals(4L, DownloadFile.offset(4, 10, tag, true))
        assertEquals(4L, DownloadFile.offset(4, -1, tag, true))
        assertEquals(0L, DownloadFile.offset(10, 10, tag, true))
        assertEquals(0L, DownloadFile.offset(11, 10, tag, true))
        assertEquals(0L, DownloadFile.offset(0, 10, tag, true))
        assertEquals(0L, DownloadFile.offset(4, 10, null, true))
        assertEquals(0L, DownloadFile.offset(4, 10, tag, false))
    }
}
