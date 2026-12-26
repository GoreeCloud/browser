package com.goreecloud.browser.ui

import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import com.goreecloud.browser.core.Pages
import com.goreecloud.browser.data.LookChoice
import com.goreecloud.browser.engine.Browser
import com.goreecloud.browser.engine.Tab
import com.goreecloud.ui.material3.GoreeBehindGlass
import com.goreecloud.ui.material3.GoreeCloudExpressiveTheme
import com.goreecloud.ui.material3.GoreeFrostedGlass
import com.goreecloud.ui.material3.GoreeGlassDensity
import com.goreecloud.ui.material3.GoreeGlassSurface
import com.goreecloud.ui.material3.GoreeScreenshots
import org.mozilla.geckoview.GeckoView

enum class Screen { Page, Tabs, Rewind, Downloads, Bookmarks, Settings, Ai, Screenshots, Help, Report, About, Licenses }

/** Where someone is among Browser's own pages, and what is open over them. */
class Way(val browser: Browser, val screenshots: GoreeScreenshots) {
    var screen by mutableStateOf(Screen.Page)
    var typing by mutableStateOf(false)
    var menu by mutableStateOf(false)
    var finding by mutableStateOf(false)
    var blocked by mutableStateOf(false)
    /** The names of private tabs are on screen. */
    var privateList by mutableStateOf(false)
    var step by mutableIntStateOf(1)
    /** The report page is for a suggestion, not a problem. */
    var idea by mutableStateOf(false)
    /** The view on screen, so a picture can be taken before leaving it. */
    var view: GeckoView? = null

    fun to(next: Screen) { menu = false; typing = false; if (next == Screen.Tabs) snap(); screen = next }
    fun page() { screen = Screen.Page; typing = false; menu = false }
    fun newTab(private: Boolean = false) { val now = browser.current; if (now == null || now.url.isNotEmpty() || now.private != private) browser.open(private = private); page() }
    /** Opens in the empty tab when that is what's on screen, so links don't leave blank tabs behind. */
    fun open(url: String) { val now = browser.current; if (now != null && now.url.isEmpty() && !now.private) browser.go(url) else browser.open(url); page() }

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
    // New Tab ends in dark hills, by day too.
    val darkBottom = setup || darkTop || (way.screen == Screen.Page && !way.typing && b.current?.url.isNullOrEmpty())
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
    LaunchedEffect(b.tabs.isEmpty()) { if (b.tabs.isEmpty()) b.open() }
    Box(Modifier.fillMaxSize().background(look.bg)) {
        GoreeFrostedGlass(b.settings.glass) { PageArea(way, tab) }
        when (way.screen) {
            Screen.Page -> Unit
            Screen.Tabs -> TabsPage(way)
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
        }
        if (way.typing) AddressPage(way)
        if (way.menu) MenuSheet(way)
        if (way.blocked) BlockedSheet(way)
        val ask = b.asks.firstOrNull { it.tab === tab }
        if (ask != null && way.screen == Screen.Page && !way.typing) AskSheet(way, ask)
    }
}

/** The page on screen, or Browser's own page when there is none, with the bar floating over it. */
@Composable
private fun PageArea(way: Way, tab: Tab?) {
    val b = way.browser
    val shown = way.screen == Screen.Page
    val onPage = tab != null && tab.url.isNotEmpty()
    var barHeight by remember { mutableIntStateOf(0) }
    BackHandler(shown && !b.fullscreen && (tab?.canGoBack == true || (tab != null && b.tabs.size > 1 && (tab.private || tab.url.isEmpty())))) {
        if (!b.back()) b.current?.let { b.close(listOf(it)) }
    }
    BackHandler(shown && b.fullscreen) { tab?.session?.exitFullScreen() }
    // A question or a search on one page has nothing to say about the next.
    LaunchedEffect(tab, tab?.url) { way.blocked = false; way.finding = false }
    // Everything here stays put while another page covers it, but a screen reader must not wander into it.
    Box(Modifier.fillMaxSize().then(if (shown && !way.typing && !way.menu) Modifier else Modifier.clearAndSetSemantics { })) {
        if (onPage) {
            Box(Modifier.fillMaxSize().then(if (b.fullscreen) Modifier else Modifier.statusBarsPadding().aboveButtons().imePadding())) {
                // Compose keeps the layout signal from the engine that tells it where the page sits on screen. Without
                // that, a screen reader looks for everything on the page a little too high.
                fun placed(view: GeckoView?) { view?.gatherTransparentRegion(null) }
                AndroidView({ context -> GeckoView(context).also { it.coverUntilFirstPaint(android.graphics.Color.WHITE); way.view = it } }, Modifier.fillMaxSize().onGloballyPositioned { placed(way.view) },
                    onRelease = { it.releaseSession(); if (way.view === it) way.view = null }) { view ->
                    val session = tab.session
                    if (view.session !== session) { view.releaseSession(); session?.let(view::setSession); view.post { placed(view) } }
                    view.setDynamicToolbarMaxHeight(if (b.fullscreen) 0 else barHeight)
                    // Zero means the bar is fully there. A negative number says how far it has moved out of the way.
                    view.setVerticalClipping(if (!b.fullscreen && !b.barShown) -barHeight else 0)
                }
            }
            tab.problem?.let { ProblemPage(way, tab, it) }
        } else if (tab?.private == true) PrivatePage() else GoreeBehindGlass(Modifier.fillMaxSize()) { NewTabPage(way) }

        val hidden = b.fullscreen || (onPage && !b.barShown && tab.problem == null && !way.finding)
        AnimatedVisibility(!hidden && !way.typing, Modifier.align(Alignment.BottomCenter), slideInVertically { it }, slideOutVertically { it }) {
            Column(Modifier.aboveButtons().onSizeChanged { barHeight = it.height }.navigationBarsPadding().imePadding().padding(start = 12.dp, end = 12.dp, bottom = 10.dp).widthIn(max = 560.dp)) {
                if (way.finding && onPage) FindBar(way, tab) else {
                    if (shown && onPage && tab.problem == null) Tip(way)
                    Bar(way, tab)
                }
            }
        }
        if (onPage && tab.loading) Progress(tab)
    }
}

@Composable
private fun BoxScope.Progress(tab: Tab) {
    Box(Modifier.align(Alignment.TopCenter).statusBarsPadding().fillMaxWidth().height(3.dp).semantics { contentDescription = "Loading"; progressBarRangeInfo = ProgressBarRangeInfo(tab.progress / 100f, 0f..1f) }) {
        Box(Modifier.fillMaxHeight().fillMaxWidth((tab.progress / 100f).coerceIn(.04f, 1f)).background(Gold))
    }
}

/** The one bar. It is frosted over New Tab, and solid over websites: they are drawn apart, so glass cannot see them. */
@Composable
private fun Bar(way: Way, tab: Tab?) {
    val shape = RoundedCornerShape(30.dp)
    if (tab?.private != true && tab?.url.isNullOrEmpty()) GoreeGlassSurface(Modifier.fillMaxWidth(), shape, GoreeGlassDensity.Bar, 16.dp) { BarInside(way, tab) }
    else Box(Modifier.fillMaxWidth().shadow(16.dp, shape).clip(shape).background((if (tab?.private == true) Dark else look).bar)) { BarInside(way, tab) }
}

/** The address on top, four places below it. */
@Composable
private fun BarInside(way: Way, tab: Tab?) {
    val b = way.browser
    val c = if (tab?.private == true) Dark else look
    val page = tab != null && tab.url.isNotEmpty()
    // While a tip is open, the place it talks about is lit.
    val lit = if (page && tab.problem == null) b.settings.tip else -1
    Column(Modifier.fillMaxWidth().padding(8.dp), Arrangement.spacedBy(4.dp)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).background(c.field), Arrangement.spacedBy(2.dp), Alignment.CenterVertically,
        ) {
            val state = when { !page -> "Search or type an address"; tab.problem != null -> "Didn’t open"; tab.loading -> "Loading"; tab.secure -> "Secure"; else -> "Not secure" }
            Row(
                Modifier.weight(1f).heightIn(min = 48.dp).clickable(role = Role.Button) { way.typing = true }
                    .clearAndSetSemantics { contentDescription = if (page) "$state. ${Pages.site(tab.url)}. Change address" else if (tab?.private == true) "Search privately" else "Search or type an address"; role = Role.Button; onClick { way.typing = true; true } }
                    .padding(start = 16.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically,
            ) {
                Glyph(when { tab?.private == true && !page -> "mask"; !page -> "search"; tab.problem != null -> "warn"; tab.secure -> "lock"; else -> "open" }, c.link, 18.dp, weight = 2f)
                Say(if (page) Pages.site(tab.url) else if (tab?.private == true) "Search privately" else "Search or type an address", Modifier.weight(1f), color = if (page) c.fg else c.soft, weight = if (page) FontWeight.SemiBold else FontWeight.Medium, lines = 1)
                if (page && !tab.secure && !tab.loading && tab.problem == null) Say("Not secure", size = 12.sp, color = c.soft)
            }
            if (page && tab.blocked.isNotEmpty()) Row(
                Modifier.padding(4.dp).heightIn(min = 40.dp).clip(RoundedCornerShape(20.dp)).background(c.pick).clickable(role = Role.Button) { way.blocked = true }
                    .clearAndSetSemantics { contentDescription = "${tab.blocked.size} trackers blocked here. See them"; role = Role.Button; onClick { way.blocked = true; true } }.padding(horizontal = 13.dp),
                Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
            ) { Glyph("receipt", c.fg, 18.dp); Say("${tab.blocked.size}", color = c.fg, weight = FontWeight.Bold) }
            else if (page) Spacer(Modifier.width(12.dp))
        }
        Row(Modifier.fillMaxWidth()) {
            @Composable fun place(glyph: String, name: String, said: String = name, on: Boolean = true, tip: Int = -2, go: () -> Unit) = Column(
                Modifier.weight(1f).heightIn(min = 50.dp).clip(RoundedCornerShape(18.dp)).background(if (tip == lit) c.pick else Color.Transparent).clickable(on, role = Role.Button, onClick = go).clearAndSetSemantics { contentDescription = said; role = Role.Button; if (!on) disabled(); onClick { if (on) go(); true } }.padding(vertical = 4.dp),
                Arrangement.spacedBy(3.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
            ) { Glyph(glyph, if (on) c.fg else c.soft.copy(alpha = .6f), 21.dp); Say(name, size = 12.sp, color = if (on) c.fg else c.soft, weight = FontWeight.SemiBold, lines = 1) }
            place("back", "Back", on = tab?.canGoBack == true) { b.back() }
            place("rewind", "Rewind", tip = 1) { way.to(Screen.Rewind) }
            place("tabs", "Tabs, ${b.tabs.count { it.url.isNotEmpty() }}", "Tabs, ${b.tabs.count { it.url.isNotEmpty() }} open", tip = 2) { way.to(Screen.Tabs) }
            place("menu", "Menu", tip = 3) { way.menu = true }
        }
    }
}

private class Hint(val spot: Float, val title: String, val words: String)
private val Hints = listOf(
    Hint(.5f, "It’s all down here", "Tap the address to search or go somewhere else. The bar steps aside while you read."),
    Hint(.375f, "Lost something? Rewind.", "It brings back closed tabs, and pages you were halfway through typing on."),
    Hint(.625f, "Tabs can nap", "Your phone keeps a few awake. The rest open at the same spot when you tap them."),
    Hint(.875f, "Everything else", "Bookmarks, downloads and Settings are in the menu."),
)

/** Four short tips, once. Each points at a real button. */
@Composable
private fun Tip(way: Way) {
    val s = way.browser.settings
    val hint = Hints.getOrNull(s.tip) ?: return
    Column(Modifier.padding(horizontal = 14.dp)) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Navy).padding(22.dp, 20.dp, 14.dp, 8.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
            Say(hint.title, size = 18.sp, color = Color.White, weight = FontWeight.Bold)
            Say(hint.words, Modifier.padding(top = 6.dp, end = 8.dp), color = Color(0xFFD3E3F8))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Say("Tip ${s.tip + 1} of ${Hints.size}", Modifier.weight(1f), 13.sp, Color(0xFFB3C9E8))
                if (s.tip < Hints.lastIndex) Words("No more tips", color = Color(0xFFC9DBF5)) { s.tip = Hints.size }
                Spacer(Modifier.width(12.dp))
                Words(if (s.tip < Hints.lastIndex) "Next" else "Done", color = Gold) { s.tip += 1 }
            }
        }
        androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(26.dp)) {
            val x = size.width * hint.spot
            drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(x, 4.dp.toPx()); quadraticTo(x, size.height * .7f, x + 10.dp.toPx(), size.height) }, Gold,
                style = androidx.compose.ui.graphics.drawscope.Stroke(4.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round,
                    pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(1f, 9.dp.toPx()))))
        }
    }
}
