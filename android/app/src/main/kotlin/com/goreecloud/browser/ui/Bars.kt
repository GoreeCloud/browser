package com.goreecloud.browser.ui

import android.accessibilityservice.AccessibilityServiceInfo
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goreecloud.browser.core.Pages
import com.goreecloud.browser.engine.Tab
import com.goreecloud.ui.material3.GoreeGlassDensity
import com.goreecloud.ui.material3.GoreeGlassSurface

/** The room a website leaves for the bar at the top: 6 above it, 56 for the bar and 10 below. */
internal val TopRoom = 72.dp
private val NavTall = 68.dp

/** How far the bar at the bottom reaches up from the edge of the screen. */
internal val navRoom: Dp @Composable get() = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + NavTall + 10.dp

/** Three navigation buttons get a strip of their own, so nothing scrolls under them. A thin gesture line may float. */
@Composable
internal fun BoxScope.ButtonStrip(color: Color) {
    val tall = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    if (tall > 30.dp) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(tall).background(color))
}

@Composable
internal fun Modifier.navPlace(): Modifier = navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 10.dp).widthIn(max = 560.dp)

/**
 * True while something reads the screen aloud or in braille. The bars then stay where they are: people find their way
 * by them, and the engine lists the last lines of a page only while the bars are there.
 */
@Composable
internal fun screenReader(): Boolean {
    val manager = LocalContext.current.getSystemService(AccessibilityManager::class.java) ?: return false
    fun reads() = manager.isTouchExplorationEnabled || manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_SPOKEN or AccessibilityServiceInfo.FEEDBACK_BRAILLE).isNotEmpty()
    var on by remember { mutableStateOf(reads()) }
    DisposableEffect(manager) {
        val touch = AccessibilityManager.TouchExplorationStateChangeListener { on = reads() }
        val any = AccessibilityManager.AccessibilityStateChangeListener { on = reads() }
        manager.addTouchExplorationStateChangeListener(touch); manager.addAccessibilityStateChangeListener(any)
        onDispose { manager.removeTouchExplorationStateChangeListener(touch); manager.removeAccessibilityStateChangeListener(any) }
    }
    return on
}

/** A floating bar. It is frosted over Browser's own pages, and solid over websites: they are drawn apart, so glass cannot see them. */
@Composable
private fun Floating(glass: Boolean, color: Color, modifier: Modifier, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    if (glass) GoreeGlassSurface(modifier, shape, GoreeGlassDensity.Bar, 12.dp) { content() }
    else Box(modifier.shadow(12.dp, shape).clip(shape).background(color)) { content() }
}

/** The address, always at the top. */
@Composable
internal fun TopBar(way: Way, tab: Tab?, awake: Boolean, modifier: Modifier = Modifier) {
    val private = tab?.private == true
    val page = tab != null && tab.url.isNotEmpty()
    val c = if (private) Dark else look
    val lit = page && tab.problem == null && way.browser.settings.tip == 0
    val glass = !page && !private
    Floating(glass, if (lit) c.pick else c.bar, modifier.statusBarsPadding().padding(start = 12.dp, end = 12.dp, top = 6.dp).widthIn(max = 560.dp).fillMaxWidth()) {
      Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
          val ask = if (private) "Search privately" else "Search or type an address"
          val state = when { !page -> ""; tab.problem != null -> "Didn’t open"; tab.loading -> "Loading"; tab.secure -> "Secure"; else -> "Not secure" }
          Row(
              Modifier.weight(1f).heightIn(min = 56.dp).clickable(role = Role.Button) { way.typing = true }.clearAndSetSemantics {
                  contentDescription = if (page) "$state. ${Pages.site(tab.url)}. Change address" else ask
                  role = Role.Button
                  if (page && tab.loading) progressBarRangeInfo = ProgressBarRangeInfo(tab.progress / 100f, 0f..1f)
                  onClick { way.typing = true; true }
              }.padding(start = 18.dp, end = 8.dp), Arrangement.spacedBy(11.dp), Alignment.CenterVertically,
          ) {
              if (page) Sign(tab, c.link, c.bar, awake) else Glyph(if (private) "mask" else "search", c.link, 21.dp, weight = 2.1f)
              Say(if (page) Pages.site(tab.url) else ask, Modifier.weight(1f), 16.sp, if (page) c.fg else c.soft, if (page) FontWeight.SemiBold else FontWeight.Medium, lines = 1)
              if (page && !tab.secure && !tab.loading && tab.problem == null) Say("Not secure", size = 12.sp, color = c.soft, lines = 1)
          }
          if (page && tab.blocked.isNotEmpty()) Box(
              Modifier.padding(end = 4.dp).heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).clickable(role = Role.Button) { way.blocked = true }
                  .clearAndSetSemantics { contentDescription = "${tab.blocked.size} ads and trackers blocked here. See them"; role = Role.Button; onClick { way.blocked = true; true } }.padding(horizontal = 4.dp), Alignment.Center,
          ) {
              Row(Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(20.dp)).background(c.pick).padding(horizontal = 12.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                  Glyph("receipt", c.fg, 18.dp); Say("${tab.blocked.size}", color = c.fg, weight = FontWeight.Bold)
              }
          } else if (!page && !private) { Tap("mask", "New private tab", color = c.fg, size = 21.dp) { way.newTab(private = true) }; Spacer(Modifier.width(4.dp)) }
          else if (page) Spacer(Modifier.width(8.dp))
      }
    }
}

/** Back, Forward, Home, Tabs and Menu. [on] is the one that is open now. */
@Composable
internal fun NavBar(way: Way, tab: Tab?, modifier: Modifier = Modifier, glass: Boolean, on: String = "", private: Boolean = tab?.private == true) {
    val b = way.browser
    val c = if (private) Dark else look
    // While a tip is open, the place it talks about is lit.
    val tip = if (way.screen == Screen.Page && tab != null && tab.url.isNotEmpty() && tab.problem == null) b.settings.tip else -1
    // Five names share the width of a phone, so they grow with the text size only as far as they fit.
    val scale = LocalDensity.current.fontScale
    val size = (11.5f * minOf(scale, 1.25f) / scale).sp
    Floating(glass && !private, c.bar, modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(6.dp).semantics { isTraversalGroup = true }) {
            @Composable fun place(name: String, said: String = name, can: Boolean = true, lit: Boolean = false, go: () -> Unit, picture: @Composable (Color) -> Unit) = Column(
                Modifier.weight(1f).heightIn(min = 56.dp).clip(RoundedCornerShape(20.dp)).background(if (lit) c.pick else Color.Transparent).clickable(can, role = Role.Button, onClick = go)
                    .clearAndSetSemantics { contentDescription = said; role = Role.Button; if (!can) disabled(); if (on == name) selected = true; onClick { if (can) go(); true } }.padding(vertical = 4.dp),
                Arrangement.spacedBy(3.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
            ) {
                val ink = if (can) c.fg else c.fg.copy(alpha = .45f)
                Box(Modifier.height(25.dp), Alignment.Center) { picture(ink) }
                Say(name, size = size, color = ink, weight = FontWeight.SemiBold, lines = 1)
            }
            place("Back", can = way.canGoBack, go = { way.menu = false; way.back() }) { Glyph("back", it, 23.dp) }
            place("Forward", can = way.screen == Screen.Page && tab?.canGoForward == true, go = { way.menu = false; b.forward() }) { Glyph("next", it, 23.dp) }
            place("Home", lit = on == "Home" || tip == 1, go = { way.goHome() }) { Glyph("home", it, 23.dp) }
            val open = b.tabs.count { it.url.isNotEmpty() && it.private == private }
            place("Tabs", "Tabs, $open open", lit = tip == 2, go = { way.to(Screen.Tabs) }) {
                Box(Modifier.size(25.dp, 23.dp).border(2.dp, it, RoundedCornerShape(8.dp)), Alignment.Center) { Say(if (open > 99) "∞" else "$open", size = ((if (open > 9) 11 else 12) / scale).sp, color = it, weight = FontWeight.Bold, lines = 1, height = 1.sp * (12 / scale)) }
            }
            place("Menu", lit = on == "Menu" || tip == 3, go = { way.menu = !way.menu }) { Glyph("menu", it, 23.dp) }
        }
    }
}

/** The toolbar of Tabs: New tab, New private tab, Close all and Group tabs. It takes the place of the bar there. */
@Composable
internal fun TabsBar(modifier: Modifier, private: Boolean, any: Boolean, onNew: () -> Unit, onPrivate: () -> Unit, onClose: () -> Unit, onGroup: () -> Unit) {
    val c = if (private) Dark else look
    val scale = LocalDensity.current.fontScale
    val size = (11.5f * minOf(scale, 1.15f) / scale).sp
    Floating(!private, c.bar, modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(6.dp).semantics { isTraversalGroup = true }) {
            @Composable fun place(name: String, said: String, wide: Float, can: Boolean, go: () -> Unit, picture: @Composable (Color) -> Unit) = Column(
                Modifier.weight(wide).heightIn(min = 56.dp).clip(RoundedCornerShape(20.dp)).clickable(can, role = Role.Button, onClick = go)
                    .clearAndSetSemantics { contentDescription = said; role = Role.Button; if (!can) disabled(); onClick { if (can) go(); true } }.padding(vertical = 4.dp),
                Arrangement.spacedBy(3.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
            ) {
                val ink = if (can) c.fg else c.fg.copy(alpha = .45f)
                Box(Modifier.height(25.dp), Alignment.Center) { picture(ink) }
                Say(name, size = size, color = ink, weight = FontWeight.SemiBold, lines = 1)
            }
            place("New tab", if (private) "New private tab here" else "New tab", 1f, true, onNew) { Box(Modifier.size(34.dp, 25.dp).background(Gold, RoundedCornerShape(13.dp)), Alignment.Center) { Glyph("plus", Navy, 21.dp, weight = 2.6f) } }
            place("New private tab", "New private tab", 1.28f, true, onPrivate) { Glyph("mask", it, 23.dp) }
            place("Close all", "Close all", .9f, any, onClose) { Glyph("shut", it, 23.dp) }
            place("Group tabs", "Group tabs", 1f, any, onGroup) { Glyph("group", it, 23.dp) }
        }
    }
}

private class Hint(val spot: Float, val title: String, val words: String)
private val Hints = listOf(
    Hint(.5f, "It starts up here", "Tap the address to search or go somewhere else. Both bars step aside while you read."),
    Hint(.5f, "Home keeps today’s trail", "Every page of today is on it. Tap one to pick up where you were."),
    Hint(.7f, "Tabs can nap", "Your phone keeps a few awake. The rest open at the same spot when you tap them. New tab is there too."),
    Hint(.9f, "Lost something? Rewind.", "It’s first in the menu. It brings back closed tabs, and pages you were halfway through typing on."),
)

/** Four short tips, once. Each points at a real button. */
@Composable
internal fun BoxScope.Tip(way: Way) {
    val s = way.browser.settings
    val hint = Hints.getOrNull(s.tip) ?: return
    val top = s.tip == 0
    @Composable fun pointer() = Canvas(Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(26.dp)) {
        val x = size.width * hint.spot; val a = if (top) size.height - 4.dp.toPx() else 4.dp.toPx(); val b = if (top) 0f else size.height
        drawPath(Path().apply { moveTo(x, a); quadraticTo(x, a + (b - a) * .7f, x + 10.dp.toPx(), b) }, Gold, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(1f, 9.dp.toPx()))))
    }
    Column(if (top) Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 62.dp).widthIn(max = 560.dp) else Modifier.align(Alignment.BottomCenter).aboveButtons().padding(bottom = navRoom).widthIn(max = 560.dp)) {
        if (top) pointer()
        Column(Modifier.padding(horizontal = 24.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Navy).padding(22.dp, 20.dp, 14.dp, 8.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
            Say(hint.title, size = 18.sp, color = Color.White, weight = FontWeight.Bold)
            Say(hint.words, Modifier.padding(top = 6.dp, end = 8.dp), color = Color(0xFFD3E3F8))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Say("Tip ${s.tip + 1} of ${Hints.size}", Modifier.weight(1f), 13.sp, Color(0xFFB3C9E8))
                if (s.tip < Hints.lastIndex) Words("No more tips", color = Color(0xFFC9DBF5)) { s.tip = Hints.size }
                Spacer(Modifier.width(12.dp))
                Words(if (s.tip < Hints.lastIndex) "Next" else "Done", color = Gold) { s.tip += 1 }
            }
        }
        if (!top) pointer()
    }
}
