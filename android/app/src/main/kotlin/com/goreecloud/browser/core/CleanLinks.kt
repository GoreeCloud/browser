// From Lite Browser (GPL-3.0-or-later), https://github.com/GoreeCloud/lite-browser, revision 02e98a8bc0.
package com.goreecloud.browser.core

object CleanLinks {
    private val exact = setOf(
        "fbclid", "gclid", "gclsrc", "dclid", "gbraid", "wbraid", "msclkid", "twclid", "ttclid", "yclid", "igshid", "igsh",
        "mc_cid", "mc_eid", "mkt_tok", "_hsenc", "_hsmi", "vero_id", "oly_anon_id", "oly_enc_id", "rb_clickid", "s_cid", "wickedid",
    )
    private class Between(val host: String, val path: String, vararg val names: String)
    /** Addresses that only pass people on, and where they hide the real one. The same list is in shield/rules.js. */
    private val between = listOf(
        Between("www.google.com", "/url", "q", "url"), Between("l.facebook.com", "/l.php", "u"), Between("lm.facebook.com", "/l.php", "u"),
        Between("l.instagram.com", "/", "u"), Between("www.youtube.com", "/redirect", "q"), Between("out.reddit.com", "", "url"),
        Between("duckduckgo.com", "/l/", "uddg"), Between("t.umblr.com", "/redirect", "z"), Between("steamcommunity.com", "/linkfilter/", "u", "url"),
        Between("slack-redir.net", "/link", "url"), Between("vk.com", "/away.php", "to"), Between("www.linkedin.com", "/redir/redirect", "url"),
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

    /** The real address behind one that only passes people on. The same address when there is none. */
    fun direct(url: String): String {
        val host = Address.hostOf(url) ?: return url
        val rest = url.substringAfter("://").substringBefore('#')
        val path = "/" + rest.substringBefore('?').substringAfter('/', "")
        val by = between.find { it.host == host && (it.path.isEmpty() || it.path == path) } ?: return url
        val values = rest.substringAfter('?', "").split('&').associate { it.substringBefore('=') to it.substringAfter('=', "") }
        for (name in by.names) {
            val to = values[name]?.let { runCatching { java.net.URLDecoder.decode(it, "UTF-8") }.getOrNull() } ?: continue
            if (Pages.isWeb(to)) return if (Address.hostOf(to).let { it == null || it == host }) url else to
        }
        return url
    }
}
