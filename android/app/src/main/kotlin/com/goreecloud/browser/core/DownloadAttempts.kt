package com.goreecloud.browser.core

/** Main-thread ownership of one download. A draining writer owns the offset until it closes. */
internal class DownloadAttempts {
    class Attempt(val connection: RequestGate.Connection)
    private var pending: Attempt? = null
    private var writing = false

    fun request(connection: RequestGate.Connection): Attempt? {
        val next = Attempt(connection)
        pending = next
        return next.takeUnless { writing }
    }

    fun cancel() { pending = null }

    fun claim(attempt: Attempt): Boolean {
        if (writing || pending !== attempt) return false
        pending = null
        return true
    }

    fun startWriter() {
        check(!writing && pending == null)
        writing = true
    }

    fun finishWriter(complete: Boolean): Attempt? {
        check(writing)
        writing = false
        if (complete) cancel()
        return pending
    }
}
