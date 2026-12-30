package com.goreecloud.browser

import com.goreecloud.browser.core.*
import org.junit.Assert.*
import org.junit.Test
import java.util.TimeZone

class CoreTest {
    @Test fun `normal builds cannot activate proof-only shield fault injection`() {
        assertFalse(BuildConfig.PROOF_CONTROLS)
        assertFalse(Options(org.json.JSONObject().put("holdShield", true)).holdShield)
        assertFalse(Options(org.json.JSONObject()).holdShield)
    }

    @Test fun `links are cleaned the same way here and inside the engine`() {
        val cases = org.json.JSONObject(java.io.File("../tests/link_cases.json").readText())
        fun each(name: String, change: (String) -> String) = cases.getJSONArray(name).let { all -> for (i in 0 until all.length()) assertEquals(all.getJSONArray(i).getString(1), change(all.getJSONArray(i).getString(0))) }
        each("clean", CleanLinks::clean); each("direct", CleanLinks::direct)
    }

    @Test fun `the tally keeps seven days of numbers and nothing else`() {
        var t = Tally()
        for (day in 100L..110L) t = t.add(day, Tally.Day(stopped = 1, cleaned = 2))
        t = t.add(110, Tally.Day(stopped = 4, kept = 5))
        assertEquals(7, t.days.size); assertEquals(listOf(1, 1, 1, 1, 1, 1, 5), t.week(110).map { it.stopped })
        assertEquals(Tally.Day(11, 14, 5), t.sum(110)); assertEquals(t, Tally.read(t.write()))
        assertEquals(Tally(), Tally.read("""{"x":"1 2 3","5":"broken"}"""))
        assertEquals(0, t.sum(200).stopped)
    }

    @Test fun `someone's own list needs a safe address`() {
        assertEquals("lists.example", BlockLists.own("www.lists.example/ads.txt")!!.name); assertEquals("https://www.lists.example/ads.txt", BlockLists.own("www.lists.example/ads.txt")!!.url)
        assertNull(BlockLists.own("http://lists.example/ads.txt")); assertNotNull(BlockLists.own("http://nas.lan/ads.txt"))
        assertNull(BlockLists.own("javascript:1")); assertNull(BlockLists.own(""))
        assertEquals(1, BlockLists.own(listOf("a.example/x", "", "https://a.example/x", "file:///x")).size)
    }

    @Test fun `an address opens, anything else is searched`() {
        assertEquals(Typed.Page("https://example.com/"), Typed.read(" example.com "))
        assertEquals(Typed.Page("http://nas.lan:8080/"), Typed.read("nas.lan:8080"))
        assertEquals(Typed.Page("https://nas.lan/"), Typed.read("https://nas.lan"))
        for (words in listOf("winter birds", "word", "javascript:alert(1)", "file:///sdcard/a", "about:config", "3.14", "intent://a.b/#Intent;end"))
            assertEquals(Typed.Search(words), Typed.read(words))
        assertNull(Typed.read("  "))
    }

    @Test fun `pages may only open web addresses`() {
        assertTrue(Pages.allowed("HTTPS://example.com/")); assertTrue(Pages.allowed("about:blank"))
        for (bad in listOf("about:config", "file:///a", "moz-extension://a/b", "resource://android/a", "javascript:1", "intent:a", "content://a"))
            assertFalse(bad, Pages.allowed(bad))
    }

    @Test fun `Your own GoreeCloud Search is the default, and Startpage searches when there is no server`() {
        assertEquals("startpage", Engines.current(null, "").id)
        assertEquals("brave", Engines.outside[1].id)
        assertEquals("https://search.example/search?q=a+b", Engines.current(null, "search.example/x").url("a b"))
        assertEquals("startpage", Engines.current(null, "http://search.example").id)
        assertEquals("startpage", Engines.current(Engines.OWN, "").id)
        assertEquals(Engines.OWN, Engines.current(Engines.OWN, "https://search.example").id)
        assertEquals("brave", Engines.current("brave", "https://search.example").id)
        assertNull(Engines.own("http://search.example")); assertNotNull(Engines.own("http://192.168.1.5:9000"))
        assertEquals("https://www.startpage.com/sp/search?query=a%26b", Engines.outside[0].url("a&b"))
        assertEquals(listOf("x", "y"), Engines.readSuggestions("""["q",["x","y"]]"""))
        assertEquals(emptyList<String>(), Engines.readSuggestions("<html>"))
    }

    private fun page(tab: String, url: String, state: String? = null) = SavedPage(tab, tab, url, state)

    @Test fun `rewind keeps one moment for each place`() {
        var list = Moments.visited(emptyList(), 1000, "a", listOf(page("a", "https://1")))
        list = Moments.visited(list, 2000, "a", listOf(page("a", "https://1", "s1")))
        assertEquals(1, list.size); assertEquals(1000, list[0].at); assertEquals("s1", list[0].page.state)
        list = Moments.visited(list, 3000, "a", listOf(page("a", "https://2")))
        assertEquals(2, list.size)
        assertEquals(list, Moments.visited(list, 4000, "gone", listOf(page("a", "https://2"))))
    }

    @Test fun `tabs closed together come back together`() {
        var list = Moments.closed(emptyList(), 1000, listOf(page("a", "https://1", "s")))
        list = Moments.closed(list, 4000, listOf(page("b", "https://2")))
        assertEquals(1, list.size); assertEquals(2, list[0].pages.size)
        list = Moments.closed(list, 40_000, listOf(page("c", "https://3")))
        assertEquals(2, list.size)
        assertEquals(setOf("s"), Moments.states(list))
        assertEquals(list, Moments.read(Moments.write(list)))
        assertEquals(1, Moments.keep(list, DAY + 5000, 1).size)
    }

    @Test fun `the trail starts again at midnight`() {
        val zone = TimeZone.getTimeZone("America/Chicago")
        val night = 1_798_264_800_000L // 2026-12-26 00:00 in Chicago
        val list = listOf(Visit(night + 1000, "b", "https://b"), Visit(night - 1000, "a", "https://a"))
        assertEquals(listOf("b"), Trail.today(list, night + 5000, zone).map { it.title })
        assertEquals(list, Trail.read(Trail.write(list)))
    }

    @Test fun `bookmarks from another browser are read, and only web addresses`() {
        val html = """<DL><p><DT><H3 ADD_DATE="1">Recipes &amp; more</H3><DL><p><DT><A HREF="https://bread.example/?a=1&amp;b=2" X="y">Slow <b>bread</b></A>
            <DT><A HREF="javascript:alert(1)">bad</A></DL><p><DT><A HREF="http://loose.example/"></A></DL>"""
        var n = 0
        val found = Bookmarks.import(html, { "${n++}" }, 5)
        assertEquals(listOf("https://bread.example/?a=1&b=2", "http://loose.example/"), found.map { it.url })
        assertEquals(listOf("Recipes & more", ""), found.map { it.folder })
        assertEquals(listOf("Slow bread", "loose.example"), found.map { it.title })
        n = 0
        assertEquals(found.map { it.url to it.folder }.toSet(), Bookmarks.import(Bookmarks.export(found), { "${n++}" }, 5).map { it.url to it.folder }.toSet())
        assertEquals(found, Bookmarks.read(Bookmarks.write(found)))
    }

    @Test fun `the signpost holds six places, each once, and only web addresses`() {
        val all = (1..9).fold(emptyList<Place>()) { list, i -> Places.add(list, Place("$i", "https://site$i.example/")) }
        assertEquals(6, all.size)
        assertEquals(listOf("2", "3", "4", "5", "6", "Again"), Places.add(all, Place("Again", "https://site1.example/")).map { it.title })
        assertEquals(all, Places.add(all, Place("Bad", "javascript:alert(1)")))
        assertEquals(all, Places.read(Places.write(all)))
        assertEquals(emptyList<Place>(), Places.read("""[{"title":"File","url":"file:///etc/hosts"}]"""))
    }

    @Test fun `a place gets a readable name, and the sites opened most come first`() {
        assertEquals("Library", Places.name("https://www.library.example/a"))
        assertEquals("Bbc", Places.name("https://bbc.com/"))
        val visits = listOf(Visit(9, "One", "https://rare.example/1"), Visit(8, "A", "https://often.example/a"), Visit(7, "B", "https://often.example/b"))
        val ideas = Places.ideas(listOf(Place("Mark", "https://mark.example/")), listOf(Bookmark("1", "Mark", "https://mark.example/"), Bookmark("2", "Two", "https://two.example/x")), visits)
        assertEquals(listOf("https://often.example/", "https://rare.example/", "https://two.example/x"), ideas.map { it.url })
    }

    @Test fun `download names are safe`() {
        fun name(d: String?, u: String = "https://a.example/x/file.pdf?y=1", m: String? = null) = FileNames.from(d, u, m)
        assertEquals("file.pdf", name(null))
        assertEquals("a b.pdf", name("attachment; filename=\"a b.pdf\""))
        assertEquals("naïve.txt", name("attachment; filename=\"x\"; filename*=UTF-8''na%C3%AFve.txt"))
        assertEquals("passwd", name("attachment; filename=\"../../etc/passwd\""))
        assertEquals("bashrc", name("attachment; filename=\".bashrc\""))
        assertEquals("photogpj.exe", name("attachment; filename=\"photo\u202Egpj.exe\""))
        assertEquals("download.pdf", name(null, "https://a.example/", "application/pdf"))
        assertEquals("download", name(null, "blob:https://a.example/1"))
        assertTrue(name("attachment; filename=\"${"a".repeat(400)}.pdf\"").run { length <= 121 && endsWith(".pdf") })
        assertTrue(FileNames.isRisky("Free Player.APK")); assertFalse(FileNames.isRisky("map.pdf"))
        assertEquals("2 MB", FileNames.size(2_000_000))
    }
}
