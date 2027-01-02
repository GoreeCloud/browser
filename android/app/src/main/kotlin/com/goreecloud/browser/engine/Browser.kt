package com.goreecloud.browser.engine

import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.goreecloud.browser.Options
import com.goreecloud.browser.core.*
import com.goreecloud.browser.data.CookieChoice
import com.goreecloud.browser.data.LookChoice
import com.goreecloud.browser.data.Seal
import com.goreecloud.browser.data.Settings
import com.goreecloud.browser.data.Shelf
import org.json.JSONArray
import org.json.JSONObject
import org.mozilla.geckoview.*
import org.mozilla.geckoview.GeckoPreferenceController.PREF_BRANCH_USER
import org.mozilla.geckoview.GeckoPreferenceController.SetGeckoPreference
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.UUID

/** One tab. It outlives its engine session, so a page the phone puts to sleep comes back as it was. */
class Tab(val id: String, val private: Boolean, val space: String = Options.HOME) {
    var url by mutableStateOf("")
    var title by mutableStateOf("")
    var loading by mutableStateOf(false)
    var progress by mutableIntStateOf(0)
    var secure by mutableStateOf(false)
    var problem by mutableStateOf<Problem?>(null)
    var session by mutableStateOf<GeckoSession?>(null)
    var canGoBack by mutableStateOf(false)
    var canGoForward by mutableStateOf(false)
    var desktop by mutableStateOf(false)
    var form by mutableStateOf(false)
    /** The group this tab is in, or null. */
    var group by mutableStateOf<String?>(null)
    var thumb by mutableStateOf<ImageBitmap?>(null)
    val blocked = mutableStateListOf<String>()
    /** Something of the page is on screen. */
    var painted by mutableStateOf(false)
    /** The internet came back and the page is opening again by itself. */
    var returned by mutableStateOf(false)
    var placed = false
    /** Name of the saved copy on the shelf. Always null for a private tab. */
    var state: String? = null
    var live: GeckoSession.SessionState? = null
    val name get() = title.ifEmpty { Pages.site(url) }.ifEmpty { "New tab" }
    val asleep get() = session == null && url.isNotEmpty()
}

/** The browser itself: the engine, the tabs and what is remembered. Main thread only. */
class Browser private constructor(val context: Context) {
    val options = Options.read(context)
    val settings = Settings(context)
    val shelf = Shelf(File(context.noBackupFilesDir, "shelf"), Seal.load(context))
    val tabs = mutableStateListOf<Tab>()
    var selected by mutableIntStateOf(-1)
        internal set
    val current get() = tabs.getOrNull(selected)
    val asks = mutableStateListOf<Ask>()
    val bookmarks = mutableStateListOf<Bookmark>()
    val groups = mutableStateListOf<TabGroup>()
    /** The arms of the signpost on New Tab. */
    val places = mutableStateListOf<Place>()
    var visits by mutableStateOf(emptyList<Visit>())
        internal set
    var moments by mutableStateOf(emptyList<Moment>())
        internal set
    var online by mutableStateOf(true)
        private set
    var host: Host? = null
    /** Raised while a page scrolls, so the bar can step aside. */
    var barShown by mutableStateOf(true)
    /** How far the engine heard the last finger go, in pixels. For tests: it must be as far as the finger really went. */
    var heard = 0
    /** How often the bars left or came back while someone scrolled. For tests: it must not go up and down in one swipe. */
    var barTurns = 0
        private set
    var fullscreen by mutableStateOf(false)
    var onChange: () -> Unit = {}

    val guards = JSONObject()
    val created = SystemClock.elapsedRealtime()
    private val requests = RequestGate { protection.readyConnection.takeIf { protection.up } }
    internal val connection get() = requests.current
    val ready get() = connection != null
    /** How long the first page had to wait for the engine's parts, in milliseconds. */
    var opened = -1L
        private set

    private val main = Handler(Looper.getMainLooper())
    private val waiting = mutableListOf<() -> Unit>()
    private val placing = SpaceBindings<WebExtension.Port> {
        protection.readyConnection.takeIf { protection.up }
    }
    private var bindPage: String? = null
    private val once = context.getSharedPreferences("once", Context.MODE_PRIVATE)
    private var rough = false
    /** Only a Space with a proxy needs the guard. Without one, pages connect the way the phone does. */
    private val guarded = options.spaces.keys().asSequence().any { !options.spaces.isNull(it) }

    val runtime: GeckoRuntime = GeckoRuntime.create(context, GeckoRuntimeSettings.Builder()
        // The page sandbox. Android gives each page process an identity with no permissions at all.
        .isolatedProcessEnabled(true)
        .appZygoteProcessEnabled(options.sharedStart)
        .fissionEnabled(options.isolateSites)
        .extensionsProcessEnabled(true)
        .extensionsWebAPIEnabled(false)
        .aboutConfigEnabled(false)
        .remoteDebuggingEnabled(false)
        .consoleOutput(false)
        .globalPrivacyControlEnabled(true)
        .loginAutofillEnabled(false)
        .lowMemoryDetection(true)
        .contentBlocking(blocking())
        .apply {
            if (options.secureDns.isNotEmpty()) {
                trustedRecursiveResolverMode(GeckoRuntimeSettings.TRR_MODE_ONLY)
                trustedRecursiveResolverUri(options.secureDns)
            } else trustedRecursiveResolverMode(GeckoRuntimeSettings.TRR_MODE_DISABLED)
        }
        .build())
    val downloads: Downloads
    val protection = Protection(this)
    private val storage get() = runtime.storageController

    init {
        if (options.isolation >= 0) runtime.settings.setWebContentIsolationStrategy(options.isolation)
        read()
        downloads = Downloads(this)
        apply()
        forgetOnce()
        watchNetwork()
        quiet()
        protection.start(::releaseStartup)
        if (guarded) guard() else if (once.getBoolean("guarded", false)) unguard() else begin()
        current?.let(::wake)
    }

    // ---- What the person chose

    private fun blocking() = ContentBlocking.Settings.Builder()
        .antiTracking(if (settings.blockTrackers) ContentBlocking.AntiTracking.DEFAULT or ContentBlocking.AntiTracking.CRYPTOMINING or ContentBlocking.AntiTracking.FINGERPRINTING else ContentBlocking.AntiTracking.NONE)
        .enhancedTrackingProtectionLevel(if (settings.blockTrackers) ContentBlocking.EtpLevel.DEFAULT else ContentBlocking.EtpLevel.NONE)
        .cookieBehavior(ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS)
        .build()

    fun apply() {
        runtime.settings.preferredColorScheme = when (settings.look) {
            LookChoice.Phone -> GeckoRuntimeSettings.COLOR_SCHEME_SYSTEM
            LookChoice.Light -> GeckoRuntimeSettings.COLOR_SCHEME_LIGHT
            LookChoice.Dark -> GeckoRuntimeSettings.COLOR_SCHEME_DARK
        }
        runtime.settings.automaticFontSizeAdjustment = false
        runtime.settings.fontSizeFactor = settings.textPercent / 100f
        val now = blocking()
        runtime.settings.contentBlocking.setAntiTracking(now.antiTrackingCategories)
        runtime.settings.contentBlocking.setEnhancedTrackingProtectionLevel(now.enhancedTrackingProtectionLevel)
        expire()
    }

    val engine get() = Engines.current(settings.engine.ifEmpty { null }, settings.searchServer)

    // ---- Tabs

    fun open(address: String = "", space: String = Options.HOME, select: Boolean = true, private: Boolean = false, group: String? = null): Tab {
        require(options.spaces.has(space)) { "No such Space" }
        // One empty tab is enough.
        if (address.isEmpty()) tabs.indexOfFirst { it.url.isEmpty() && it.private == private }.takeIf { it >= 0 }?.let { select(it); return tabs[it] }
        val tab = Tab(UUID.randomUUID().toString(), private, space).also { it.url = address; it.group = group }
        tabs.add(tab)
        if (select) select(tabs.lastIndex) else { wake(tab); changed() }
        return tab
    }

    /** Opens what was typed or tapped in the tab on screen. */
    fun go(address: String) {
        val tab = current ?: return Unit.also { open(address) }
        if (requests.interrupted && tab.url.isNotEmpty()) {
            // Keep the current document and its form intact. Retry only the intended address.
            open(address, tab.space, private = tab.private, group = tab.group)
            return
        }
        tab.problem = null
        barShown = true
        val session = tab.session
        if (session != null && tab.placed) session.loadUri(address)
        else { tab.url = address; tab.title = ""; tab.state = null; tab.live = null; wake(tab); tab.session?.setActive(true) }
        if (tab.url.isEmpty()) tab.url = address
        changed()
    }

    fun typed(text: String) {
        when (val meaning = Typed.read(text)) {
            is Typed.Page -> go(meaning.url)
            is Typed.Search -> go(engine.url(meaning.words))
            null -> Unit
        }
    }

    fun select(index: Int) {
        current?.takeIf { it !== tabs.getOrNull(index) }?.session?.setActive(false)
        selected = index
        barShown = true
        fullscreen = false
        current?.let { wake(it); it.session?.setActive(true) }
        changed()
    }
    fun select(tab: Tab) = select(tabs.indexOf(tab))

    fun close(index: Int) = close(listOf(tabs[index]))

    fun close(gone: List<Tab>) {
        if (gone.isEmpty()) return
        val stay = current?.takeUnless { it in gone }
        val near = tabs.indexOf(gone.first())
        // Private tabs leave no moment to go back to.
        moments = Moments.closed(moments, System.currentTimeMillis(), gone.filter { !it.private && it.url.isNotEmpty() }.map(::page))
        saveMoments()
        for (tab in gone) {
            asks.filter { it.tab === tab }.forEach { asks.remove(it); it.refuse() }
            placing.cancel(tab.id)
            tab.session?.close(); tab.session = null
            if (!tab.private) shelf.remove("t-${tab.id}")
        }
        tabs.removeAll(gone.toSet())
        tidyGroups()
        selected = -1
        if (tabs.isEmpty()) {
            if (settings.cookies == CookieChoice.WhenTabsClose) clearSites()
            changed()
        } else if (stay != null) select(tabs.indexOf(stay)) else select(near.coerceIn(0, tabs.lastIndex))
    }

    // ---- Groups of tabs

    /** Puts tabs together under a name. The name stays on this phone, encrypted like the tabs. */
    fun group(members: List<Tab>, name: String, color: Int) {
        if (members.isEmpty()) return
        val made = TabGroup(UUID.randomUUID().toString(), Groups.name(name, groups), color.coerceIn(Groups.COLORS.indices))
        groups.add(made)
        members.forEach { it.group = made.id }
        tidyGroups(); changed()
    }
    fun rename(id: String, name: String, color: Int) {
        val at = groups.indexOfFirst { it.id == id }
        if (at >= 0) groups[at] = TabGroup(id, Groups.name(name.ifBlank { groups[at].name }, groups), color.coerceIn(Groups.COLORS.indices))
        changed()
    }
    fun ungroup(id: String) { tabs.forEach { if (it.group == id) it.group = null }; tidyGroups(); changed() }
    /** A group without tabs is gone. */
    private fun tidyGroups() { groups.removeAll { g -> tabs.none { it.group == g.id } } }

    fun reload() {
        if (protection.startupFailed) protection.retryStartup()
        if (requests.interrupted) return
        val tab = current ?: return
        if (tab.problem === Problem.protection && !ready) return
        tab.problem = null
        changed()
        tab.session?.takeIf { tab.placed }?.let { if (it.isOpen) it.reload() } ?: wake(tab)
        tab.session?.setActive(true)
    }
    fun back(): Boolean = current?.takeIf { ready && it.placed && it.canGoBack }?.session?.goBack()?.let { true } ?: false
    fun forward() { current?.takeIf { ready && it.placed }?.session?.goForward() }

    fun desktop(on: Boolean) {
        val tab = current ?: return
        tab.desktop = on
        tab.session?.settings?.apply { userAgentMode = agent(on); viewportMode = viewport(on) }
        if (ready && tab.placed) tab.session?.reload()
        changed()
    }
    private fun agent(desktop: Boolean) = if (desktop) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP else GeckoSessionSettings.USER_AGENT_MODE_MOBILE
    private fun viewport(desktop: Boolean) = if (desktop) GeckoSessionSettings.VIEWPORT_MODE_DESKTOP else GeckoSessionSettings.VIEWPORT_MODE_MOBILE

    // Empty, never shown, and gone as soon as protection is ready.
    private var primer: GeckoSession? = null

    /**
     * The engine starts protection only once it has a window. At the first touch Browser gives it an empty one,
     * so protection is usually ready before someone has finished typing an address. It loads nothing.
     */
    fun warm() {
        if (requests.started || primer != null || tabs.any { it.session != null }) return
        primer = GeckoSession(GeckoSessionSettings.Builder().suspendMediaWhenInactive(true).build()).apply { open(runtime) }
    }

    /** Opens a session, tells the engine its Space when that matters, and only then loads the page. */
    private fun wake(tab: Tab) {
        if (tab.session != null || tab.url.isEmpty() || tab.problem === Problem.protection) return
        if (requests.interrupted) {
            tab.problem = Problem.protection
            changed()
            return
        }
        val session = GeckoSession(GeckoSessionSettings.Builder()
            .usePrivateMode(tab.private).contextId(tab.space.takeIf { it != Options.HOME }).suspendMediaWhenInactive(true)
            .userAgentMode(agent(tab.desktop)).viewportMode(viewport(tab.desktop)).useTrackingProtection(!protection.isFree(tab.url)).build())
        listen(tab, session)
        tab.placed = false
        tab.painted = false
        tab.session = session
        session.open(runtime)
        val load = {
            tab.placed = true
            val saved = tab.live ?: tab.state?.let(shelf::text)?.let { runCatching { GeckoSession.SessionState.fromString(it) }.getOrNull() }
            if (saved != null && saved.isNotEmpty()) session.restoreState(saved)
            else session.load(GeckoSession.Loader().uri(tab.url).flags(if (guarded) GeckoSession.LOAD_FLAGS_REPLACE_HISTORY else GeckoSession.LOAD_FLAGS_NONE))
        }
        val place = {
            if (tab.session !== session) Unit
            else if (!guarded) load()
            else {
                val key = placing.request(tab.id) { accepted ->
                    if (tab.session === session) {
                        if (accepted && ready) load()
                        else {
                            tab.session = null
                            tab.loading = false
                            tab.problem = Problem.protection
                            changed()
                            session.close()
                        }
                    }
                }
                session.loadUri("$bindPage#${tab.space}/$key")
            }
        }
        if (ready) place() else { waiting.add(place); protection.await() }
    }

    private fun page(tab: Tab) = SavedPage(tab.id, tab.title, tab.url, tab.state, tab.form)

    // ---- What the engine tells us

    private fun listen(tab: Tab, session: GeckoSession) {
        session.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onLocationChange(session: GeckoSession, url: String?, perms: MutableList<ContentPermission>, hasUserGesture: Boolean) {
                if (!tab.placed || url == null || !Pages.isWeb(url)) return
                if (Pages.site(url) != Pages.site(tab.url)) { forgetOnce(tab.id); tab.blocked.clear() }
                tab.url = url
                changed()
            }
            override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) { tab.canGoBack = canGoBack }
            override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) { tab.canGoForward = canGoForward }

            override fun onLoadRequest(session: GeckoSession, request: GeckoSession.NavigationDelegate.LoadRequest): GeckoResult<AllowOrDeny> {
                if (session !== tab.session || !ready) return GeckoResult.deny()
                val own = !tab.placed && bindPage != null && request.uri.startsWith("$bindPage#")
                if (!tab.placed && !own && request.uri != "about:blank") return GeckoResult.deny()
                if (tab.placed && Pages.isWeb(request.uri)) protection.mind(tab, request.uri)
                if (Pages.allowed(request.uri) || own) return GeckoResult.allow()
                // A link for another app opens there only after a tap, and only the kinds everyone knows.
                if (request.hasUserGesture && request.uri.substringBefore(':').lowercase() in setOf("mailto", "tel", "sms", "geo"))
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(request.uri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                return GeckoResult.deny()
            }

            override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession>? {
                // A new window becomes a tab in the same Space.
                if (ready && session === tab.session && tab.placed && Pages.allowed(uri)) open(uri, tab.space, private = tab.private, group = tab.group)
                return null
            }

            override fun onLoadError(session: GeckoSession, uri: String?, error: WebRequestError): GeckoResult<String>? {
                if (uri != null && Pages.isWeb(uri)) tab.url = uri
                tab.problem = Problem.of(error, Pages.site(uri ?: tab.url), connected())
                tab.loading = false
                tab.returned = false
                return null
            }
        }
        session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) { if (tab.placed) { tab.loading = true; tab.progress = 5; tab.problem = null; if (tab === current) barShown = true } }
            override fun onProgressChange(session: GeckoSession, progress: Int) { tab.progress = progress }
            override fun onPageStop(session: GeckoSession, success: Boolean) { tab.loading = false; if (success && tab.placed) arrived(tab) }
            override fun onSecurityChange(session: GeckoSession, info: GeckoSession.ProgressDelegate.SecurityInformation) { tab.secure = info.isSecure }
            override fun onSessionStateChange(session: GeckoSession, state: GeckoSession.SessionState) {
                if (!tab.placed || state.isEmpty() || !Pages.isWeb(state[state.currentIndex].uri)) return
                tab.live = GeckoSession.SessionState(state)
                if (!tab.private) keep(tab)
            }
        }
        session.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onTitleChange(session: GeckoSession, title: String?) {
                if (!tab.placed) return
                tab.title = title.orEmpty()
                if (!tab.private) visits = visits.map { if (it.url == tab.url && Trail.sameDay(it.at, System.currentTimeMillis())) it.copy(title = tab.name) else it }
                changed()
            }
            override fun onFirstContentfulPaint(session: GeckoSession) { if (tab.placed) tab.painted = true }
            override fun onExternalResponse(session: GeckoSession, response: WebResponse) = downloads.offered(tab, response)
            override fun onFullScreen(session: GeckoSession, fullScreen: Boolean) { if (tab === current) { fullscreen = fullScreen; host?.fullscreen(fullScreen) } }
            override fun onContextMenu(session: GeckoSession, screenX: Int, screenY: Int, element: GeckoSession.ContentDelegate.ContextElement) {
                val link = element.linkUri?.takeIf(Pages::isWeb)
                val image = element.srcUri?.takeIf { element.type == GeckoSession.ContentDelegate.ContextElement.TYPE_IMAGE && Pages.isWeb(it) }
                if (link != null || image != null) ask(Ask.Link(tab, link ?: image!!, element.linkText?.trim().orEmpty(), image))
            }
            override fun onCloseRequest(session: GeckoSession) { if (tabs.size > 1) close(listOf(tab)) }
            override fun onKill(session: GeckoSession) = gone(null)
            override fun onCrash(session: GeckoSession) = gone(Problem.stopped)
            private fun gone(problem: Problem?) {
                if (tab.session !== session) return
                placing.cancel(tab.id)
                asks.filter { it.tab === tab }.forEach { asks.remove(it) }
                session.close()
                tab.session = null; tab.placed = false; tab.loading = false; tab.problem = problem
                // Android took the memory back. The page on screen returns by itself; others wait for a tap.
                if (tab === current && problem == null) { wake(tab); tab.session?.setActive(true) }
            }
        }
        session.contentBlockingDelegate = object : ContentBlocking.Delegate {
            override fun onContentBlocked(session: GeckoSession, event: ContentBlocking.BlockEvent) {
                val site = Pages.site(event.uri)
                if (!event.isBlocking) return
                protection.stopped(tab, site)
                if (!tab.private) protection.count(com.goreecloud.browser.core.Tally.Day(stopped = 1))
            }
        }
        session.scrollDelegate = object : GeckoSession.ScrollDelegate {
            private var last = 0
            /** Where the page last changed direction, and how many times in a row it has moved on since. */
            private var edge = 0
            private var run = 0
            override fun onScrollChanged(session: GeckoSession, scrollX: Int, scrollY: Int) {
                if (tab !== current || scrollY == last) return
                if (run != 0 && (scrollY > last) == (last > edge)) run++ else { edge = last; run = 1 }
                last = scrollY
                val before = barShown
                // A finger moves the page in many small steps. One single jump is the page itself, making use of the
                // room the bars just gave it, and says nothing about what someone wants.
                if (scrollY < 40) barShown = true
                else if (run >= 2 && scrollY - edge > 24) barShown = false
                else if (run >= 2 && scrollY - edge < -24) barShown = true
                if (barShown != before) barTurns++
            }
        }
        session.promptDelegate = Prompts(this, tab)
        session.permissionDelegate = Permissions(this, tab)
    }

    /**
     * A page finished loading: it becomes a stop on the trail and a moment in Rewind. The engine also calls its own
     * error page finished, so this looks again a moment later and leaves out pages that never opened.
     */
    private fun arrived(tab: Tab) {
        val url = tab.url
        main.postDelayed({ if (tab.url == url && tab in tabs) { stop(tab); if (tab === current && tab.problem == null) host?.snap() } }, 500)
    }

    private fun stop(tab: Tab) {
        if (tab.private || !Pages.isWeb(tab.url) || tab.problem != null || tab.loading) return
        val now = System.currentTimeMillis()
        visits = Trail.visited(visits, Visit(now, tab.name, tab.url))
        val list = visits
        shelf.write(VISITS) { Trail.write(list).toByteArray() }
        if (tab === current) note(tab)
        onChange()
    }

    private fun note(tab: Tab) {
        moments = Moments.visited(moments, System.currentTimeMillis(), tab.id, tabs.filter { !it.private && it.url.isNotEmpty() }.map(::page))
        saveMoments()
    }

    /** Saves the page's history, position and typed text. The engine leaves passwords out. */
    private fun keep(tab: Tab) {
        val text = tab.live?.toString() ?: return
        val name = "p-" + MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).take(16).joinToString("") { "%02x".format(it) }
        if (name == tab.state) return
        val before = tab.state
        tab.state = name
        tab.form = "\"formdata\"" in text && Regex("\"formdata\"\\s*:\\s*\\{[^}]*\"(id|xpath)\"").containsMatchIn(text)
        shelf.write(name) { text.toByteArray() }
        if (tab === current && moments.firstOrNull()?.run { !closed && main == tab.id && this.page.url == tab.url } == true) note(tab)
        // Rewind may still point at the earlier copy. If nothing does, it goes.
        if (before != null && tabs.none { it.state == before } && moments.none { m -> m.pages.any { it.state == before } }) shelf.remove(before)
        changed()
    }

    // ---- Rewind

    /** Brings back every tab from a moment that isn't open now, and the page someone was on, just as it was. */
    fun restore(moment: Moment) {
        current?.let { if (!it.private && it.url.isNotEmpty()) note(it) }
        for (p in moment.pages) if (p.tab != moment.main && tabs.none { it.id == p.tab }) tabs.add(back(p, p.tab))
        val open = tabs.find { it.id == moment.main }
        val page = moment.page
        val tab = if (open == null) back(page, page.tab).also(tabs::add)
        else if (open.url == page.url && open.state == page.state) open
        // The tab has moved on since. The old page opens beside it, so nothing is lost by looking back.
        else back(page, UUID.randomUUID().toString()).also(tabs::add)
        select(tab)
    }
    private fun back(p: SavedPage, id: String) = Tab(id, false).apply { url = p.url; title = p.title; state = p.state; form = p.form }

    fun forgetEverything() {
        moments = emptyList(); visits = emptyList()
        shelf.remove(MOMENTS); shelf.remove(VISITS)
        sweep(); onChange()
    }

    private fun expire() {
        val now = System.currentTimeMillis()
        moments = Moments.keep(moments, now, settings.rewindDays)
        visits = visits.filter { now - it.at < settings.rewindDays * DAY }
        saveMoments()
        sweep()
    }

    private fun saveMoments() { val list = moments; shelf.write(MOMENTS) { Moments.write(list).toByteArray() } }

    /** Deletes saved pages that no tab and no moment needs any more. */
    private fun sweep() {
        val needed = Moments.states(moments) + tabs.mapNotNull { it.state }
        shelf.run { shelf.names().filter { it.startsWith("p-") && it !in needed }.forEach { name ->
            main.post { if (name !in Moments.states(moments) && tabs.none { it.state == name }) shelf.remove(name) } } }
    }

    // ---- Bookmarks and sharing

    fun isBookmarked(url: String) = bookmarks.any { it.url == url }
    fun bookmark(url: String, title: String, folder: String = "") {
        if (Pages.isWeb(url) && !isBookmarked(url)) bookmarks.add(0, Bookmark(UUID.randomUUID().toString(), title, url, folder, System.currentTimeMillis()))
        saveBookmarks()
    }
    fun unbookmark(ids: Set<String>) { bookmarks.removeAll { it.id in ids }; saveBookmarks() }
    fun move(ids: Set<String>, folder: String) {
        for (i in bookmarks.indices) if (bookmarks[i].id in ids) bookmarks[i] = bookmarks[i].copy(folder = folder)
        saveBookmarks()
    }
    fun import(html: String): Int {
        val known = bookmarks.mapTo(HashSet()) { it.url }
        val fresh = Bookmarks.import(html, { UUID.randomUUID().toString() }, System.currentTimeMillis()).filter { known.add(it.url) }
        bookmarks.addAll(fresh); saveBookmarks()
        return fresh.size
    }
    fun keepPlaces(list: List<Place>) {
        val kept = list.take(Places.MOST)
        places.clear(); places.addAll(kept)
        shelf.write(PLACES) { Places.write(kept).toByteArray() }
    }
    private fun saveBookmarks() { val list = bookmarks.toList(); shelf.write(BOOKMARKS) { Bookmarks.write(list).toByteArray() } }

    /** Shares an address without the parts that only follow people around. */
    fun tidy(url: String) = if (!Pages.isWeb(url)) url else (if (settings.skipBetween) CleanLinks.direct(url) else url).let { if (settings.cleanShare) CleanLinks.clean(it) else it }
    fun share(text: String) {
        val clean = tidy(text)
        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, clean), null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    // ---- Questions and permissions

    fun ask(ask: Ask) {
        // A page can't bury someone in questions.
        if (ask.tab !in tabs || asks.count { it.tab === ask.tab } >= 4) return ask.refuse()
        asks.add(ask)
    }
    fun answered(ask: Ask) { asks.remove(ask) }

    fun rough(only: Boolean) { rough = only }
    fun takeRough() = rough.also { rough = false }

    /** Remembers that a yes was only for now. It ends when the tab leaves the site, closes or the app restarts. */
    fun once(tab: Tab, p: ContentPermission) {
        once.edit().putStringSet("list", once.getStringSet("list", emptySet()).orEmpty() + JSONObject().put("tab", tab.id).put("p", p.toJson()).toString()).apply()
    }
    private fun forgetOnce(tab: String? = null) {
        val (over, stay) = once.getStringSet("list", emptySet()).orEmpty().partition { tab == null || JSONObject(it).optString("tab") == tab }
        if (over.isEmpty()) return
        over.forEach { runCatching { ContentPermission.fromJson(JSONObject(it).getJSONObject("p"))?.let { p -> storage.setPermission(p, ContentPermission.VALUE_PROMPT) } } }
        once.edit().putStringSet("list", stay.toSet()).apply()
    }

    fun clearSites() { storage.clearData(StorageController.ClearFlags.SITE_DATA) }
    fun clearSite(url: String) { Address.hostOf(url)?.let { storage.clearDataFromBaseDomain(it, StorageController.ClearFlags.SITE_DATA) } }

    // ---- The phone

    /** Asked at the moment a page fails, because Android can report a lost network a little late. */
    private fun connected(): Boolean {
        val net = context.getSystemService(ConnectivityManager::class.java) ?: return true
        return works(net.getNetworkCapabilities(net.activeNetwork))
    }
    private fun works(network: NetworkCapabilities?) = network != null &&
        network.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && network.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)

    private fun watchNetwork() {
        val net = context.getSystemService(ConnectivityManager::class.java) ?: return
        online = connected()
        runCatching {
            net.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(network: Network, now: NetworkCapabilities) {
                    val good = works(now)
                    main.post { online = good; current?.takeIf { good && it.problem?.kind == Problem.Kind.Offline }?.let { it.painted = false; it.returned = true; reload() } }
                }
                override fun onLost(network: Network) { main.post { online = connected() } }
            })
        }
    }

    /** Someone is looking at the pictures. Otherwise they stay on the shelf and take no memory. */
    var looking = false

    /** A small picture for Tabs. Never saved for a private tab. */
    fun picture(tab: Tab, shot: Bitmap) {
        // The top of the page, in the shape of a card on Tabs.
        val tall = minOf(shot.height, (shot.width / 1.38f).toInt())
        val small = Bitmap.createScaledBitmap(Bitmap.createBitmap(shot, 0, 0, shot.width, tall), 414, (414f * tall / shot.width).toInt().coerceAtLeast(1), true)
        if (tab.private || looking) tab.thumb = small.asImageBitmap()
        if (!tab.private) shelf.write("t-${tab.id}") { ByteArrayOutputStream().also { small.compress(Bitmap.CompressFormat.JPEG, 80, it) }.toByteArray() }
    }
    fun loadPicture(tab: Tab) {
        if (tab.thumb != null || tab.private) return
        shelf.run { shelf.read("t-${tab.id}")?.let { b -> BitmapFactory.decodeByteArray(b, 0, b.size) }?.let { b -> main.post { tab.thumb = b.asImageBitmap() } } }
    }

    /** Nobody looks at the pictures any more, so they leave the memory. Those of private tabs exist nowhere else. */
    fun dropPictures() { tabs.forEach { if (!it.private) it.thumb = null } }

    // ---- Remembering tabs

    private val save = Runnable { write() }
    fun changed() { main.removeCallbacks(save); main.postDelayed(save, 60) }
    fun flush() { tabs.forEach { if (it.placed) it.session?.flushSessionState() } }

    private fun write() {
        val kept = tabs.filterNot { it.private }
        val list = JSONArray(kept.map {
            JSONObject().put("id", it.id).put("space", it.space).put("url", it.url).put("title", it.title)
                .put("retryProtection", it.problem === Problem.protection)
                .put("state", it.state).put("form", it.form).put("desktop", it.desktop).put("group", it.group)
        })
        // A group of private tabs is never written down.
        val named = Groups.write(groups.filter { g -> kept.any { it.group == g.id } })
        val index = kept.indexOf(current).takeIf { it >= 0 } ?: kept.lastIndex
        shelf.write(TABS) { JSONObject().put("selected", index).put("groups", named).put("tabs", list).toString().toByteArray() }
    }

    private fun read() {
        fun <T> load(name: String, read: (String) -> T): T? = shelf.text(name)?.let { runCatching { read(it) }.getOrNull() }
        load(BOOKMARKS, Bookmarks::read)?.let(bookmarks::addAll)
        load(PLACES, Places::read)?.let(places::addAll)
        load(VISITS, Trail::read)?.let { visits = it }
        load(MOMENTS, Moments::read)?.let { moments = it }
        load(TABS, ::JSONObject)?.let { saved ->
            groups.addAll(Groups.read(saved.optJSONArray("groups")))
            saved.getJSONArray("tabs").objects().forEach { json ->
                val space = json.optString("space", Options.HOME)
                if (options.spaces.has(space)) tabs.add(Tab(json.getString("id"), false, space).also {
                    it.url = json.getString("url"); it.title = json.optString("title"); it.state = json.optString("state").ifEmpty { null }
                    if (json.optBoolean("retryProtection")) it.problem = Problem.protection
                    it.form = json.optBoolean("form"); it.desktop = json.optBoolean("desktop")
                    it.group = json.optString("group").takeIf { id -> groups.any { g -> g.id == id } }
                })
            }
            selected = saved.optInt("selected", -1).coerceIn(-1, tabs.lastIndex)
            tidyGroups()
        }
    }

    // ---- Spaces with their own connection. 0.2 brings the screens for this; the engine proof already tests it.

    private val guardNames = ArrayList<String>()

    /** With no rule, a request goes to a dead address. Spaces then open only their own connection. */
    @OptIn(ExperimentalGeckoViewApi::class) // Mozilla may change this call. A failure keeps every page closed.
    private fun guard() {
        once.edit().putBoolean("guarded", true).commit()
        fun <T> ask(result: GeckoResult<T>, then: (T?) -> Unit) = result.accept({ then(it) }, { guards.put("problem", "$it"); then(null) })
        val prefs = guardPreferences()
        ask(GeckoPreferenceController.setGeckoPrefs(prefs)) { done ->
            done?.forEach { (name, ok) -> guards.put(name, ok) }
            // Without every guard no page may open: the engine would fall back to a direct connection.
            if (done == null || done.size != prefs.size || done.values.any { !it }) return@ask
            ask(runtime.webExtensionController.ensureBuiltIn(EXTENSION, EXTENSION_ID)) { it?.let(::connect) }
        }
    }

    @OptIn(ExperimentalGeckoViewApi::class)
    private fun guardPreferences() = buildList<SetGeckoPreference<*>> {
        fun on(name: String) = add(SetGeckoPreference.setBoolPref(name, true, PREF_BRANCH_USER))
        fun off(name: String) = add(SetGeckoPreference.setBoolPref(name, false, PREF_BRANCH_USER))
        fun number(name: String, value: Int) = add(SetGeckoPreference.setIntPref(name, value, PREF_BRANCH_USER))
        fun text(name: String, value: String) = add(SetGeckoPreference.setStringPref(name, value, PREF_BRANCH_USER))
        number("network.proxy.type", 1)
        text("network.proxy.socks", "127.0.0.1")
        number("network.proxy.socks_port", 1)
        number("network.proxy.socks_version", 5)
        on("network.proxy.socks_remote_dns")
        on("network.proxy.socks5_remote_dns")
        off("network.proxy.failover_direct")
        on("network.proxy.allow_hijacking_localhost")
        // Encrypted DNS is the one thing that must reach the network without a Space.
        text("network.proxy.no_proxies_on", android.net.Uri.parse(options.secureDns).host.orEmpty())
        on("network.dns.disablePrefetch")
        on("network.dns.disablePrefetchFromHTTPS")
        off("network.predictor.enabled")
        off("network.prefetch-next")
        number("network.http.speculative-parallel-limit", 0)
        on("media.peerconnection.ice.proxy_only_if_behind_proxy")
        if (options.testWorkers) on("dom.serviceWorkers.testing.enabled") else off("dom.serviceWorkers.testing.enabled")
    }

    /** The last Space with a proxy is gone, so the phone's own connection counts again. The guard leaves first. */
    @OptIn(ExperimentalGeckoViewApi::class)
    private fun unguard() {
        val failed = { e: Throwable? -> guards.put("problem", "$e"); Unit }
        val controller = runtime.webExtensionController
        controller.list().accept({ all ->
            val guard = all?.find { it.id == EXTENSION_ID }
            fun clear() {
                guardPreferences().forEach { GeckoPreferenceController.clearGeckoUserPref(it.pref) }
                once.edit().remove("guarded").apply()
                begin()
            }
            if (guard == null) clear() else controller.uninstall(guard).accept({ clear() }, { failed(it) })
        }, { failed(it) })
    }

    /** Pages open from here on, once protection is in place too. */
    private fun begin() {
        requests.routesReady()
        releaseStartup()
    }

    private fun releaseStartup() {
        if (!requests.startOnce()) return
        opened = SystemClock.elapsedRealtime() - created
        android.util.Log.i("Browser", "The first page waited $opened ms")
        waiting.toList().also { waiting.clear() }.forEach { it() }
        primer?.close()
        primer = null
    }

    /** Turns off what the engine would fetch for itself and Browser has no use for. Tracker lists still come from Mozilla. */
    @OptIn(ExperimentalGeckoViewApi::class)
    private fun quiet() {
        val off = listOf("network.connectivity-service.enabled", "network.captive-portal-service.enabled", "browser.region.update.enabled", "dom.push.connection.enabled",
            // Google's service on the phone refuses passkeys to browsers that are not on its list, and the engine then never
            // answers the website. Until Browser has passkeys of its own, websites hear at once that there are none.
            "security.webauth.webauthn")
        GeckoPreferenceController.setGeckoPrefs(off.map { SetGeckoPreference.setBoolPref(it, false, PREF_BRANCH_USER) } +
            // The engine normally reports typed text and position every ten seconds. A sudden stop would lose all of that.
            SetGeckoPreference.setIntPref("browser.sessionstore.interval", 1000, PREF_BRANCH_USER))
    }

    private fun routesLost() {
        requests.routesLost()
        downloads.connectionLost()
    }

    private fun connect(extension: WebExtension) {
        bindPage = extension.metaData.baseUrl + "bind.html"
        extension.setMessageDelegate(object : WebExtension.MessageDelegate {
            override fun onConnect(port: WebExtension.Port) {
                routesLost()
                placing.replace(port)
                port.setDelegate(object : WebExtension.PortDelegate {
                    override fun onPortMessage(message: Any, port: WebExtension.Port) {
                        if (placing.owns(port) && message is JSONObject) heard(port, message)
                    }
                    override fun onDisconnect(port: WebExtension.Port) {
                        if (!placing.owns(port)) return
                        routesLost()
                        placing.replace(null)
                    }
                })
                port.postMessage(JSONObject().put("type", "spaces").put("spaces", options.spaces))
            }
        }, "browser")
    }

    private fun heard(port: WebExtension.Port, message: JSONObject) {
        when (message.optString("type")) {
            "ready" -> begin()
            "bound" -> placing.answer(port, message.optString("key"), message.opt("ok") == true)
        }
    }

    companion object {
        private const val EXTENSION = "resource://android/assets/extensions/spaces/"
        private const val EXTENSION_ID = "spaces@browser.goreecloud.com"
        private const val TABS = "tabs"
        private const val MOMENTS = "moments"
        private const val VISITS = "visits"
        private const val BOOKMARKS = "bookmarks"
        private const val PLACES = "places"

        // Holds only the application context.
        @SuppressLint("StaticFieldLeak") private var instance: Browser? = null
        fun get(context: Context) = instance ?: Browser(context.applicationContext as Application).also { instance = it }

    }
}
