package com.goreecloud.browser

import com.goreecloud.browser.core.PasskeyRequests
import com.goreecloud.browser.core.PasskeyRequests.Operation
import com.goreecloud.browser.core.RequestGate.Connection
import org.junit.Assert.*
import org.junit.Test

class PasskeyRequestsTest {
    private var now = 0L
    private val requests = PasskeyRequests { now }
    private data class Handle(val id: Int)
    private val site = PasskeyRequests.Context(
        Handle(1), Handle(2), "https://identity.example.test", "identity.example.test",
        Operation.GET, Connection(3, 4), topLevel = true, secure = true, focused = true, userGesture = true,
    )

    @Test fun oneReplyPerGesture() {
        for (op in Operation.entries) {
            val start = site.copy(operation = op, origin = site.origin + ":8443")
            val ticket = requests.begin(start)!!
            now += 59_999
            assertTrue(requests.finish(ticket, start.copy(userGesture = false)))
            assertFalse(requests.finish(ticket, start))
        }
    }

    @Test fun onlyCanonicalExactHosts() {
        for (i in 1..50) assertNull(requests.begin(site.copy(origin = site.origin + ".look$i.test")))
        for (suffix in listOf("/", "?", "#", "@other.test", "%00", ".", ":0", ":443", ":65536", ":080", " ")) {
            assertNull(requests.begin(site.copy(origin = site.origin + suffix)))
        }
        for (rp in listOf("*.test", "a..test", "A.test", "-a.test", "a-.test", "é.test", "xn--a.test",
            "localhost", "127.0.0.1", "[::1]", "a".repeat(64) + ".test")) {
            assertNull(requests.begin(site.copy(origin = "https://$rp", rp = rp)))
        }
        assertNull(requests.begin(site.copy(rp = "example.test")))
        assertNull(requests.begin(site.copy(origin = "http://" + site.rp)))
        assertNull(requests.begin(site.copy(origin = "https://user@" + site.rp)))
    }

    @Test fun requiresLiveContext() {
        assertNull(requests.begin(site.copy(userGesture = false)))
        for (bad in listOf(site.copy(connection = null), site.copy(topLevel = false),
            site.copy(secure = false), site.copy(focused = false))) {
            assertNull(requests.begin(bad))
            assertFalse(requests.finish(requests.begin(site)!!, bad))
        }
        for (changed in listOf(site.copy(session = Handle(1)), site.copy(document = Handle(2)),
            site.copy(operation = Operation.CREATE), site.copy(connection = Connection(4, 4)),
            site.copy(connection = Connection(3, 5)), site.copy(origin = site.origin + ":8443"),
            site.copy(rp = "other.test"))) {
            val ticket = requests.begin(site)!!
            assertFalse(requests.finish(ticket, changed))
            assertFalse(requests.finish(ticket, site))
        }
    }

    @Test fun staleRepliesCannotConsumeNewRequests() {
        val old = requests.begin(site)!!
        val fresh = requests.begin(site)!!
        assertFalse(requests.finish(old, site))
        assertTrue(requests.finish(fresh, site))
        val expired = requests.begin(site)!!
        now += 60_000
        assertFalse(requests.finish(expired, site))
        val cancelled = requests.begin(site)!!
        requests.cancel()
        assertFalse(requests.finish(cancelled, site))
    }
}
