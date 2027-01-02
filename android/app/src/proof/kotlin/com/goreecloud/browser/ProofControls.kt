package com.goreecloud.browser

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Base64
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import com.goreecloud.browser.core.Bookmark
import com.goreecloud.browser.core.DAY
import com.goreecloud.browser.core.Moment
import com.goreecloud.browser.core.Place
import com.goreecloud.browser.core.SavedPage
import com.goreecloud.browser.core.Visit
import com.goreecloud.browser.data.LookChoice
import com.goreecloud.browser.engine.Browser
import com.goreecloud.browser.engine.Download
import com.goreecloud.browser.engine.Tab
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Lets the test scripts drive the proof build over USB. Not in any other build. */
class ProofControls : ContentProvider() {
    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val app = requireNotNull(context)
        app.enforceCallingOrSelfPermission(android.Manifest.permission.DUMP, "Test controls")
        val input = JSONObject(arg?.let { Base64.decode(it, Base64.DEFAULT).decodeToString() } ?: "{}")
        var answer = JSONObject()
        val done = CountDownLatch(1)
        Handler(Looper.getMainLooper()).post {
            answer = runCatching { run(method, input) }.getOrElse { JSONObject().put("error", it.toString()) }
            done.countDown()
        }
        check(done.await(20, TimeUnit.SECONDS)) { "Timed out" }
        return Bundle().apply { putString("b64", Base64.encodeToString(answer.toString().toByteArray(), Base64.NO_WRAP)) }
    }

    private fun run(method: String, input: JSONObject): JSONObject {
        val app = requireNotNull(context)
        if (method == "passkeys") {
            app.startActivity(Intent(app, PasskeyProof::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return JSONObject().put("opened", true)
        }
        if (method == "options") { Options.write(app, input); return JSONObject().put("saved", true) }
        if (method == "widget") return widget(input.getString("name"), input.getBoolean("night"), input.optString("stop"), input.optString("more"))
        val browser = Browser.get(app)
        when (method) {
            "status" -> Unit
            "open" -> {
                browser.open(input.getString("url"), input.optString("space", Options.HOME), input.optBoolean("select", true), input.optBoolean("private"))
                browser.tabs.filter { it.url.isEmpty() }.let(browser::close)
            }
            "retry" -> browser.reload()
            "select" -> browser.select(input.getInt("index"))
            "close" -> browser.close(input.getInt("index"))
            "flush" -> browser.flush()
            "settings" -> browser.settings.run {
                if (input.has("ready")) ready = input.getBoolean("ready")
                if (input.has("tip")) tip = input.getInt("tip")
                if (input.has("widgetNames")) widgetNames = input.getBoolean("widgetNames")
                if (input.has("privateScreenshots")) privateScreenshots = input.getBoolean("privateScreenshots")
                if (input.has("look")) { look = LookChoice.valueOf(input.getString("look")); browser.apply() }
            }
            "sample" -> sample(browser)
            "holdPublication" -> browser.downloads.holdNextProofPublication(input.getString("side"))
            "shield" -> browser.protection.run {
                if (input.optBoolean("holdNextRules")) holdNextProofRules()
                if (input.optBoolean("releaseRules")) releaseProofRules()
                if (input.has("list")) requireNotNull(add(input.getString("list")))
                if (input.has("drop")) lists.filter { !it.inside }.forEach(::remove)
                if (input.has("free")) free(input.getString("free"), keep = true)
                if (input.has("guard")) guard(input.getString("guard"))
                if (input.has("local")) { browser.settings.localSince = if (input.getBoolean("local")) System.currentTimeMillis() else 0L; tell() }
                if (input.has("notices")) { browser.settings.notices = input.getBoolean("notices"); tell() }
                if (input.has("show")) notices(input.getString("show"), show = true)
                if (input.has("on")) { browser.settings.blockTrackers = input.getBoolean("on"); browser.apply(); tell() }
                if (input.optBoolean("refresh")) refresh()
            }
            else -> error("Unknown control")
        }
        return JSONObject()
            .put("version", BuildConfig.VERSION_NAME).put("revision", BuildConfig.REVISION).put("engine", BuildConfig.ENGINE)
            .put("options", browser.options.toString()).put("ready", browser.ready).put("guards", browser.guards)
            .put("uptime", SystemClock.elapsedRealtime() - browser.created).put("opened", browser.opened).put("selected", browser.selected)
            .put("setup", browser.settings.ready).put("tip", browser.settings.tip).put("visits", browser.visits.size).put("moments", browser.moments.size)
            .put("places", JSONArray(browser.places.map { JSONObject().put("title", it.title).put("url", it.url) })).put("glass", browser.settings.glass)
            .put("text", browser.settings.textPercent).put("days", browser.settings.rewindDays).put("bars", browser.barShown).put("turns", browser.barTurns).put("heard", browser.heard)
            .put("shield", browser.protection.run { JSONObject().put("up", up).put("startupFailed", startupFailed).put("startupAttempt", attempt).put("readyConnection", readyConnection).put("free", JSONArray(free.map { it.first })).put("stopped", week().stopped).put("cleaned", week().cleaned).put("kept", week().kept)
                .put("lists", JSONArray(lists.map { l -> JSONObject().put("id", l.id).put("on", on(l)).put("count", states[l.id]?.count ?: -1).put("checked", states[l.id]?.checked ?: -1L).put("problem", states[l.id]?.problem ?: "") })) })
            .put("bookmarks", browser.bookmarks.size).put("downloads", JSONArray(browser.downloads.list.map { JSONObject().put("name", it.name).put("state", it.state.name).put("done", it.done).put("total", it.total) }))
            .put("publicationHeld", browser.downloads.proofHeld)
            .put("tabs", JSONArray(browser.tabs.map {
                JSONObject().put("space", it.space).put("url", it.url).put("title", it.title).put("live", it.session != null)
                    .put("placed", it.placed).put("loading", it.loading).put("secure", it.secure).put("private", it.private)
                    .put("problem", it.problem?.let { p -> "${p.title} ${p.detail}" } ?: "").put("history", it.live?.size ?: 0).put("form", it.form)
                    .put("blocked", it.blocked.size).put("group", browser.groups.find { g -> g.id == it.group }?.name ?: "").put("pictured", it.thumb != null)
            }))
    }

    /** The same made-up pages as the approved drawings, so the two can be compared. */
    private fun sample(browser: Browser) {
        val now = System.currentTimeMillis()
        val pages = listOf(
            SavedPage("s1", "Twelve books for a long winter", "https://longwinter.example/books"), SavedPage("s2", "Overnight bread, slow method", "https://bread.example/overnight"),
            SavedPage("s3", "Winter bird count, how to join", "https://birdcount.example/join", form = true), SavedPage("s4", "Bus 14 times", "https://citybus.example/14"),
            SavedPage("s5", "Trail map, Cedar Loop", "https://cedartrails.example/loop"), SavedPage("s6", "Low winter sun, camera settings", "https://slowlight.example/sun"),
        )
        browser.tabs.clear()
        pages.forEach { p -> browser.tabs.add(Tab(p.tab, false).apply { url = p.url; title = p.title; form = p.form }) }
        browser.selected = 0
        browser.groups.clear()
        browser.group(browser.tabs.filter { it.id == "s5" || it.id == "s6" }, "Winter trip", 0)
        fun ago(minutes: Int) = now - minutes * 1_000L
        browser.visits = listOf(Visit(ago(1), pages[0].title, pages[0].url), Visit(ago(20), pages[4].title, pages[4].url), Visit(ago(40), pages[1].title, pages[1].url), Visit(ago(60), pages[3].title, pages[3].url))
        browser.moments = listOf(
            Moment(ago(1), false, "s1", pages), Moment(ago(3), true, "s7", listOf(SavedPage("s7", "Low winter sun", "https://slowlight.example/low"))), Moment(ago(9), false, "s3", pages.drop(1)), Moment(ago(20), false, "s2", pages.drop(2) + pages[1]), Moment(ago(40), true, "s4", pages.take(3)),
        ) + (1..6).map { Moment(now - DAY - it * 60_000L, false, "s2", pages) }
        val today = browser.protection.today()
        browser.protection.tally = com.goreecloud.browser.core.Tally(listOf(450, 620, 540, 910, 700, 760, 832).mapIndexed { i, n -> (today - 6 + i) to com.goreecloud.browser.core.Tally.Day(n, listOf(4, 6, 3, 9, 5, 7, 3)[i], listOf(18, 22, 15, 30, 21, 19, 18)[i]) }.toMap())
        browser.settings.noticeSites = ""
        browser.settings.freeSites = "citybus.example ${today - 3}"
        browser.keepPlaces(listOf(Place("Harbor Library", "https://harborlibrary.example/"), Place("Overnight bread", "https://bread.example/"), Place("Bus 14 times", "https://citybus.example/"), Place("Winter bird count", "https://birdcount.example/")))
        browser.bookmarks.clear()
        fun mark(title: String, url: String, folder: String = "") = browser.bookmarks.add(Bookmark("b${browser.bookmarks.size}", title, url, folder, now))
        repeat(14) { mark("Recipe ${it + 1}", "https://bread.example/$it", "Recipes") }
        repeat(9) { mark("Family ${it + 1}", "https://family.example/$it", "Family") }
        mark("Winter bird count", "https://birdcount.example/"); mark("Bus 14 times", "https://citybus.example/14"); mark("Cedar Loop", "https://cedartrails.example/loop")
        browser.downloads.list.clear()
        fun file(name: String, at: Download.Is, got: Long, all: Long) = browser.downloads.list.add(Download(name, name, "https://cedartrails.example/$name", null, false, now).apply { state = at; done = got; total = all; if (at == Download.Is.Running) perSecond = got / 20 })
        file("Cedar Loop trail map.pdf", Download.Is.Running, 6_200_000, 10_000_000); file("Winter reading list.pdf", Download.Is.Done, 2_000_000, 2_000_000)
        file("Bird count form.docx", Download.Is.Stopped, 4_000_000, 9_000_000); file("free-player.apk", Download.Is.Done, 31_000_000, 31_000_000)
    }

    /** Draws a widget the way the home screen would, by day or by night. */
    private fun widget(name: String, night: Boolean, stop: String, more: String): JSONObject {
        val app = requireNotNull(context)
        val look = Configuration(app.resources.configuration).apply { uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO }
        val place = app.createConfigurationContext(look).apply { setTheme(android.R.style.Theme_DeviceDefault) }
        val density = app.resources.displayMetrics.density
        val view = LayoutInflater.from(place).inflate(if (name == "search") R.layout.widget_search else R.layout.widget_trail, null)
        if (stop.isNotEmpty()) { view.findViewById<TextView>(R.id.stop).text = stop; view.findViewById<TextView>(R.id.more).text = more }
        val width = (358 * density).toInt(); val height = ((if (name == "search") 72 else 196) * density).toInt()
        view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, width, height)
        val picture = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(picture))
        return JSONObject().put("png", Base64.encodeToString(ByteArrayOutputStream().also { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray(), Base64.NO_WRAP))
    }

    override fun query(uri: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?) = null
    override fun getType(uri: Uri) = null
    override fun insert(uri: Uri, values: ContentValues?) = null
    override fun delete(uri: Uri, s: String?, a: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, s: String?, a: Array<String>?) = 0
}
