package com.goreecloud.browser.engine

import android.net.ConnectivityManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.goreecloud.browser.core.Address
import com.goreecloud.browser.core.BlockList
import com.goreecloud.browser.core.BlockLists
import com.goreecloud.browser.core.DAY
import com.goreecloud.browser.core.Pages
import com.goreecloud.browser.core.Tally
import com.goreecloud.browser.core.objects
import org.json.JSONArray
import org.json.JSONObject
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebExtensionController
import java.time.LocalDate

/**
 * Stops ads and trackers by their address, cleans links, and answers for shared parts of websites. The deciding
 * happens in Browser's own part inside the engine, in assets/extensions/shield. This side holds the choices and
 * the numbers. Main thread only.
 */
class Protection(private val browser: Browser) {
    /** What is known about one list. [checked] is when it was last compared with its maker's, or 0 if never. */
    data class State(val count: Int, val checked: Long, val problem: String)

    val states = mutableStateMapOf<String, State>()
    var tally by mutableStateOf(browser.shelf.text(TALLY)?.let { runCatching { Tally.read(it) }.getOrNull() } ?: Tally())
        internal set
    /** Whether the current connection has acknowledged its rules. */
    var up by mutableStateOf(false)
        private set

    private val settings get() = browser.settings
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private var extension: WebExtension? = null
    private var port: WebExtension.Port? = null
    private var connection = 0L
    /** Process-local proof of a new connection whose rules have been acknowledged. */
    internal var readyConnection = 0L
        private set
    private var starting = true
    private lateinit var acknowledged: () -> Unit
    internal var attempt = 0L
        private set
    private var rulesSent = 0L
    // Proof builds may delay the rules to exercise the real failure path. No bypass or enable control.
    private var proofHoldRules = browser.options.holdShield
    internal fun holdNextProofRules() {
        check(com.goreecloud.browser.BuildConfig.PROOF_CONTROLS && up)
        proofHoldRules = true
    }
    internal fun releaseProofRules() {
        check(com.goreecloud.browser.BuildConfig.PROOF_CONTROLS)
        if (!proofHoldRules) return
        proofHoldRules = false
        if (!starting) tell()
    }
    var startupFailed by mutableStateOf(false)
        private set
    private val deadline = Runnable { if (starting) { startupFailed = true; mark("not ready") } }
    // The engine starts this part only once it has a window. On Home there is none, so nothing is late yet.
    private var awaited = false
    /** A page is waiting from here on, and only now does a missing answer mean that something is wrong. */
    internal fun await() {
        if (!starting || awaited) return
        awaited = true
        main.postDelayed(deadline, PATIENCE)
    }
    /** Sites from private tabs are left out for now only, and never written down. */
    private val passing = HashSet<String>()

    /** Only acknowledged rules release pending pages. Timeouts and failures leave them pending. */
    fun start(then: () -> Unit) {
        acknowledged = then
        retryStartup()
    }
    fun retryStartup() {
        if (!starting) return
        startupFailed = false
        main.removeCallbacks(deadline)
        if (awaited) main.postDelayed(deadline, PATIENCE)
        val current = ++attempt
        fun failed() { if (current == attempt && starting) startupFailed = true }
        if (port != null) { tell(); return }
        if (extension != null) { again(); return }
        val controller = browser.runtime.webExtensionController
        controller.ensureBuiltIn(PART, PART_ID).accept({ found ->
            if (current == attempt && starting) {
                mark("found")
                if (found == null) failed()
                else if (found.metaData.allowedInPrivateBrowsing) connect(found)
                else controller.setAllowedInPrivateBrowsing(found, true).accept({ allowed ->
                    if (current == attempt && starting) {
                        if (allowed?.metaData?.allowedInPrivateBrowsing == true) connect(allowed) else failed()
                    }
                }, { failed() })
            }
        }, { failed() })
    }
    private fun go() {
        main.removeCallbacks(deadline)
        startupFailed = false
        starting = false
        acknowledged()
    }
    private fun mark(what: String) { if (com.goreecloud.browser.BuildConfig.DEBUG || starting) android.util.Log.i("Browser", "Protection $what after ${android.os.SystemClock.elapsedRealtime() - browser.created} ms") }

    private fun revoke() {
        up = false
        browser.downloads.connectionLost()
    }

    private fun connect(found: WebExtension) {
        extension = found
        found.setMessageDelegate(object : WebExtension.MessageDelegate {
            override fun onConnect(port: WebExtension.Port) {
                this@Protection.port = port; connection++; revoke(); mark("connected")
                port.setDelegate(object : WebExtension.PortDelegate {
                    override fun onPortMessage(message: Any, port: WebExtension.Port) {
                        if (this@Protection.port === port) (message as? JSONObject)?.let(::heard)
                    }
                    override fun onDisconnect(port: WebExtension.Port) { if (this@Protection.port === port) { this@Protection.port = null; revoke(); main.postDelayed(::again, 1_000) } }
                })
                tell()
            }
        }, "shield")
    }
    /** The phone may end the engine's extension process to win back memory. It is started again at once. */
    private fun again() {
        val part = extension ?: return
        if (port != null) return
        val c = browser.runtime.webExtensionController
        c.enableExtensionProcessSpawning()
        c.disable(part, WebExtensionController.EnableSource.APP).accept({ c.enable(part, WebExtensionController.EnableSource.APP).accept({ it?.let(::connect) }, { }) }, { })
    }

    // ---- Choices

    val lists: List<BlockList> get() = BlockLists.inside + BlockLists.own(settings.ownLists.lines())
    fun on(list: BlockList) = list.id !in settings.listsOff.split(',')
    fun flip(list: BlockList, on: Boolean) {
        val off = settings.listsOff.split(',').filter { it.isNotEmpty() && it != list.id }
        settings.listsOff = (if (on) off else off + list.id).joinToString(","); tell()
        if (on) refresh()
    }
    /** Adds someone's own list and fetches it. Null when the address can't be one. */
    fun add(address: String): BlockList? {
        val list = BlockLists.own(address) ?: return null
        if (lists.none { it.id == list.id }) { settings.ownLists = (settings.ownLists.lines().filter(String::isNotBlank) + list.url).joinToString("\n"); tell() }
        send(JSONObject().put("type", "refresh").put("now", list.id))
        return list
    }
    fun remove(list: BlockList) { settings.ownLists = settings.ownLists.lines().filter { BlockLists.own(it)?.id != list.id }.joinToString("\n"); states.remove(list.id); tell() }

    /** Sites where protection is off, and the day someone chose that. */
    val free: List<Pair<String, Long>> get() = dated(settings.freeSites)
    private fun dated(text: String) = text.lines().mapNotNull { l -> l.split(' ').takeIf { it.size == 2 }?.let { (site, day) -> day.toLongOrNull()?.let { site to it } } }
    fun isFree(url: String) = Pages.site(url).let { site -> site in passing || free.any { it.first == site } }
    fun free(url: String, keep: Boolean) {
        val site = Pages.site(url)
        if (Address.hostOf(url) == null || isFree(url)) return
        if (keep) settings.freeSites = (free + (site to today())).joinToString("\n") { "${it.first} ${it.second}" } else passing.add(site)
        changed(site)
    }
    fun guard(site: String) { passing.remove(site); settings.freeSites = free.filter { it.first != site }.joinToString("\n") { "${it.first} ${it.second}" }; changed(site) }
    private fun changed(site: String) {
        tell()
        browser.tabs.filter { it.session != null && Pages.site(it.url) == site }.forEach { mind(it); it.blocked.clear(); if (browser.ready && it.placed) it.session?.reload() }
    }
    /** Sites that show their cookie notices and pop-ups, because someone asked for them there. */
    val noticing: List<Pair<String, Long>> get() = dated(settings.noticeSites)
    fun notices(url: String, show: Boolean) {
        val site = Pages.site(url)
        if (show && Address.hostOf(url) == null) return
        val rest = noticing.filter { it.first != site }
        settings.noticeSites = (if (show) rest + (site to today()) else rest).joinToString("\n") { "${it.first} ${it.second}" }
        changed(site)
    }
    /** The engine's own tracker lists follow the same choice for the site a tab is on. */
    fun mind(tab: Tab, url: String = tab.url) { tab.session?.settings?.useTrackingProtection = !isFree(url) }

    /** Tells the part inside the engine what someone chose. */
    fun tell() {
        if (proofHoldRules) return
        send(JSONObject().put("type", "rules").put("generation", ++rulesSent).put("on", settings.blockTrackers)
            .put("lists", JSONArray(lists.map { JSONObject().put("id", it.id).put("url", it.url).put("on", on(it)).put("inside", it.inside) }))
            .put("off", JSONArray(free.map { it.first } + passing)).put("clean", settings.cleanOpen).put("skip", settings.skipBetween)
            .put("notices", JSONObject().put("hide", settings.notices).put("refuse", settings.noticesNo).put("others", settings.nags).put("off", JSONArray(noticing.map { it.first })))
            .put("local", settings.localSince > 0).put("strict", settings.localStrict))
    }
    private fun send(message: JSONObject) { runCatching { port?.postMessage(message) } }

    /** Compares the lists with their makers' once a day. On a connection that costs money it waits up to four days. */
    fun refresh() {
        if (!settings.blockTrackers || !settings.ready) return
        val net = browser.context.getSystemService(ConnectivityManager::class.java)
        val oldest = lists.filter(::on).minOfOrNull { states[it.id]?.checked ?: 0L } ?: return
        if (net?.isActiveNetworkMetered == true && oldest > 0 && System.currentTimeMillis() - oldest < 4 * DAY) return
        send(JSONObject().put("type", "refresh"))
    }

    // ---- Numbers

    fun today() = LocalDate.now().toEpochDay()
    fun week() = tally.sum(today())
    internal fun count(more: Tally.Day) { tally = tally.add(today(), more); main.removeCallbacks(save); main.postDelayed(save, 2_000) }
    private val save = Runnable { val now = tally; browser.shelf.write(TALLY) { now.write().toByteArray() } }

    /** Adds a stopped address to what a tab shows, once for each address. */
    fun stopped(tab: Tab, site: String) { if (site !in tab.blocked && tab.blocked.size < 200) tab.blocked.add(site) }

    private fun heard(message: JSONObject) {
        when (message.optString("type")) {
            "ready" -> if (message.optLong("generation", -1L) == rulesSent) {
                readyConnection = connection; up = true; mark("ready"); go(); refresh()
            }
            "lists" -> message.getJSONArray("lists").objects().forEach { states[it.getString("id")] = State(it.getInt("count"), it.getLong("checked"), it.optString("problem")) }
            "counted" -> count(Tally.Day(cleaned = message.optInt("clean"), kept = message.optInt("kept")))
            "stopped" -> {
                val hosts = message.getJSONObject("hosts"); val private = message.optBoolean("private"); val page = message.optString("page")
                val on = browser.tabs.filter { it.private == private && it.session != null && Address.hostOf(it.url) == page }
                // The same site in two tabs: the one someone is looking at, or the one still loading.
                val tab = on.find { it === browser.current } ?: on.find { it.loading } ?: on.firstOrNull()
                if (tab != null) hosts.keys().forEach { stopped(tab, it) }
                if (!private) count(Tally.Day(stopped = hosts.keys().asSequence().sumOf { hosts.optInt(it) }))
            }
        }
    }

    companion object {
        const val PATIENCE = 12_000L
        private const val PART = "resource://android/assets/extensions/shield/"
        private const val PART_ID = "shield@browser.goreecloud.com"
        private const val TALLY = "tally"
    }
}
