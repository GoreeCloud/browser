package com.goreecloud.browser.engine

import org.mozilla.geckoview.WebRequestError
import java.security.cert.X509Certificate
import java.text.DateFormat
import java.util.Date

/** Why a page didn't open, in plain words. */
class Problem(val kind: Kind, val title: String, val words: String, val advice: String, val detail: String) {
    enum class Kind { Unsafe, Offline, Lost, Stopped }

    companion object {
        val protection = Problem(Kind.Lost, "Protection isn’t ready", "Browser hasn’t opened this page because its protection rules aren’t ready.", "Try again to get protection ready. Your tabs stay here.", "")
        val stopped = Problem(Kind.Stopped, "This page stopped", "It used too much memory or hit a fault. Nothing else was affected.", "Your place on the page is saved.", "")

        fun of(e: WebRequestError, site: String, online: Boolean): Problem {
            val code = "Error ${e.category}.${e.code}"
            fun unsafe(title: String, words: String, advice: String, detail: String = code) = Problem(Kind.Unsafe, title, words, advice, detail)
            fun lost(title: String, words: String, advice: String) = Problem(Kind.Lost, title, words, advice, code)
            if (!online || e.code == WebRequestError.ERROR_OFFLINE)
                return Problem(Kind.Offline, "No internet right now", "This page will open by itself when you’re back online.", "Your other tabs keep what they already loaded.", code)
            return when (e.code) {
                WebRequestError.ERROR_SECURITY_BAD_CERT, WebRequestError.ERROR_BAD_HSTS_CERT -> certificate(e.certificate, site, code)
                WebRequestError.ERROR_SECURITY_SSL -> unsafe("No safe connection", "$site couldn’t agree on a safe way to connect, so Browser didn’t open it.", "Try again later. Nothing you typed was sent.")
                WebRequestError.ERROR_SAFEBROWSING_PHISHING_URI -> unsafe("This looks like a trap", "$site was reported for pretending to be someone else to get passwords or money.", "Go back. Don’t type anything there.")
                WebRequestError.ERROR_SAFEBROWSING_MALWARE_URI, WebRequestError.ERROR_SAFEBROWSING_HARMFUL_URI, WebRequestError.ERROR_SAFEBROWSING_UNWANTED_URI ->
                    unsafe("This site may harm your phone", "$site was reported for spreading harmful apps.", "Go back.")
                WebRequestError.ERROR_UNKNOWN_HOST -> lost("There’s no site here", "Nothing answers at $site.", "Check the address for a typing mistake.")
                WebRequestError.ERROR_NET_TIMEOUT -> lost("It’s taking too long", "$site didn’t answer in time.", "It may be busy. Try again in a minute.")
                WebRequestError.ERROR_CONNECTION_REFUSED -> lost("Nobody answered", "$site is there, but it refused the connection.", "It may be switched off. Try again later.")
                WebRequestError.ERROR_NET_RESET, WebRequestError.ERROR_NET_INTERRUPT -> lost("The connection broke", "$site stopped in the middle of loading.", "Try again.")
                WebRequestError.ERROR_REDIRECT_LOOP -> lost("Going in circles", "$site keeps sending the page back to itself.", "Clearing this site’s cookies often fixes it.")
                WebRequestError.ERROR_LOCAL_NETWORK_ACCESS_DENIED -> lost("Kept off your home network", "A page tried to reach $site at home, and it wasn’t allowed.", "Open the address yourself if you meant to go there.")
                WebRequestError.ERROR_CONTENT_CRASHED -> stopped
                else -> lost("This page didn’t open", "Something went wrong while opening $site.", "Try again.")
            }
        }

        private fun certificate(c: X509Certificate?, site: String, code: String): Problem {
            val day = DateFormat.getDateInstance(DateFormat.LONG)
            val now = Date()
            val why = when {
                c == null -> "Its certificate couldn’t be checked."
                c.notAfter.before(now) -> "Its certificate ran out on ${day.format(c.notAfter)}."
                c.notBefore.after(now) -> "Its certificate starts on ${day.format(c.notBefore)}. Check your phone’s date too."
                else -> "Its certificate doesn’t match the site, or comes from someone your phone doesn’t trust."
            }
            val detail = if (c == null) code else "$code\nFor: ${c.subjectX500Principal.name}\nFrom: ${c.issuerX500Principal.name}\nGood from ${day.format(c.notBefore)} to ${day.format(c.notAfter)}"
            return Problem(Kind.Unsafe, "This site can’t prove who it is", "$why Someone could be pretending to be $site, so Browser didn’t open it.",
                "If it’s a well-known site, wait a day and try again. Nothing you typed was sent.", detail)
        }
    }
}
