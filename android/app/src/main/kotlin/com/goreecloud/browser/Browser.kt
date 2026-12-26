package com.goreecloud.browser

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.AtomicFile
import androidx.annotation.OptIn
import org.json.JSONArray
import org.json.JSONObject
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.ExperimentalGeckoViewApi
import org.mozilla.geckoview.GeckoPreferenceController
import org.mozilla.geckoview.GeckoPreferenceController.PREF_BRANCH_USER
import org.mozilla.geckoview.GeckoPreferenceController.SetGeckoPreference
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebRequestError
import java.io.File
import java.util.UUID

/** One tab. It outlives its engine session, so a page the system closes can come back. */
class Tab(val id: String, val space: String) {
    var url = ""
    var title = ""
    var loading = false
    var secure = false
    var problem: String? = null
    var session: GeckoSession? = null
    var placed = false
    var state: GeckoSession.SessionState? = null
}

/** The whole browser for milestone 0: the engine, the tabs and what is saved. Main thread only. */
class Browser private constructor(private val context: Context) {
    val options = Options.read(context)
    val tabs = mutableListOf<Tab>()
    var selected = -1
        private set
    val current get() = tabs.getOrNull(selected)

    /** Told whenever the session on screen changes. */
    var onShow: ((GeckoSession?) -> Unit)? = null
    val guards = JSONObject()
    val created = SystemClock.elapsedRealtime()
    var ready = false
        private set

    private val main = Handler(Looper.getMainLooper())
    private val waiting = mutableListOf<() -> Unit>()
    private val placing = mutableMapOf<String, () -> Unit>()
    private val store = AtomicFile(File(context.filesDir, "tabs.json"))
    private val save = Runnable { write() }
    private lateinit var bindPage: String

    private val runtime: GeckoRuntime = GeckoRuntime.create(context, GeckoRuntimeSettings.Builder()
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
        .apply {
            if (options.secureDns.isNotEmpty()) {
                trustedRecursiveResolverMode(GeckoRuntimeSettings.TRR_MODE_ONLY)
                trustedRecursiveResolverUri(options.secureDns)
            }
        }
        .build())

    init {
        read()
        guard()
    }

    /** With no rule, a request goes to a dead address. Spaces then open only their own connection. */
    @OptIn(ExperimentalGeckoViewApi::class) // Mozilla may change this call. A failure keeps every page closed.
    private fun guard() {
        fun <T> ask(result: GeckoResult<T>, then: (T?) -> Unit) =
            result.accept({ then(it) }, { problem("engine", it); then(null) })
        val prefs = buildList<SetGeckoPreference<*>> {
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
            text("network.proxy.no_proxies_on", Uri.parse(options.secureDns).host.orEmpty())
            on("network.dns.disablePrefetch")
            on("network.dns.disablePrefetchFromHTTPS")
            off("network.predictor.enabled")
            off("network.prefetch-next")
            number("network.http.speculative-parallel-limit", 0)
            on("media.peerconnection.ice.proxy_only_if_behind_proxy")
            if (options.testWorkers) on("dom.serviceWorkers.testing.enabled")
            else off("dom.serviceWorkers.testing.enabled")
        }
        ask(GeckoPreferenceController.setGeckoPrefs(prefs)) { done ->
            done?.forEach { (name, ok) -> guards.put(name, ok) }
            // Without every guard no page may open: the engine would fall back to a direct connection.
            if (done == null || done.size != prefs.size || done.values.any { !it }) return@ask
            ask(runtime.webExtensionController.ensureBuiltIn(EXTENSION, EXTENSION_ID)) { it?.let(::connect) }
        }
    }

    private fun connect(extension: WebExtension) {
        bindPage = extension.metaData.baseUrl + "bind.html"
        extension.setMessageDelegate(object : WebExtension.MessageDelegate {
            override fun onConnect(port: WebExtension.Port) {
                port.setDelegate(object : WebExtension.PortDelegate {
                    override fun onPortMessage(message: Any, port: WebExtension.Port) = heard(message as JSONObject)
                    override fun onDisconnect(port: WebExtension.Port) { ready = false }
                })
                port.postMessage(JSONObject().put("type", "spaces").put("spaces", options.spaces))
            }
        }, "browser")
    }

    private fun heard(message: JSONObject) {
        when (message.getString("type")) {
            "ready" -> { ready = true; waiting.toList().also { waiting.clear() }.forEach { it() } }
            "bound" -> placing.remove(message.getString("key"))?.let { if (message.getBoolean("ok")) it() }
        }
    }

    fun open(address: String, space: String = Options.HOME, select: Boolean = true): Tab {
        require(options.spaces.has(space)) { "No such Space" }
        val tab = Tab(UUID.randomUUID().toString(), space).also { it.url = address }
        tabs.add(tab)
        if (select) select(tabs.lastIndex) else wake(tab)
        return tab
    }

    fun select(index: Int) {
        current?.takeIf { it !== tabs.getOrNull(index) }?.session?.setActive(false)
        selected = index
        current?.let { wake(it); it.session?.setActive(true) }
        onShow?.invoke(current?.session)
        changed()
    }

    fun close(index: Int) {
        val tab = tabs.removeAt(index)
        placing.remove(tab.id)
        if (index == selected) onShow?.invoke(null)
        tab.session?.close()
        selected = -1
        if (tabs.isEmpty()) changed() else select(index.coerceAtMost(tabs.lastIndex))
    }

    /** Opens a session, tells the engine its Space, and only then loads the page. */
    private fun wake(tab: Tab) {
        if (tab.session != null || tab.url.isEmpty()) return
        val session = GeckoSession(GeckoSessionSettings.Builder()
            .contextId(tab.space).suspendMediaWhenInactive(true).build())
        listen(tab, session)
        tab.placed = false
        tab.session = session
        session.open(runtime)
        val place = {
            if (tab.session === session) {
                placing[tab.id] = {
                    tab.placed = true
                    val saved = tab.state
                    if (saved != null) session.restoreState(saved)
                    else session.load(GeckoSession.Loader().uri(tab.url).flags(GeckoSession.LOAD_FLAGS_REPLACE_HISTORY))
                }
                session.loadUri("$bindPage#${tab.space}/${tab.id}")
            }
        }
        if (ready) place() else waiting.add(place)
    }

    private fun listen(tab: Tab, session: GeckoSession) {
        session.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onLocationChange(
                session: GeckoSession, url: String?,
                perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>, hasUserGesture: Boolean,
            ) { if (tab.placed && url != null && Address.allowed(url)) { tab.url = url; changed() } }

            override fun onLoadRequest(
                session: GeckoSession, request: GeckoSession.NavigationDelegate.LoadRequest,
            ): GeckoResult<AllowOrDeny> = GeckoResult.fromValue(
                if (Address.allowed(request.uri) || (!tab.placed && request.uri.startsWith("$bindPage#"))) AllowOrDeny.ALLOW
                else AllowOrDeny.DENY)

            override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession>? {
                // A new window becomes a tab in the same Space, placed before it can load anything.
                if (Address.allowed(uri)) open(uri, tab.space)
                return null
            }

            override fun onLoadError(session: GeckoSession, uri: String?, error: WebRequestError): GeckoResult<String>? {
                tab.problem = "This page didn't open (error ${error.category}.${error.code})"
                return null
            }
        }
        session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) { if (tab.placed) { tab.loading = true; tab.problem = null } }
            override fun onPageStop(session: GeckoSession, success: Boolean) { tab.loading = false }
            override fun onSecurityChange(session: GeckoSession, info: GeckoSession.ProgressDelegate.SecurityInformation) {
                tab.secure = info.isSecure
            }
            override fun onSessionStateChange(session: GeckoSession, state: GeckoSession.SessionState) {
                if (tab.placed && state.isNotEmpty() && state[state.currentIndex].uri.startsWith("http")) {
                    tab.state = GeckoSession.SessionState(state); changed()
                }
            }
        }
        session.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onTitleChange(session: GeckoSession, title: String?) { if (tab.placed) tab.title = title.orEmpty() }
            override fun onKill(session: GeckoSession) = gone(null)
            override fun onCrash(session: GeckoSession) = gone("This page stopped")
            private fun gone(problem: String?) {
                session.close()
                tab.session = null; tab.placed = false; tab.loading = false; tab.problem = problem
                // Android took the memory back. The visible page returns by itself; others wait for a tap.
                if (tab === current) { if (problem == null) wake(tab); onShow?.invoke(tab.session) }
            }
        }
    }

    private fun changed() { main.removeCallbacks(save); main.postDelayed(save, 300) }
    fun flush() { tabs.forEach { if (it.placed) it.session?.flushSessionState() } }

    // Saved without encryption in milestone 0, inside the app's private storage. 0.1 replaces this.
    private fun write() {
        val list = JSONArray(tabs.map {
            JSONObject().put("id", it.id).put("space", it.space).put("url", it.url).put("title", it.title)
                .put("state", it.state?.toString())
        })
        val out = store.startWrite()
        runCatching { out.write(JSONObject().put("selected", selected).put("tabs", list).toString().toByteArray()) }
            .onSuccess { store.finishWrite(out) }.onFailure { store.failWrite(out) }
    }

    private fun read() {
        val saved = runCatching { JSONObject(store.readFully().decodeToString()) }.getOrNull() ?: return
        val list = saved.getJSONArray("tabs")
        for (i in 0 until list.length()) list.getJSONObject(i).let { json ->
            if (options.spaces.has(json.getString("space"))) tabs.add(Tab(json.getString("id"), json.getString("space")).also {
                it.url = json.getString("url"); it.title = json.optString("title")
                it.state = json.optString("state").takeIf(String::isNotEmpty)?.let(GeckoSession.SessionState::fromString)
            })
        }
        selected = saved.getInt("selected").coerceIn(-1, tabs.lastIndex)
        current?.let(::wake)
    }

    private fun problem(where: String, error: Throwable?) { guards.put("problem", "$where: $error") }

    companion object {
        private const val EXTENSION = "resource://android/assets/extensions/spaces/"
        private const val EXTENSION_ID = "spaces@browser.goreecloud.com"

        // Holds only the application context.
        @SuppressLint("StaticFieldLeak") private var instance: Browser? = null
        fun get(context: Context) = instance ?: Browser(context.applicationContext).also { instance = it }
    }
}
