// From Lite Browser (GPL-3.0-or-later), https://github.com/GoreeCloud/lite-browser, revision 02e98a8bc0.
package com.goreecloud.browser.core

import java.net.IDN

sealed interface AddressResult {
    /** [schemeGuessed] lets the caller fall back to http, for private hosts only. */
    data class Ok(val url: String, val host: String, val schemeGuessed: Boolean) : AddressResult
    data class Rejected(val reason: String) : AddressResult
}

object Address {
    private val scheme = Regex("^([A-Za-z][A-Za-z0-9+.-]*)://")
    private val opaque = Regex("^(javascript|data|file|intent|about|blob|content|mailto|tel|sms|market|view-source|android-app):", RegexOption.IGNORE_CASE)
    private val hostChars = Regex("^[a-z0-9]([a-z0-9._-]*[a-z0-9])?$")
    private val v6Chars = Regex("^[0-9a-f:.]+$")

    fun parse(input: String): AddressResult {
        val text = input.trim()
        if (text.isEmpty()) return AddressResult.Rejected("Enter an address")
        if (text.length > 4096) return AddressResult.Rejected("That address is too long")
        if (text.any { it.isWhitespace() || it.isISOControl() || it == '\\' }) return AddressResult.Rejected("An address can't contain spaces")
        if (opaque.containsMatchIn(text)) return AddressResult.Rejected("Only web addresses open here")
        val found = scheme.find(text)
        val name = found?.groupValues?.get(1)?.lowercase()
        if (name != null && name != "http" && name != "https") return AddressResult.Rejected("Only http and https addresses work here")
        val rest = if (found == null) text else text.substring(found.range.last + 1)
        val cut = rest.indexOfFirst { it == '/' || it == '?' || it == '#' }.let { if (it < 0) rest.length else it }
        val authority = rest.substring(0, cut)
        if ('@' in authority) return AddressResult.Rejected("Remove the user name from the address. You can sign in after opening it")
        val (rawHost, port) = splitPort(authority) ?: return AddressResult.Rejected("That port isn't valid")
        val host = normalizeHost(rawHost) ?: return AddressResult.Rejected("That doesn't look like a web address")
        if (found == null && '.' !in host && ':' !in host && port == null && host != "localhost")
            return AddressResult.Rejected("Add the ending, for example $host.com or $host.lan")
        val usedScheme = name ?: "https"
        val shownPort = port?.takeUnless { (usedScheme == "https" && it == 443) || (usedScheme == "http" && it == 80) }
        var tail = rest.substring(cut)
        if (!tail.startsWith("/")) tail = "/$tail"
        val shownHost = if (':' in host) "[$host]" else host
        return AddressResult.Ok("$usedScheme://$shownHost${shownPort?.let { ":$it" }.orEmpty()}$tail", host, found == null)
    }

    private fun splitPort(authority: String): Pair<String, Int?>? {
        if (authority.startsWith("[")) {
            val end = authority.indexOf(']')
            if (end < 0) return null
            val after = authority.substring(end + 1)
            if (after.isEmpty()) return authority.substring(1, end) to null
            if (!after.startsWith(":")) return null
            return authority.substring(1, end) to (validPort(after.drop(1)) ?: return null)
        }
        val colon = authority.lastIndexOf(':')
        if (colon < 0) return authority to null
        return authority.substring(0, colon) to (validPort(authority.substring(colon + 1)) ?: return null)
    }

    private fun validPort(text: String) =
        text.takeIf { it.length in 1..5 && it.all { c -> c in '0'..'9' } }?.toInt()?.takeIf { it in 1..65535 }

    private fun normalizeHost(raw: String): String? {
        val lower = raw.lowercase().trimEnd('.')
        if (lower.isEmpty()) return null
        if (':' in lower) return lower.takeIf { v6Chars.matches(it) && it.count { c -> c == ':' } >= 2 }
        val ascii = runCatching { IDN.toASCII(lower, IDN.ALLOW_UNASSIGNED) }.getOrNull()?.lowercase() ?: return null
        if (ascii.length > 253 || !hostChars.matches(ascii) || ".." in ascii) return null
        // All-numeric names are only valid as a real dotted IPv4 address (rejects 2130706433, 0x7f.1 and friends).
        val last = ascii.substringAfterLast('.')
        if ((last.all(Char::isDigit) || last.startsWith("0x")) && ipv4(ascii) == null) return null
        return ascii
    }

    /** Host of an absolute http(s) URL, or null. */
    fun hostOf(url: String): String? = (parse(url) as? AddressResult.Ok)?.takeUnless { it.schemeGuessed }?.host

    fun originOf(url: String): String? {
        val ok = (parse(url) as? AddressResult.Ok)?.takeUnless { it.schemeGuessed } ?: return null
        return ok.url.substring(0, ok.url.indexOf('/', ok.url.indexOf("://") + 3))
    }

    fun isHttp(url: String) = url.startsWith("http://", ignoreCase = true)

    fun ipv4(host: String): List<Int>? {
        val parts = host.split('.')
        if (parts.size != 4) return null
        return parts.map { p ->
            if (p.isEmpty() || p.length > 3 || !p.all { it in '0'..'9' } || (p.length > 1 && p[0] == '0')) return null
            p.toInt().also { if (it > 255) return null }
        }
    }

    private val privateSuffixes = listOf(".localhost", ".local", ".lan", ".internal", ".home", ".home.arpa")

    /** Home network, loopback, or a mesh VPN range. Plain http is tolerated only here. */
    fun isPrivateHost(host: String): Boolean {
        val h = host.lowercase()
        if (h == "localhost" || privateSuffixes.any { h.endsWith(it) }) return true
        if (':' in h) return h == "::1" || h.startsWith("fc") || h.startsWith("fd") || h.startsWith("fe80:")
        val ip = ipv4(h) ?: return '.' !in h
        val (a, b) = ip
        return a == 10 || a == 127 || (a == 172 && b in 16..31) || (a == 192 && b == 168) ||
            (a == 169 && b == 254) || (a == 100 && b in 64..127)
    }
}
