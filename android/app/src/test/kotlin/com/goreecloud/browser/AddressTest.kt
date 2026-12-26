package com.goreecloud.browser

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AddressTest {
    @Test fun `pages may only open web addresses`() {
        assertTrue(Address.allowed("HTTPS://example.com/"))
        assertTrue(Address.allowed("about:blank"))
        for (bad in listOf("about:config", "file:///a", "moz-extension://a/b", "resource://android/a", "javascript:1", "intent:a"))
            assertFalse(bad, Address.allowed(bad))
    }
}
