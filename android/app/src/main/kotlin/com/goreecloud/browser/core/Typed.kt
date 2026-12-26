package com.goreecloud.browser.core

/** What someone meant by the text in the address field. */
sealed interface Typed {
    data class Page(val url: String) : Typed
    data class Search(val words: String) : Typed

    companion object {
        fun read(text: String): Typed? {
            val typed = text.trim()
            if (typed.isEmpty()) return null
            val address = Address.parse(typed) as? AddressResult.Ok ?: return Search(typed.take(2000))
            // Home devices often have no certificate. Everything else starts out secure.
            return Page(if (address.schemeGuessed && Address.isPrivateHost(address.host)) "http" + address.url.removePrefix("https") else address.url)
        }
    }
}

object Pages {
    /** What a page may open. Anything else is refused. */
    fun allowed(uri: String) = uri.substringBefore(':').lowercase() in setOf("http", "https", "blob", "data") || uri == "about:blank"
    fun isWeb(uri: String) = uri.startsWith("https://", true) || uri.startsWith("http://", true)
    fun site(url: String) = Address.hostOf(url)?.removePrefix("www.") ?: url
}
