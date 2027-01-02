package com.goreecloud.browser.ui

import android.content.Context
import android.os.Build
import android.view.MotionEvent
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import com.goreecloud.browser.core.Moment
import com.goreecloud.browser.core.Place
import com.goreecloud.browser.data.LookChoice
import com.goreecloud.browser.engine.Browser
import com.goreecloud.browser.engine.Problem
import com.goreecloud.browser.engine.Tab
import com.goreecloud.ui.material3.GoreeBehindGlass
import com.goreecloud.ui.material3.GoreeCloudExpressiveTheme
import com.goreecloud.ui.material3.GoreeFrostedGlass
import com.goreecloud.ui.material3.GoreeScreenshots
import org.mozilla.geckoview.GeckoView
import kotlin.math.roundToInt

enum class Screen { Page, Tabs, Rewind, Downloads, Bookmarks, Settings, Ai, Screenshots, Help, Report, About, Licenses, Protection, Ads, Links, Notices, Labs, Local, Parts }

/** Where someone is among Browser's own pages, and what is open over them. */
class Way(val browser: Browser, val screenshots: GoreeScreenshots) {
    var screen by mutableStateOf(Screen.Page)
    var typing by mutableStateOf(false)
    var menu by mutableStateOf(false)
    var finding by mutableStateOf(false)
    var blocked by mutableStateOf(false)
    /** An empty tab shows Home, with today's trail, or New Tab, with the signpost. */
    var home by mutableStateOf(true)
    /** The question for a new arm on the signpost is open. It may start with a word about bookmarks just brought in. */
    var adding by mutableStateOf<String?>(null)
    var changing by mutableStateOf<Place?>(null)
    /** Settings stays where it was while someone looks at a page behind it. */
    val settings = ScrollState(0)
    /** The names of private tabs are on screen. */
    var privateList by mutableStateOf(false)
    var step by mutableIntStateOf(1)
    /** The report page is for a suggestion, not a problem. */
    var idea by mutableStateOf(false)
    /** Where Local copies was opened from, so Back returns there. */
    var local by mutableStateOf(Screen.Labs)
    /** The moment that Rewind is walking back to, while its animation plays. */
    var turning by mutableStateOf<Moment?>(null)
    /** The view on screen, so a picture can be taken before leaving it. */
    var view: GeckoView? = null
    /** The tab someone was on before they opened an empty one. Back returns there. */
    private var from: Tab? = null

    fun to(next: Screen) { menu = false; typing = false; if (next == Screen.Tabs) snap(); screen = next }
    fun page() { screen = Screen.Page; typing = false; menu = false }
    /** A new tab can start inside a group of tabs. */
    fun newTab(private: Boolean = false, group: String? = null) = empty(private, false, group)
    fun goHome() = empty(private = false, start = true, group = null)
    private fun empty(private: Boolean, start: Boolean, group: String?) {
        val now = browser.current
        if (now == null || now.url.isNotEmpty() || now.private != private) { snap(); from = now?.takeIf { it.url.isNotEmpty() }; browser.open(private = private) }
        browser.current?.group = group
        home = start
        page()
    }
    /** Opens in the empty tab when that is what's on screen, so links don't leave blank tabs behind. */
    fun open(url: String) { val now = browser.current; if (now != null && now.url.isEmpty() && !now.private) browser.go(url) else browser.open(url); page() }
    /** Goes to the tab that already has this page, or opens it here. */
    fun pick(url: String) { browser.tabs.find { it.url == url && !it.private }?.let { browser.select(it); page() } ?: open(url) }

    val canGoBack: Boolean get() = screen == Screen.Tabs || browser.current.let { it?.canGoBack == true || (it?.url?.isEmpty() == true && browser.tabs.any { t -> t.url.isNotEmpty() }) }
    fun back(): Boolean {
        if (screen == Screen.Tabs) { page(); return true }
        val now = browser.current ?: return false
        if (browser.back()) return true
        if (browser.tabs.size < 2 || !(now.private || now.url.isEmpty())) return false
        val before = from
        browser.close(listOf(now))
        if (before != null && before in browser.tabs) browser.select(before)
        return true
    }

    /** Rewind: everything comes back at once, and the animation covers the moment the page needs anyway. */
    fun rewind(moment: Moment) { browser.restore(moment); page(); if (moves()) turning = moment }

    fun snap() {
        val tab = browser.current ?: return
        if (tab.session == null || tab.problem != null || tab.url.isEmpty()) return
        runCatching { view?.capturePixels()?.accept({ shot -> shot?.let { browser.picture(tab, it) } }, { }) }
    }
}

@Composable
fun BrowserApp(way: Way) {
    val dark = when (way.browser.settings.look) { LookChoice.Phone -> isSystemInDarkTheme(); LookChoice.Light -> false; LookChoice.Dark -> true }
    GoreeCloudExpressiveTheme(customAccent = if (dark) Sky else Light.link, darkTheme = dark) {
        val l = if (dark) Dark else Light
        // The shared AI and screenshot pages use these roles, so they match Browser's own pages.
        val scheme = MaterialTheme.colorScheme.copy(
            background = l.bg, onBackground = l.fg, surface = l.bg, onSurface = l.fg, onSurfaceVariant = l.soft, outlineVariant = l.line,
            surfaceContainerHigh = l.sheet, primary = l.link, onPrimary = if (dark) Navy else Color.White, primaryContainer = l.pick, onPrimaryContainer = l.fg,
        )
        MaterialTheme(scheme, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) {
            CompositionLocalProvider(LocalLook provides l) {
                SystemBars(way, dark)
                KeepPrivate(way)
                if (!way.browser.settings.ready) Setup(way) else Main(way)
            }
        }
    }
}

/** Dark clock and icons over light pages, light ones over dark pages. */
@Composable
private fun SystemBars(way: Way, dark: Boolean) {
    val activity = LocalActivity.current ?: return
    val b = way.browser
    val private = b.current?.private == true
    val setup = !b.settings.ready
    val darkTop = when { setup -> way.step == 3; dark || way.screen == Screen.Rewind || way.privateList -> true; way.screen == Screen.Page && private -> b.current?.url.isNullOrEmpty() || way.typing; else -> false }
    // Home and New Tab end in dark hills, by day too.
    val darkBottom = setup || darkTop || way.turning != null || (way.screen == Screen.Page && !way.typing && b.current?.url.isNullOrEmpty())
    SideEffect {
        val bars = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        bars.isAppearanceLightStatusBars = !darkTop
        bars.isAppearanceLightNavigationBars = !darkBottom
    }
}

/** Private tabs stay out of screenshots, recordings and recent apps, unless someone chose otherwise. */
@Composable
private fun KeepPrivate(way: Way) {
    val activity = LocalActivity.current ?: return
    val on = (way.browser.current?.private == true || way.privateList) && !way.browser.settings.privateScreenshots
    val choices = way.screenshots.choices
    if (on) DisposableEffect(choices) {
        activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (Build.VERSION.SDK_INT >= 33) activity.setRecentsScreenshotEnabled(false)
        // Entering and leaving a secret screen makes the shared setting apply itself again.
        onDispose { way.screenshots.protectSecret().close() }
    }
}

@Composable
private fun Main(way: Way) {
    val b = way.browser
    val tab = b.current
    LaunchedEffect(b.tabs.isEmpty()) { if (b.tabs.isEmpty()) { way.home = true; b.open() } }
    Box(Modifier.fillMaxSize().background(look.bg)) {
        GoreeFrostedGlass(b.settings.glass) { PageArea(way, tab) }
        when (way.screen) {
            Screen.Page -> Unit
            Screen.Tabs -> GoreeFrostedGlass(b.settings.glass) { TabsPage(way) }
            Screen.Rewind -> RewindPage(way)
            Screen.Downloads -> DownloadsPage(way)
            Screen.Bookmarks -> BookmarksPage(way)
            Screen.Settings -> SettingsPage(way)
            Screen.Ai -> AiPage(way)
            Screen.Screenshots -> ScreenshotsPage(way)
            Screen.Help -> HelpPage(way)
            Screen.Report -> ReportPage(way)
            Screen.About -> AboutPage(way)
            Screen.Licenses -> LicensesPage(way)
            Screen.Protection -> ProtectionPage(way)
            Screen.Ads -> AdsPage(way)
            Screen.Links -> LinksPage(way)
            Screen.Notices -> NoticesPage(way)
            Screen.Labs -> LabsPage(way)
            Screen.Local -> LocalPage(way)
            Screen.Parts -> PartsPage(way)
        }
        if (way.typing) AddressPage(way)
        way.turning?.let { TurnBack(way, it) }
        way.adding?.let { AddPlace(way, it) { way.adding = null } }
        way.changing?.let { ChangePlace(way, it) { way.changing = null } }
        if (way.menu) MenuSheet(way)
        if (way.blocked) BlockedSheet(way)
        val ask = b.asks.firstOrNull { it.tab === tab }
        if (ask != null && way.screen == Screen.Page && !way.typing) AskSheet(way, ask)
    }
}

/**
 * The engine's view, which moves up when the bars step aside. A finger that is already on the page must not notice:
 * for the rest of that touch the engine hears where the finger is on the screen, not where it is on the moving view.
 * Otherwise the page would lose as much of the movement as the view has moved, and could jump back at its top.
 */
private class PageView(context: Context, private val browser: Browser) : GeckoView(context) {
    private var start = 0f
    private var first = 0f
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) { start = translationY; first = event.y }
        val moved = translationY - start
        if (event.actionMasked == MotionEvent.ACTION_UP) browser.heard = (first - event.y - moved).roundToInt()
        if (moved == 0f) return super.onTouchEvent(event)
        val steady = MotionEvent.obtain(event).apply { offsetLocation(0f, moved) }
        return super.onTouchEvent(steady).also { steady.recycle() }
    }
}

/** The page on screen, or Browser's own page when there is none, with the two bars floating over it. */
@Composable
private fun PageArea(way: Way, tab: Tab?) {
    val b = way.browser
    val density = LocalDensity.current
    val shown = way.screen == Screen.Page
    val onPage = tab != null && tab.url.isNotEmpty()
    val problem = if (b.protection.startupFailed) Problem.protection else tab?.problem
    val finding = way.finding && onPage
    val keys = WindowInsets.ime.getBottom(density) > 0
    val reader = screenReader()
    var barHeight by remember { mutableIntStateOf(0) }
    BackHandler(shown && !b.fullscreen && !way.typing && (tab?.canGoBack == true || (tab != null && b.tabs.size > 1 && (tab.private || tab.url.isEmpty())))) { way.back() }
    BackHandler(shown && b.fullscreen) { tab?.session?.exitFullScreen() }
    // A question or a search on one page has nothing to say about the next.
    LaunchedEffect(tab, tab?.url) { way.blocked = false; way.finding = false }

    // Both bars step aside together. They stay for a screen reader, which finds its way by what is on screen.
    val aside = onPage && !b.barShown && problem == null && !finding && !reader
    val gone by animateFloatAsState(if (aside) 1f else 0f, tween(220), label = "bars")
    val topTall = with(density) { TopRoom.roundToPx() }
    val bottomTall = if (keys && !finding) 0 else barHeight
    val statusTall = WindowInsets.statusBars.getTop(density)

    // Everything here stays put while another page covers it, but a screen reader must not wander into it.
    Box(Modifier.fillMaxSize().then(if (shown && !way.typing && !way.menu && way.adding == null && way.changing == null) Modifier else Modifier.clearAndSetSemantics { })) {
        if (onPage) {
            Box(Modifier.fillMaxSize().then(if (b.fullscreen) Modifier else Modifier.statusBarsPadding().aboveButtons().imePadding()).clipToBounds()) {
                // Compose keeps the layout signal from the engine that tells it where the page sits on screen. Without
                // that, a screen reader looks for everything on the page a little too high.
                fun placed(view: GeckoView?) { view?.gatherTransparentRegion(null) }
                AndroidView({ context -> PageView(context, b).also { it.coverUntilFirstPaint(android.graphics.Color.WHITE); way.view = it } }, Modifier.fillMaxSize().onGloballyPositioned { placed(way.view) },
                    onRelease = { it.releaseSession(); if (way.view === it) way.view = null }) { view ->
                    val session = tab.session
                    if (view.session !== session) { view.releaseSession(); session?.let(view::setSession); view.post { placed(view) } }
                    // The page starts under the top bar and follows it up. The engine is told how much of its own
                    // height the two bars cover, so things a website pins to the bottom stay above the lower one.
                    val both = if (b.fullscreen) 0 else topTall + bottomTall
                    view.setDynamicToolbarMaxHeight(both)
                    view.translationY = if (b.fullscreen) 0f else topTall * (1 - gone)
                    view.setVerticalClipping(-(both * gone).roundToInt())
                    if (gone == 0f || gone == 1f) view.post { placed(view) }
                }
            }
            problem?.let { ProblemPage(way, tab, it) }
            if (tab.returned && problem == null) OnlineAgain(tab)
        } else if (tab?.private == true) PrivatePage() else GoreeBehindGlass(Modifier.fillMaxSize()) { if (way.home) HomePage(way) else NewTabPage(way) }

        if (!b.fullscreen && !way.typing && gone < 1f) {
            TopBar(way, tab, shown, Modifier.align(Alignment.TopCenter).graphicsLayer { translationY = -gone * (topTall + statusTall) })
            Box(Modifier.align(Alignment.BottomCenter).graphicsLayer { translationY = gone * barHeight }) {
                if (finding) Box(Modifier.aboveButtons().onSizeChanged { barHeight = it.height }.navigationBarsPadding().imePadding().padding(start = 12.dp, end = 12.dp, bottom = 10.dp).widthIn(max = 560.dp)) { FindBar(way, tab) }
                else if (!keys) Box(Modifier.aboveButtons().onSizeChanged { barHeight = it.height }) { NavBar(way, tab, Modifier.navPlace(), glass = !onPage, on = if (!onPage && tab?.private != true && way.home) "Home" else "") }
            }
            if (shown && onPage && problem == null && !finding && !keys && gone == 0f) Tip(way)
        }
    }
}
