// From Lite Browser (GPL-3.0-or-later), https://github.com/GoreeCloud/lite-browser, revision 02e98a8bc0.
package com.goreecloud.browser.core

object CleanLinks {
    private val exact = setOf(
        "fbclid", "gclid", "gclsrc", "dclid", "gbraid", "wbraid", "msclkid", "twclid", "ttclid", "yclid", "igshid", "igsh",
        "mc_cid", "mc_eid", "mkt_tok", "_hsenc", "_hsmi", "vero_id", "oly_anon_id", "oly_enc_id", "rb_clickid", "s_cid", "wickedid",
    )

    /** Removes known tracking parameters and leaves every other byte of the URL alone. */
    fun clean(url: String): String {
        val hash = url.indexOf('#').let { if (it < 0) url.length else it }
        val q = url.indexOf('?')
        if (q < 0 || q > hash) return url
        val parts = url.substring(q + 1, hash).split('&')
        val kept = parts.filterNot { val k = it.substringBefore('=').lowercase(); k in exact || k.startsWith("utm_") }
        if (kept.size == parts.size) return url
        return url.substring(0, q) + (if (kept.isEmpty()) "" else "?" + kept.joinToString("&")) + url.substring(hash)
    }
}
