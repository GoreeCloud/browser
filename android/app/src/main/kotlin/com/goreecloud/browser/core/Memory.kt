package com.goreecloud.browser.core

import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.TimeZone

/** A page as it was. [state] names the saved copy of its history, position and typed text. */
data class SavedPage(val tab: String, val title: String, val url: String, val state: String? = null, val form: Boolean = false)

/** One point to go back to. */
data class Moment(val at: Long, val closed: Boolean, val main: String, val pages: List<SavedPage>) {
    val page get() = pages.find { it.tab == main } ?: pages.first()
}

/** Rewind's list, newest first. */
object Moments {
    const val MOST = 400
    private const val TOGETHER = 6_000L

    /** Notes where someone is. Staying on the same address updates the newest moment instead of adding one. */
    fun visited(list: List<Moment>, now: Long, main: String, pages: List<SavedPage>): List<Moment> {
        if (pages.none { it.tab == main }) return list
        val next = Moment(now, false, main, pages)
        val top = list.firstOrNull()
        val same = top != null && !top.closed && top.main == main && top.page.url == next.page.url
        return (if (same) listOf(next.copy(at = top.at)) + list.drop(1) else listOf(next) + list).take(MOST)
    }

    /** Tabs closed one after another become one moment, so they come back together. */
    fun closed(list: List<Moment>, now: Long, pages: List<SavedPage>): List<Moment> {
        if (pages.isEmpty()) return list
        val top = list.firstOrNull()
        return if (top != null && top.closed && now - top.at < TOGETHER)
            listOf(top.copy(at = now, pages = top.pages + pages)) + list.drop(1)
        else (listOf(Moment(now, true, pages.first().tab, pages)) + list).take(MOST)
    }

    fun keep(list: List<Moment>, now: Long, days: Int) = list.filter { now - it.at < days * DAY && it.at <= now + DAY }
    fun states(list: List<Moment>) = list.flatMapTo(HashSet()) { m -> m.pages.mapNotNull { it.state } }

    fun write(list: List<Moment>) = JSONArray(list.map { m ->
        JSONObject().put("at", m.at).put("closed", m.closed).put("main", m.main).put("pages", JSONArray(m.pages.map { p ->
            JSONObject().put("tab", p.tab).put("title", p.title).put("url", p.url).put("state", p.state).put("form", p.form)
        }))
    }).toString()

    fun read(text: String): List<Moment> = JSONArray(text).objects().mapNotNull { m ->
        val pages = m.getJSONArray("pages").objects().map {
            SavedPage(it.getString("tab"), it.optString("title"), it.getString("url"), it.optString("state").ifEmpty { null }, it.optBoolean("form"))
        }
        if (pages.isEmpty()) null else Moment(m.getLong("at"), m.optBoolean("closed"), m.getString("main"), pages)
    }
}

data class Visit(val at: Long, val title: String, val url: String)

/** Today's trail. It starts again every night at midnight. */
object Trail {
    const val STOPS = 4

    fun visited(list: List<Visit>, visit: Visit) = (listOf(visit) + list.filterNot { it.url == visit.url && sameDay(it.at, visit.at) }).take(3000)
    fun today(list: List<Visit>, now: Long, zone: TimeZone = TimeZone.getDefault()) = list.filter { sameDay(it.at, now, zone) }

    fun sameDay(a: Long, b: Long, zone: TimeZone = TimeZone.getDefault()): Boolean = day(a, zone) == day(b, zone)
    private fun day(at: Long, zone: TimeZone) = Calendar.getInstance(zone).run { timeInMillis = at; get(Calendar.YEAR) * 1000 + get(Calendar.DAY_OF_YEAR) }

    fun write(list: List<Visit>) = JSONArray(list.map { JSONObject().put("at", it.at).put("title", it.title).put("url", it.url) }).toString()
    fun read(text: String) = JSONArray(text).objects().map { Visit(it.getLong("at"), it.optString("title"), it.getString("url")) }
}

/** A place on the signpost of New Tab. */
data class Place(val title: String, val url: String)

object Places {
    const val MOST = 6

    fun write(list: List<Place>) = JSONArray(list.map { JSONObject().put("title", it.title).put("url", it.url) }).toString()
    fun read(text: String) = JSONArray(text).objects().map { Place(it.optString("title"), it.getString("url")) }.filter { Pages.isWeb(it.url) }.take(MOST)

    /** The same address takes one arm only. */
    fun add(list: List<Place>, place: Place) = if (!Pages.isWeb(place.url)) list else (list.filterNot { it.url == place.url } + place).take(MOST)

    /** A readable name for an address that has none yet: "library.example" becomes "Library". */
    fun name(url: String): String {
        val parts = Pages.site(url).removePrefix("m.").split('.')
        val core = if (parts.size > 1 && parts.any { p -> p.any(Char::isLetter) }) parts.dropLast(1).lastOrNull { it.length > 3 } ?: parts.first() else parts.joinToString(".")
        return core.replaceFirstChar(Char::uppercase)
    }

    /** What someone may want there: the sites they open most, then their newest bookmarks. */
    fun ideas(have: List<Place>, bookmarks: List<Bookmark>, visits: List<Visit>): List<Place> {
        val often = visits.mapNotNull { v -> Address.originOf(v.url)?.let { it to v } }.groupBy({ it.first }, { it.second }).entries
            .sortedWith(compareByDescending<Map.Entry<String, List<Visit>>> { it.value.size }.thenByDescending { it.value.maxOf(Visit::at) }).take(4)
            .map { (origin, _) -> Place(name(origin), "$origin/") }
        return (often + bookmarks.map { Place(it.title, it.url) }).distinctBy { it.url }.filter { p -> have.none { it.url == p.url } }.take(6)
    }
}

data class Bookmark(val id: String, val title: String, val url: String, val folder: String = "", val at: Long = 0)

object Bookmarks {
    fun write(list: List<Bookmark>) = JSONArray(list.map {
        JSONObject().put("id", it.id).put("title", it.title).put("url", it.url).put("folder", it.folder).put("at", it.at)
    }).toString()

    fun read(text: String) = JSONArray(text).objects().map {
        Bookmark(it.getString("id"), it.optString("title"), it.getString("url"), it.optString("folder"), it.optLong("at"))
    }

    private val token = Regex("""<h3[^>]*>(.*?)</h3>|<a\s[^>]*?href="([^"]*)"[^>]*>(.*?)</a>|</dl>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

    /** Reads the bookmarks file that Firefox, Chrome and others export. Only web addresses are taken. */
    fun import(html: String, id: () -> String, now: Long): List<Bookmark> {
        val folders = ArrayDeque<String>()
        val found = ArrayList<Bookmark>()
        for (m in token.findAll(html)) when {
            m.groups[1] != null -> folders.addLast(plain(m.groupValues[1]))
            m.groups[2] != null -> {
                val url = plain(m.groupValues[2])
                if (Pages.isWeb(url) && Address.hostOf(url) != null)
                    found += Bookmark(id(), plain(m.groupValues[3]).ifEmpty { Pages.site(url) }.take(300), url, folders.lastOrNull().orEmpty().take(80), now)
            }
            else -> folders.removeLastOrNull()
        }
        return found.take(20_000)
    }

    fun export(list: List<Bookmark>) = buildString {
        append("<!DOCTYPE NETSCAPE-Bookmark-file-1>\n<META HTTP-EQUIV=\"Content-Type\" CONTENT=\"text/html; charset=UTF-8\">\n<TITLE>Bookmarks</TITLE>\n<H1>Bookmarks</H1>\n<DL><p>\n")
        for ((folder, items) in list.groupBy { it.folder }) {
            if (folder.isNotEmpty()) append("<DT><H3>").append(safe(folder)).append("</H3>\n<DL><p>\n")
            for (b in items) append("<DT><A HREF=\"").append(safe(b.url)).append("\">").append(safe(b.title)).append("</A>\n")
            if (folder.isNotEmpty()) append("</DL><p>\n")
        }
        append("</DL><p>\n")
    }

    private fun plain(html: String) = html.replace(Regex("<[^>]*>"), "").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
        .replace("&#39;", "'").replace("&amp;", "&").trim()
    private fun safe(text: String) = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
}

const val DAY = 86_400_000L
fun JSONArray.objects() = (0 until length()).map(::getJSONObject)
