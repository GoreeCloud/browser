package com.goreecloud.browser

import com.goreecloud.browser.core.RequestGate
import org.junit.Assert.*
import org.junit.Test

class RequestGateTest {
    private var shield: Long? = null
    private val gate = RequestGate { shield }

    @Test fun startupWaitsForBothPartsInEitherOrder() {
        gate.routesReady()
        assertFalse(gate.startOnce())
        assertFalse(gate.interrupted)
        gate.routesLost()
        shield = 1L
        assertFalse(gate.startOnce())
        gate.routesReady()
        assertTrue(gate.startOnce())
        assertFalse(gate.startOnce())
    }

    @Test fun shieldLossRevokesOutstandingWorkAndDoesNotRestartStartup() {
        shield = 1L
        gate.routesReady()
        assertTrue(gate.startOnce())
        val old = requireNotNull(gate.current)
        shield = null
        assertTrue(gate.interrupted)
        assertNull(gate.current)
        shield = 2L
        assertNotEquals(old, requireNotNull(gate.current))
        assertFalse(gate.interrupted)
        assertFalse(gate.startOnce())
    }

    @Test fun routeLossRequiresFreshAcknowledgementAndInvalidatesResponses() {
        gate.routesReady()
        shield = 3L
        assertTrue(gate.startOnce())
        val old = requireNotNull(gate.current)
        gate.routesLost()
        assertNull(gate.current)
        gate.routesReady()
        assertNotEquals(old, requireNotNull(gate.current))
        assertFalse(gate.startOnce())
    }
}
