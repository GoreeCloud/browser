package com.goreecloud.browser.core

import java.net.URLEncoder

/** A search engine. [suggest] is used only when someone turns live suggestions on. */
data class Engine(val id: String, val name: String, val search: String, val suggest: String? = null) {
    fun url(words: String) = search.replace("%s", URLEncoder.encode(words, "UTF-8"))
    fun suggestUrl(words: String) = suggest?.replace("%s", URLEncoder.encode(words, "UTF-8"))
}

/**
 * GoreeCloud Search is meant to be the default. It becomes one when it reaches Candidate, and only for someone
 * who has a server for it. Everyone else starts with Startpage, then Brave Search.
 */
object Engines {
    /** Set to true in the change that records GoreeCloud Search as a Candidate. */
    const val OWN_SEARCH_IS_CANDIDATE = false
    const val OWN = "goreecloud"

    val outside = listOf(
        Engine("startpage", "Startpage", "https://www.startpage.com/sp/search?query=%s", "https://www.startpage.com/osuggestions?q=%s"),
        Engine("brave", "Brave Search", "https://search.brave.com/search?q=%s", "https://search.brave.com/api/suggest?q=%s"),
        Engine("duckduckgo", "DuckDuckGo", "https://duckduckgo.com/?q=%s", "https://duckduckgo.com/ac/?q=%s&type=list"),
        Engine("mojeek", "Mojeek", "https://www.mojeek.com/search?q=%s"),
    )

    /** A GoreeCloud Search server that the person entered. Null when the address can't be one. */
    fun own(server: String): Engine? {
        val origin = (Address.parse(server) as? AddressResult.Ok)?.takeIf { it.url.startsWith("https://") || Address.isPrivateHost(it.host) }
            ?.let { Address.originOf(it.url) } ?: return null
        return Engine(OWN, "GoreeCloud Search", "$origin/search?q=%s")
    }

    /** What to search with. [chosen] is null until someone picks one themselves. */
    fun current(chosen: String?, server: String, candidate: Boolean = OWN_SEARCH_IS_CANDIDATE): Engine {
        val own = own(server)
        return when {
            chosen == OWN && own != null -> own
            chosen == null && candidate && own != null -> own
            else -> outside.find { it.id == chosen } ?: outside.first()
        }
    }

    /** Both common answer shapes: a list whose second item holds the words, or a plain list of words. */
    fun readSuggestions(json: String): List<String> = runCatching {
        val outer = org.json.JSONArray(json)
        val list = outer.optJSONArray(1) ?: outer
        (0 until list.length()).mapNotNull { list.optString(it).takeIf(String::isNotBlank) }.take(5)
    }.getOrDefault(emptyList())
}
