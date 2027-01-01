package com.goreecloud.browser

import com.goreecloud.browser.core.SpaceBindings
import org.junit.Assert.*
import org.junit.Test

class SpaceBindingsTest {
    private val port = Any()
    private var shield: Long? = 1L
    private val binds = SpaceBindings<Any> { shield }.apply { replace(port) }
    private val results = mutableListOf<Boolean>()

    @Test fun replacementSessionNeedsItsOwnReply() {
        val old = binds.request("tab") { fail() }
        val fresh = binds.request("tab") { results.add(it) }
        assertNotEquals(old, fresh)
        binds.answer(port, old, true)
        assertTrue(results.isEmpty())
        binds.answer(port, fresh, true)
        binds.answer(port, fresh, true)
        assertEquals(listOf(true), results)
    }

    @Test fun lostConnectionFailsPendingAndCannotAnswerForItsSuccessor() {
        val old = binds.request("tab") { results.add(it) }
        val next = Any()
        binds.replace(next)
        assertFalse(binds.owns(port))
        val fresh = binds.request("tab") { results.add(it) }
        binds.answer(next, old, true)
        binds.answer(port, fresh, true)
        assertEquals(listOf(false), results)
        binds.answer(next, fresh, true)
        assertEquals(listOf(false, true), results)
    }

    @Test fun closeAndDenialAreFinalAndScoped() {
        val closed = binds.request("one") { fail() }
        val denied = binds.request("two") { results.add(it) }
        binds.cancel("one")
        binds.answer(port, closed, true)
        binds.answer(port, denied, false)
        binds.answer(port, denied, true)
        assertEquals(listOf(false), results)
    }

    @Test fun shieldMustRemainOnTheSameLiveConnection() {
        val before = binds.request("tab") { results.add(it) }
        shield = null
        val during = binds.request("other") { results.add(it) }
        shield = 2L
        binds.answer(port, before, true)
        binds.answer(port, during, true)
        val after = binds.request("tab") { results.add(it) }
        binds.answer(port, after, true)
        val lost = binds.request("tab") { results.add(it) }
        shield = null
        binds.answer(port, lost, true)
        assertEquals(listOf(false, false, true, false), results)
    }

    @Test fun disconnectClearsBeforeCallingBack() {
        val key = binds.request("tab") { results.add(it) }
        binds.replace(null)
        binds.answer(port, key, true)
        assertFalse(binds.owns(port))
        assertEquals(listOf(false), results)
    }
}
