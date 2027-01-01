package com.goreecloud.browser.core

/** Main-thread admission for native requests. Only initial startup may queue work. */
internal class RequestGate(private val shield: () -> Long?) {
    data class Connection(val routes: Long, val shield: Long)
    private var routes = 0L
    private var configured = false
    var started = false
        private set

    val current: Connection?
        get() = if (configured) shield()?.let { Connection(routes, it) } else null

    fun routesLost() {
        configured = false
        routes++
    }

    fun routesReady() { configured = true }

    fun startOnce(): Boolean {
        if (started || current == null) return false
        started = true
        return true
    }

    val interrupted get() = started && current == null
}
