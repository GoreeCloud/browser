package com.goreecloud.browser

object Address {
    /** What a page may open. Anything else is refused. */
    fun allowed(uri: String) = uri.substringBefore(':').lowercase() in setOf("http", "https") || uri == "about:blank"
}
