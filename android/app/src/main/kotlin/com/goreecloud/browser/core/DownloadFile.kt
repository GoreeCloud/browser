package com.goreecloud.browser.core

/** What may happen to a stored file after an interruption. A published file is never written again. */
internal object DownloadFile {
    enum class Row { Pending, Published, Gone, Unknown }
    enum class Next { Publish, Done, StartOver, NewFile, Wait }

    /** For a download whose record says that every byte was stored and checked. */
    fun finish(row: Row, stored: Long?, total: Long): Next = when (row) {
        Row.Published -> Next.Done
        Row.Gone -> Next.NewFile
        Row.Unknown -> Next.Wait
        Row.Pending -> when {
            stored == null || total < 0 -> Next.Wait
            stored == total -> Next.Publish
            else -> Next.StartOver
        }
    }

    /** A server refuses a range that starts at the end, so a whole file is never continued. */
    fun offset(done: Long, total: Long, validator: String?, known: Boolean): Long =
        if (known && validator != null && done > 0 && (total < 0 || done < total)) done else 0L
}
