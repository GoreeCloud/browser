package com.goreecloud.browser.core

import java.net.URI

/**
 * Test-only admission model. All context must come from a trusted engine callback.
 * Session and document are stable object identities. Cancel on lifecycle loss.
 * A ticket correlates one reply. It cannot authorize a credential operation.
 */
internal class PasskeyRequests(private val elapsedMillis: () -> Long) {
    enum class Operation { CREATE, GET }
    data class Context(
        val session: Any, val document: Any, val origin: String, val rp: String,
        val operation: Operation, val connection: RequestGate.Connection?,
        val topLevel: Boolean, val secure: Boolean, val focused: Boolean, val userGesture: Boolean,
    )
    class Ticket
    private class Pending(val ticket: Ticket, val context: Context, val start: Long)
    private var pending: Pending? = null

    // Main thread only. The initial model excludes parent RPs, IPs and IDNs.
    fun begin(context: Context): Ticket? = with(context) {
        cancel()
        if (!topLevel || !secure || !focused || !userGesture || connection == null) return null
        if (rp.length !in 3..253 || origin.length > 267) return null
        val labels = rp.split('.')
        if (labels.size < 2 || labels.last().none { it in 'a'..'z' }) return null
        if (labels.any { it.startsWith("xn--") || !label.matches(it) }) return null
        val port = runCatching { URI(origin).port }.getOrNull() ?: return null
        val suffix = when {
            port == -1 -> ""
            port in 1..65535 && port != 443 -> ":$port"
            else -> return null
        }
        if (origin != "https://$rp$suffix") return null
        Ticket().also { pending = Pending(it, context, elapsedMillis()) }
    }

    fun finish(ticket: Ticket, live: Context): Boolean {
        val request = pending ?: return false
        if (ticket !== request.ticket) return false
        cancel()
        val original = request.context
        return elapsedMillis() - request.start in 0L until 60_000L &&
            original.session === live.session && original.document === live.document &&
            original.copy(userGesture = live.userGesture) == live
    }

    fun cancel() { pending = null }

    private val label = Regex("[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?")
}
