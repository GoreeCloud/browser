package com.goreecloud.browser.core

import java.util.UUID

/** Main thread only. A Space reply belongs to one attempt on one native connection. */
internal class SpaceBindings<P : Any>(private val shield: () -> Long?) {
    private var current: P? = null
    private class Attempt(val tab: String, val finish: (Boolean) -> Unit)
    private val pending = mutableMapOf<String, Attempt>()

    fun owns(port: P) = current === port

    fun replace(port: P?) {
        current = port
        val lost = pending.values.toList()
        pending.clear()
        lost.forEach { it.finish(false) }
    }

    fun cancel(tab: String) {
        pending.values.removeAll { it.tab == tab }
    }

    fun request(tab: String, finish: (Boolean) -> Unit): String {
        check(current != null)
        cancel(tab)
        val key = UUID.randomUUID().toString()
        val connection = shield()
        pending[key] = Attempt(tab) { accepted ->
            finish(accepted && connection != null && connection == shield())
        }
        return key
    }

    fun answer(port: P, key: String, accepted: Boolean) {
        if (owns(port)) pending.remove(key)?.finish(accepted)
    }
}
