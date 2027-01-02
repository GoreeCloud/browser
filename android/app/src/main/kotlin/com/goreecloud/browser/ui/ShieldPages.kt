package com.goreecloud.browser.ui

import android.content.ClipData
import android.content.ClipboardManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.goreecloud.browser.core.BlockList
import com.goreecloud.browser.core.BlockLists
import com.goreecloud.browser.core.CleanLinks
import com.goreecloud.browser.core.Pages
import com.goreecloud.browser.core.objects
import org.json.JSONObject
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

private fun number(n: Int): String = NumberFormat.getIntegerInstance().format(n)
private fun times(n: Int, one: String, more: String = "${one}s") = "${number(n)} ${if (n == 1) one else more}"

/** A page of Browser's own that begins with its hills, like Settings. [high] leaves the clock out. */
@Composable
internal fun Scenic(
    title: String, onBack: () -> Unit, sub: String = "", high: Dp = 132.dp, trail: String = "M-10 480C100 462 220 488 400 466", pines: List<Pine> = listOf(Pine(334f, 428f, .9f), Pine(358f, 436f, 1.1f)),
    top: Dp = 0.dp, clear: Dp = high - 58.dp, art: DrawScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit,
) {
    val c = look; val scroll = rememberScrollState()
    val status = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().background(c.bg).aboveButtons().imePadding().verticalScroll(scroll)) {
        // The words grow with the phone's text size, and the hills grow with them.
        Box(Modifier.fillMaxWidth().heightIn(min = status + high).height(IntrinsicSize.Min)) {
            Landscape(c.dark, Modifier.matchParentSize(), trail, sun = Offset(312f, 120f), pines = pines, label = "Hills with a trail", extra = art)
            Canvas(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(40.dp)) {
                val w = size.width; val h = size.height
                drawPath(Path().apply { moveTo(0f, h); lineTo(0f, h * .45f); cubicTo(w * .28f, -h * .25f, w * .59f, h * .8f, w, h * .25f); lineTo(w, h); close() }, c.bg)
            }
            Row(Modifier.padding(start = 12.dp, end = 24.dp, top = status + 6.dp, bottom = clear), verticalAlignment = Alignment.CenterVertically) {
                Tap("back", "Back", color = Color.White, size = 25.dp, onClick = onBack)
                Column { Title(title, size = 29.sp, color = Color.White); if (sub.isNotEmpty()) Say(sub, color = Color(0xFFD6E6FB)) }
            }
        }
        Column(Modifier.align(Alignment.CenterHorizontally).widthIn(max = 640.dp).padding(start = 24.dp, end = 24.dp, top = top), content = content)
        Spacer(Modifier.height(24.dp).navigationBarsPadding())
    }
    Box(Modifier.fillMaxWidth().height(status).drawBehind { drawRect(c.bg, alpha = ((scroll.value / density - (high.value - 60)) / 40).coerceIn(0f, 1f)) })
}

@Composable
private fun Head(text: String, top: Dp = 14.dp) = Say(text, Modifier.padding(top = top, bottom = 6.dp).semantics { heading() }, 20.sp, weight = FontWeight.Bold)
@Composable
private fun Inset() = Line(Modifier.padding(start = 58.dp))

private val fence by lazy {
    (-6 until 400 step 26).joinToString("") { x -> val y = 474 - 5 * (Math.floorDiv(x, 26) and 1); "M$x ${y}v-34l6-7 6 7v34z" }.let(::path)
}

// ---- Protection

@Composable
internal fun ProtectionPage(way: Way) {
    val b = way.browser; val p = b.protection; val s = b.settings; val c = look
    val week = p.week()
    var fixing by remember { mutableStateOf(false) }
    val all = s.blockTrackers && s.cleanOpen && s.cleanShare && s.skipBetween && s.notices
    Scenic("Protection", { way.to(Screen.Settings) }, if (!p.up) "Protection is not ready." else if (all) "All quiet. Everything is on." else if (s.blockTrackers) "On. Some parts are off." else "Ads and trackers can load.", 162.dp,
        "M-10 494C100 486 220 498 400 490", listOf(Pine(352f, 428f, 1f)), art = { drawPath(fence, Color(0xFFF3F8FF)); drawLine(Color(0xFFF3F8FF), Offset(-10f, 452f), Offset(400f, 452f), 5f) }) {
        Opens("shield", Tone.Blue, "Ads and trackers", if (!s.blockTrackers) "Off" else if (!p.up) "Getting ready" else if (week.stopped == 0) "On every website" else "${number(week.stopped)} stopped this week") { way.to(Screen.Ads) }
        Inset()
        Opens("cut", Tone.Gold, "Clean links", if (!s.cleanOpen && !s.cleanShare && !s.skipBetween) "Off" else if (week.cleaned == 0) "Links lose what follows you" else "${times(week.cleaned, "link")} cleaned this week") { way.to(Screen.Links) }
        Inset()
        Opens("cookie", Tone.Sky, "Cookie notices", if (!s.notices && !s.nags) "Off" else if (!s.notices) "Only pop-ups are removed" else if (s.noticesNo) "Removed, and told no" else "Hidden") { way.to(Screen.Notices) }
        if (s.localSince > 0) { Inset(); Opens("layers", Tone.Blue, "Local copies", "Trying it out, from GoreeCloud Labs") { way.local = Screen.Protection; way.to(Screen.Local) } }
        Column(Modifier.padding(top = 22.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(c.field).padding(18.dp, 16.dp)) {
            Say("Something not working?", size = 16.sp, weight = FontWeight.Bold)
            Say("Turn protection off for one site. It stays on everywhere else.", Modifier.padding(top = 3.dp, bottom = 12.dp), color = c.soft)
            Wide("Fix a broken site", Modifier.fillMaxWidth(), c.pick, c.fg) { fixing = true }
        }
    }
    if (fixing) Which(way, "Which site is broken?", "Ads and trackers can load there until you turn protection back on.", "Then come back here, or tap the number in its address bar.", { !p.isFree(it) }, { fixing = false }) { p.free(it, keep = true) }
}

/** Asks for one of the sites that are open now, goes there and does what was asked. */
@Composable
private fun Which(way: Way, title: String, words: String, none: String, fits: (String) -> Boolean, onAway: () -> Unit, onPick: (String) -> Unit) = Rise(onAway) {
    val b = way.browser; val c = look
    val now = b.current?.takeIf { !it.private }
    val sites = (listOfNotNull(now) + b.tabs.filter { !it.private }).filter { it.url.isNotEmpty() && fits(it.url) }.distinctBy { Pages.site(it.url) }.take(6)
    Title(if (sites.isEmpty()) "Open the site first" else title, size = 22.sp)
    Say(if (sites.isEmpty()) none else words, Modifier.padding(top = 6.dp, bottom = 10.dp), 16.sp, c.soft)
    sites.forEach { tab ->
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button) { onAway(); b.select(tab); onPick(tab.url); way.page() }.padding(horizontal = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Glyph("sign", c.link); Say(Pages.site(tab.url), Modifier.weight(1f), 16.sp, weight = FontWeight.SemiBold); Glyph("next", c.soft, 20.dp)
        }
    }
    Wide("Close", Modifier.padding(top = 10.dp).fillMaxWidth(), c.pick, c.fg) { onAway() }
}

/** "today", "on Monday" or "on 3 December". */
private fun whenDay(day: Long): String {
    val now = LocalDate.now().toEpochDay(); val date = LocalDate.ofEpochDay(day)
    return when (now - day) { 0L -> "today"; 1L -> "yesterday"; in 2L..6L -> "on ${date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)}"; else -> "on ${date.dayOfMonth} ${date.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)}" }
}
private fun dayOf(at: Long) = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()

private val planks by lazy { listOf(path("M0 70c60-30 120-6 180-16s110-34 162-14v94H0z"), path("M0 104c70-12 150-4 210-8s90-10 132-6v44H0z")) }

/** The last seven days as a fence. The highest plank is the day with the most stopped. */
@Composable
private fun Week(days: List<Int>) {
    val c = look; val most = days.max().coerceAtLeast(1)
    val first = LocalDate.now().minusDays(6).dayOfWeek
    val names = List(7) { DayOfWeek.of((first.value - 1 + it) % 7 + 1) }
    val top = days.indices.maxBy { days[it] }
    val says = "Stopped each day this week. " + if (days.max() == 0) "Nothing yet" else "Most on ${names[top].getDisplayName(TextStyle.FULL, Locale.ENGLISH)}, ${number(days[top])}"
    val scale = LocalDensity.current.fontScale
    Box(Modifier.padding(top = 8.dp, bottom = 4.dp).fillMaxWidth().aspectRatio(342f / 134f).clip(RoundedCornerShape(26.dp)).clearAndSetSemantics { contentDescription = says }) {
        Canvas(Modifier.matchParentSize()) {
            drawRect(if (c.dark) Color(0xFF102647) else Color(0xFFCFE6FF))
            withTransform({ scale(size.width / 342f, size.height / 134f, Offset.Zero) }) {
                drawPath(planks[0], if (c.dark) Color(0xFF1D3F73) else Sky); drawPath(planks[1], if (c.dark) Color(0xFF17335F) else Color(0xFF3672BE))
                days.forEachIndexed { i, n ->
                    val x = 8f + i * 48; val y = 124f - 22 - 66f * n / most
                    drawPath(Path().apply { moveTo(x, 124f); lineTo(x, y); lineTo(x + 19, y - 14); lineTo(x + 38, y); lineTo(x + 38, 124f); close() }, if (i == 6) Gold else if (c.dark) Color(0xFFDCE8F8) else Color(0xFFF3F8FF))
                }
            }
        }
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 3.dp, end = 3.dp, bottom = 11.dp)) {
            names.forEach { Say(it.getDisplayName(TextStyle.NARROW, Locale.ENGLISH), Modifier.weight(1f), (13f * minOf(scale, 1.2f) / scale).sp, Navy, FontWeight.Bold, 1, TextAlign.Center) }
        }
    }
}

@Composable
internal fun AdsPage(way: Way) {
    val b = way.browser; val p = b.protection; val s = b.settings; val c = look
    val days = p.tally.week(p.today()).map { it.stopped }; val sum = days.sum()
    var adding by remember { mutableStateOf(false) }
    @Composable fun words(list: BlockList): String {
        val now = p.states[list.id]
        return when {
            !p.on(list) -> "Off"
            now == null -> "Getting ready"
            now.problem.isNotEmpty() && now.count == 0 -> if (now.problem == "no answer") "No answer from this address" else "This isn’t a list Browser can read"
            now.problem.isNotEmpty() && now.problem != "no answer" -> "The new copy was damaged. The last good one is in use"
            now.checked == 0L -> if (list.inside) "The copy that came with Browser" else "Fetching it"
            else -> "Updated " + whenDay(dayOf(now.checked))
        }
    }
    Scenic("Ads and trackers", { way.to(Screen.Protection) }, high = 106.dp, trail = "M-10 482C100 470 220 490 400 474", pines = listOf(Pine(350f, 446f, 1f), Pine(372f, 452f, 1.1f))) {
        Text(buildAnnotatedString {
            withStyle(SpanStyle(fontSize = 30.sp, fontWeight = FontWeight.Bold)) { append(number(sum)) }
            append("  stopped this week. Today, ${number(days.last())}.")
        }, color = c.fg, fontSize = 16.sp, lineHeight = 1.15.em, letterSpacing = 0.sp)
        Week(days)
        Flips("shield", Tone.Blue, "Block ads and trackers", if (s.blockTrackers) (if (p.free.isEmpty()) "On every website" else "On, except on ${times(p.free.size, "site")}") else "Everything can load", s.blockTrackers) { s.blockTrackers = it; b.apply(); p.tell(); if (it) p.refresh() }
        if (s.blockTrackers) {
            Head("Lists")
            BlockLists.inside.forEachIndexed { i, list -> if (i > 0) Inset(); Flips("check", Tone.Pale, list.name, words(list), p.on(list)) { p.flip(list, it) } }
            p.lists.filter { !it.inside }.forEach { list ->
                Inset()
                Row(Modifier.fillMaxWidth().heightIn(min = 68.dp).padding(vertical = 9.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Tile("lines", Tone.Pale); Label(list.name, words(list)); Tap("x", "Remove the list from ${list.name}") { p.remove(list) } }
            }
            Inset(); Opens("plus", Tone.Pale, "Add a list", "Paste its address") { adding = true }
            Say("Ads that come from the website itself, like those inside many videos, can’t be stopped this way.", Modifier.padding(top = 8.dp), 14.sp, c.soft)
            if (p.free.isNotEmpty()) {
                Head("Off on these sites", 22.dp)
                p.free.forEachIndexed { i, (site, day) ->
                    if (i > 0) Inset()
                    Row(Modifier.fillMaxWidth().heightIn(min = 68.dp).padding(vertical = 9.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Tile("sign", Tone.Gold); Label(site, "You turned it off ${whenDay(day)}"); Tap("x", "Protect $site again") { p.guard(site) } }
                }
            }
        }
    }
    if (adding) Rise({ adding = false }) {
        var address by remember { mutableStateOf("") }
        val good = BlockLists.own(address) != null
        Title("Add a list", size = 22.sp)
        Say("Browser reads lists of names, hosts files, and simple ad blocker lists. It looks for a new copy once a day.", Modifier.padding(top = 4.dp, bottom = 14.dp), color = c.soft)
        Entry(address, { address = it }, "Address", hint = "https://", options = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri))
        if (address.isNotBlank() && !good) Say("It needs https, unless it is on your home network.", Modifier.padding(top = 8.dp), 14.sp, c.soft)
        Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(10.dp)) { Wide("Cancel", Modifier.weight(1f), c.pick, c.fg) { adding = false }; Wide("Add it", Modifier.weight(1f), enabled = good) { p.add(address.trim()); adding = false } }
    }
}

// ---- Clean links

@Composable
private fun Strip(a: String, gone: String, good: Boolean) {
    val c = look
    Row(Modifier.fillMaxWidth().then(if (good) Modifier.shadow(8.dp, RoundedCornerShape(22.dp)) else Modifier).background(if (good) (if (c.dark) c.sheet else Color.White) else c.field, RoundedCornerShape(22.dp)).heightIn(min = 60.dp).padding(16.dp, 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Glyph(if (good) "lock" else "link", c.link, 20.dp)
        Text(buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(a) }
            if (gone.isNotEmpty()) withStyle(SpanStyle(c.soft, textDecoration = TextDecoration.LineThrough)) { append(gone) }
        }, Modifier.weight(1f), c.fg, fontSize = 16.sp, lineHeight = 1.35.em, letterSpacing = 0.sp)
    }
}

@Composable
internal fun LinksPage(way: Way) {
    val b = way.browser; val p = b.protection; val s = b.settings; val c = look
    val context = LocalContext.current
    var said by remember { mutableStateOf("") }
    Scenic("Clean links", { way.to(Screen.Protection) }, "A link should not know who you are.", 132.dp) {
        Column(Modifier.clearAndSetSemantics { contentDescription = "Example: the parts of a link that follow you are removed" }) {
            Strip("shop.example/boots", "?utm_source=mail &fbclid=9xK2", false)
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).background(Gold, CircleShape), Alignment.Center) { Glyph("cut", Navy, 21.dp, weight = 2f) }; Say("becomes", color = c.soft, weight = FontWeight.SemiBold)
            }
            Strip("shop.example/boots", "", true)
        }
        Head("Clean them", 24.dp)
        Flips("link", Tone.Blue, "When I open a page", "Before the website sees it", s.cleanOpen) { s.cleanOpen = it; p.tell() }
        Inset(); Flips("share", Tone.Sky, "When I copy or share", "For the person you send it to", s.cleanShare) { s.cleanShare = it }
        Inset(); Flips("next", Tone.Gold, "Skip the middleman", "Goes straight to the real page", s.skipBetween) { s.skipBetween = it; p.tell() }
        Row(Modifier.padding(top = 18.dp).fillMaxWidth().heightIn(min = 58.dp).clip(RoundedCornerShape(26.dp)).background(if (c.dark) c.pick else Navy).clickable(role = Role.Button) {
            val board = context.getSystemService(ClipboardManager::class.java)
            val text = board?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()?.trim().orEmpty()
            val clean = if (Pages.isWeb(text)) CleanLinks.clean(CleanLinks.direct(text)) else ""
            said = when { clean.isEmpty() -> "You haven’t copied a link yet."; clean == text -> "That link was clean already."; else -> { board?.setPrimaryClip(ClipData.newPlainText("Link", clean)); "Done. The clean link is ready to paste." } }
        }.padding(horizontal = 20.dp), Arrangement.spacedBy(13.dp), Alignment.CenterVertically) { Glyph("link", Gold, 23.dp, weight = 2f); Say("Clean a link I copied", size = 16.sp, color = Color.White, weight = FontWeight.Bold) }
        if (said.isNotEmpty()) Say(said, Modifier.padding(start = 4.dp, top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite }, 16.sp, weight = FontWeight.SemiBold)
        val n = p.week().cleaned
        Say("It all happens on this phone." + if (n > 0) " ${times(n, "link")} cleaned this week." else "", Modifier.padding(start = 4.dp, end = 4.dp, top = 14.dp), color = c.soft)
    }
}

// ---- Cookie notices

/** A small page, with a notice over it or without. */
@Composable
private fun Leaf(notice: Boolean) = Box(Modifier.size(142.dp, 168.dp).shadow(6.dp, RoundedCornerShape(20.dp)).clip(RoundedCornerShape(20.dp)).background(Color.White)) {
    Canvas(Modifier.fillMaxSize()) {
        val s = size.width / 142f
        withTransform({ scale(s, s, Offset.Zero) }) {
            drawRect(Color(0xFFF3E2C7), size = androidx.compose.ui.geometry.Size(142f, 64f))
            drawOval(Color(0xFFB9722D), Offset(22f, 10f), androidx.compose.ui.geometry.Size(98f, 58f))
            listOf(46f, 68f, 90f).forEach { drawLine(Color(0xFFF3E2C7), Offset(it - 6, 26f), Offset(it + 8, 46f), 6f) }
            drawRect(Color.White, Offset(0f, 64f), androidx.compose.ui.geometry.Size(142f, 104f))
            fun bar(y: Float, w: Float, tall: Float, color: Color) = drawRoundRect(color, Offset(13f, y), androidx.compose.ui.geometry.Size(w, tall), androidx.compose.ui.geometry.CornerRadius(tall / 2))
            bar(78f, 104f, 8f, Navy); bar(92f, 62f, 8f, Navy); listOf(112f to 116f, 124f to 108f, 136f to 92f).forEach { (y, w) -> bar(y, w, 5f, Color(0xFFD9DEE6)) }
            if (notice) {
                drawRoundRect(Color(0xFF3A4352), Offset(8f, 104f), androidx.compose.ui.geometry.Size(126f, 56f), androidx.compose.ui.geometry.CornerRadius(12f))
                drawRoundRect(Color.White, Offset(20f, 116f), androidx.compose.ui.geometry.Size(84f, 6f), androidx.compose.ui.geometry.CornerRadius(3f))
                drawRoundRect(Color(0xFF8C96A6), Offset(20f, 132f), androidx.compose.ui.geometry.Size(102f, 18f), androidx.compose.ui.geometry.CornerRadius(9f))
            }
        }
    }
}

@Composable
internal fun NoticesPage(way: Way) {
    val p = way.browser.protection; val s = way.browser.settings; val c = look
    var asking by remember { mutableStateOf(false) }
    Scenic("Cookie notices", { way.to(Screen.Protection) }, "Browser says no, so you don’t have to.", 132.dp) {
        Row(Modifier.padding(top = 8.dp, bottom = 18.dp).fillMaxWidth().clearAndSetSemantics { contentDescription = "Example: a page with a cookie notice over it becomes the same page without one" }, Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Leaf(true); Box(Modifier.size(44.dp).background(Gold, CircleShape), Alignment.Center) { Glyph("arrow", Navy, 22.dp, weight = 2.3f) }; Leaf(false)
        }
        Flips("cookie", Tone.Blue, "Remove cookie notices", if (!s.notices) "Every website shows its own" else if (p.noticing.isEmpty()) "On every website" else "On, except on ${times(p.noticing.size, "site")}", s.notices) { s.notices = it; p.tell() }
        if (s.notices) { Inset(); Flips("no", Tone.Sky, "Say no for me", if (s.noticesNo) "Only the needed ones stay" else "Notices are only hidden", s.noticesNo) { s.noticesNo = it; p.tell() } }
        Inset(); Flips("nags", Tone.Gold, "Remove other interruptions", "Newsletter and app pop-ups", s.nags) { s.nags = it; p.tell() }
        Say("Browser never agrees for you. What a website asks money or a sign-in for stays as it is.", Modifier.padding(top = 8.dp), 14.sp, c.soft)
        if (p.noticing.isNotEmpty()) {
            Head("Shown on these sites", 22.dp)
            p.noticing.forEachIndexed { i, (site, day) ->
                if (i > 0) Inset()
                Row(Modifier.fillMaxWidth().heightIn(min = 68.dp).padding(vertical = 9.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Tile("sign", Tone.Gold); Label(site, "You asked for it ${whenDay(day)}"); Tap("x", "Remove notices on $site again") { p.notices("https://$site/", show = false) } }
            }
        }
        Column(Modifier.padding(top = 18.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(c.field).padding(18.dp, 16.dp)) {
            Say("A page won’t scroll or open?", size = 16.sp, weight = FontWeight.Bold)
            Say("Show its notices again. Only on that site.", Modifier.padding(top = 3.dp, bottom = 12.dp), color = c.soft)
            Wide("Fix a broken site", Modifier.fillMaxWidth(), c.pick, c.fg) { asking = true }
        }
    }
    if (asking) Which(way, "Which site is broken?", "It shows its cookie notice and pop-ups again. Ads stay out.", "Then come back here.", { u -> p.noticing.none { it.first == Pages.site(u) } }, { asking = false }) { p.notices(it, show = true) }
}

// ---- GoreeCloud Labs

private val bottle by lazy { listOf(path("M-9-62h18v26L30-4a8 8 0 0 1-7 12h-46a8 8 0 0 1-7-12l21-32z"), path("M-16-14h32L25-3a5 5 0 0 1-4 8h-42a5 5 0 0 1-4-8z"), path("M-10-68h20a4 4 0 0 1 4 4v1a4 4 0 0 1-4 4h-20a4 4 0 0 1-4-4v-1a4 4 0 0 1 4-4z")) }
private fun DrawScope.bottle(x: Float, y: Float, s: Float, color: Color) = translate(x, y) { withTransform({ scale(s, s, Offset.Zero) }) { drawPath(bottle[0], Color(0xFFF3F8FF), .95f); drawPath(bottle[1], color); drawPath(bottle[2], Sky) } }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowRow(modifier: Modifier, spread: Arrangement.Horizontal, itemVerticalAlignment: Alignment.Vertical, content: @Composable FlowRowScope.() -> Unit) =
    androidx.compose.foundation.layout.FlowRow(modifier, spread, itemVerticalAlignment = itemVerticalAlignment, content = content)

/** What can be tried right now. A new one gets a name here, and a dot in Settings until someone has seen it. */
internal val Experiments = listOf("local")

@Composable
internal fun LabsPage(way: Way) {
    val b = way.browser; val p = b.protection; val s = b.settings; val c = look
    LaunchedEffect(Unit) { s.labsSeen = Experiments.joinToString(",") }
    Scenic("GoreeCloud Labs", { way.to(Screen.Settings) }, "Try it before it’s finished", 162.dp, "M-10 486C80 470 180 500 400 480", listOf(Pine(30f, 470f, .8f)), 16.dp, if (LocalDensity.current.fontScale > 1.15f) 140.dp else 104.dp, { bottle(278f, 462f, .84f, Gold); bottle(334f, 467f, .62f, Sky) }) {
        Say(if (Experiments.isEmpty()) "New ideas appear here first. Each one stays off until you turn it on." else "They work, but may slow or break a page. Turning one off puts everything back.", Modifier.padding(bottom = 16.dp), 16.sp, height = 1.5.em)
        val on = s.localSince > 0
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(c.field).padding(16.dp, 14.dp)) {
            Flips("layers", Tone.Blue, "Local copies", "Shared parts of websites come from this phone", on) { s.localSince = if (it) System.currentTimeMillis() else 0L; p.tell() }
            FlowRow(Modifier.fillMaxWidth().padding(start = 58.dp), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
                val days = p.today() - dayOf(s.localSince)
                Say(if (!on) "Off" else if (days < 1) "On since today" else "On for ${times(days.toInt(), "day")}", Modifier.padding(vertical = 6.dp), 14.sp, c.soft)
                Row {
                    Words("How it works") { way.local = Screen.Labs; way.to(Screen.Local) }
                    Spacer(Modifier.width(10.dp)); Words("Tell us") { way.idea = true; way.to(Screen.Report) }
                }
            }
        }
        if (on) Wide("Turn all of them off", Modifier.padding(top = 14.dp).fillMaxWidth(), c.pick, c.fg) { s.localSince = 0L; p.tell() }
        Spacer(Modifier.height(10.dp))
        Flips("bell", Tone.Pale, "Tell me about new ones", "A dot in Settings, no alert", s.labsDot) { s.labsDot = it }
    }
}

// ---- Local copies

private class Part(val name: String, val license: String, val size: Int)

@Composable
private fun parts(): List<Part> {
    val context = LocalContext.current
    return remember { runCatching { JSONObject(context.assets.open("extensions/shield/parts/parts.json").bufferedReader().use { it.readText() }).getJSONArray("parts").objects().map { Part(it.getString("name"), it.getString("license"), it.getInt("size")) } }.getOrDefault(emptyList()) }
}

@Composable
internal fun LocalPage(way: Way) {
    val b = way.browser; val p = b.protection; val s = b.settings; val c = look
    val kept = parts(); val on = s.localSince > 0
    Scenic("Local copies", { way.to(way.local) }, "Shared parts come from this phone", 132.dp, top = 8.dp) {
        Box(Modifier.fillMaxWidth().heightIn(min = 150.dp).clip(RoundedCornerShape(26.dp)).background(Color(0xFF17335F)).clearAndSetSemantics { contentDescription = "The shared parts of a website come from this phone, not from other companies" }) {
            Canvas(Modifier.matchParentSize()) {
                val x = size.width / 342f; val y = size.height / 150f
                withTransform({ scale(x, y, Offset.Zero) }) {
                    drawPath(path("M0 116c80-26 180 14 342-14v48H0z"), Color(0xFF0F2444))
                    drawPath(path("M84 66C130 40 200 40 250 66"), Gold, style = Stroke(5f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(.1f, 11f))))
                    drawPath(path("M250 48L292 22M262 52l40-6"), Color(0xFF8FA6C8), style = Stroke(2.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 6f))))
                }
            }
            Row(Modifier.fillMaxWidth().padding(20.dp, 36.dp, 20.dp, 14.dp), Arrangement.SpaceBetween) {
                listOf(Triple("phone", "This phone", true), Triple("file", "Website", false)).forEach { (glyph, name, here) ->
                    Column(Modifier.widthIn(min = 88.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(56.dp).background(if (here) Gold else Color.White, CircleShape).padding(if (here) 4.dp else 0.dp).background(Color.White, CircleShape), Alignment.Center) { Glyph(glyph, Navy, 25.dp, weight = 2f) }
                        Say(name, Modifier.padding(top = 14.dp), 14.sp, Color.White, FontWeight.Bold)
                    }
                }
            }
        }
        Say("Many websites load the same parts from a few big companies, who then see where you go. Browser keeps those parts here.", Modifier.padding(top = 14.dp, bottom = 6.dp), 16.sp, height = 1.5.em)
        if (on) Text(buildAnnotatedString {
            withStyle(SpanStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold)) { append(number(p.week().kept)) }
            withStyle(SpanStyle(c.soft)) { append(if (p.week().kept == 1) "  request stayed on this phone this week" else "  requests stayed on this phone this week") }
        }, Modifier.padding(bottom = 6.dp), c.fg, fontSize = 15.sp, letterSpacing = 0.sp)
        Flips("layers", Tone.Blue, "Use local copies", if (on) "On every website" else "Off", on) { s.localSince = if (it) System.currentTimeMillis() else 0L; p.tell() }
        if (on) { Inset(); Flips("shield", Tone.Sky, "Stop the rest too", "Parts that aren’t kept here. Can break pages", s.localStrict) { s.localStrict = it; p.tell() } }
        Inset(); Opens("file", Tone.Gold, "What is kept", "${times(kept.size, "part")}, %.1f MB. Each one checked".format(Locale.ENGLISH, kept.sumOf { it.size } / 1e6)) { way.to(Screen.Parts) }
    }
}

@Composable
internal fun PartsPage(way: Way) = Sheetless("What is kept", { way.to(Screen.Local) }, "Exact copies from their makers. Each one was checked against a published fingerprint, or against two sources, before it came into Browser.") {
    Column(Modifier.padding(24.dp, 12.dp)) {
        parts().groupBy { it.name }.forEach { (name, all) ->
            Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).semantics(mergeDescendants = true) { }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Say(name, Modifier.weight(1f), 16.sp, weight = FontWeight.SemiBold); Say("${all.first().license}, ${(all.maxOf { it.size } + 500) / 1000} KB", size = 14.sp, color = look.soft)
            }
            Line()
        }
    }
}
