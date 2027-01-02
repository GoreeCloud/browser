package com.goreecloud.browser.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*

import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goreecloud.browser.BuildConfig
import com.goreecloud.browser.core.DAY
import com.goreecloud.browser.core.Engines
import com.goreecloud.browser.data.CookieChoice
import com.goreecloud.browser.data.LookChoice
import com.goreecloud.ui.material3.GoreeScreenshotMode
import kotlin.math.abs
import kotlin.math.roundToInt

/** A setting, and the words someone might look for it by. */
private class Setting(val find: String, val body: @Composable () -> Unit)
private class Group(val title: String, val find: String, val all: List<Setting>)

internal enum class Tone { Blue, Sky, Gold, Pale }

@Composable
internal fun Tile(glyph: String, tone: Tone) {
    val (bg, fg) = when (tone) {
        Tone.Blue -> (if (look.dark) Color(0xFF24406B) else Navy) to Gold
        Tone.Sky -> Sky to Navy
        Tone.Gold -> Gold to Navy
        Tone.Pale -> look.pick to look.fg
    }
    Box(Modifier.size(44.dp).background(bg, RoundedCornerShape(15.dp)), Alignment.Center) { Glyph(glyph, fg, 23.dp, weight = 2f) }
}

@Composable
internal fun RowScope.Label(title: String, words: String) = Column(Modifier.weight(1f)) {
    Say(title, size = 16.5.sp, weight = FontWeight.SemiBold)
    Say(words, size = 14.sp, color = look.soft)
}

/** A setting that opens something. */
@Composable
internal fun Opens(glyph: String, tone: Tone, title: String, words: String, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 68.dp).clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button, onClick = onClick).padding(vertical = 9.dp),
    Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
) { Tile(glyph, tone); Label(title, words); Glyph("next", look.soft, 20.dp) }

/** A setting that is on or off. The whole row is the switch. */
@Composable
internal fun Flips(glyph: String, tone: Tone, title: String, words: String, on: Boolean, onFlip: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 68.dp).clip(RoundedCornerShape(20.dp)).toggleable(on, role = Role.Switch, onValueChange = onFlip).padding(vertical = 9.dp),
    Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
) {
    Tile(glyph, tone); Label(title, words)
    val c = look; val full = if (c.dark) Gold else Navy; val knob = if (c.dark) Navy else Gold
    Box(
        Modifier.size(54.dp, 32.dp).then(if (on) Modifier.background(full, CircleShape) else Modifier.border(2.dp, c.soft, CircleShape)).padding(horizontal = if (on) 5.dp else 7.dp),
        if (on) Alignment.CenterEnd else Alignment.CenterStart,
    ) { Box(Modifier.size(if (on) 22.dp else 18.dp).background(if (on) knob else c.soft, CircleShape), Alignment.Center) { if (on) Glyph("check", full, 14.dp, weight = 3.2f) } }
}

@Composable
private fun Tick(modifier: Modifier, size: Int) = Box(modifier.size(size.dp).background(Gold, CircleShape), Alignment.Center) { Glyph("check", Navy, (size * .64f).dp, weight = 3.1f) }

private const val PhoneTrail = "M-10 452C70 404 170 420 240 396S330 330 268 300S200 262 214 236"
private val UnderDiagonal = GenericShape { s, _ -> moveTo(s.width, 0f); lineTo(s.width, s.height); lineTo(0f, s.height); close() }

/** A small phone that shows what a look does. */
@Composable
private fun RowScope.MiniPhone(kind: LookChoice, on: Boolean, onClick: () -> Unit) = Column(
    Modifier.weight(1f).clip(RoundedCornerShape(28.dp)).clickable(role = Role.RadioButton, onClick = onClick).semantics(mergeDescendants = true) { selected = on }.padding(2.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    Box(Modifier.fillMaxWidth().height(162.dp).then(if (on) Modifier.border(3.dp, if (look.dark) Gold else Navy, RoundedCornerShape(30.dp)) else Modifier).padding(6.dp).clip(RoundedCornerShape(24.dp))) {
        val sun = Offset(292f, 196f)
        if (kind != LookChoice.Dark) Landscape(false, Modifier.fillMaxSize(), PhoneTrail, 640f, sun)
        if (kind != LookChoice.Light) Landscape(true, Modifier.fillMaxSize().then(if (kind == LookChoice.Phone) Modifier.clip(UnderDiagonal) else Modifier), PhoneTrail, 640f, sun)
        val night = Color(0xFF183056)
        Box(Modifier.align(Alignment.TopCenter).padding(9.dp, 12.dp).fillMaxWidth().height(16.dp).background(if (kind == LookChoice.Dark) night else Color.White, CircleShape))
        Box(Modifier.align(Alignment.BottomCenter).padding(9.dp).fillMaxWidth().height(18.dp).background(if (kind == LookChoice.Light) Color.White else night, CircleShape))
        if (on) Tick(Modifier.align(Alignment.TopEnd).padding(end = 8.dp, top = 38.dp), 26)
    }
    Say(when (kind) { LookChoice.Phone -> "Like my phone"; LookChoice.Light -> "Light"; LookChoice.Dark -> "Dark" }, Modifier.padding(top = 4.dp, bottom = 4.dp), 14.5.sp, weight = if (on) FontWeight.Bold else FontWeight.Medium, align = TextAlign.Center)
}

@Composable
private fun RowScope.EngineButton(letter: String, name: String, on: Boolean, onClick: () -> Unit) = Column(
    Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).clickable(role = Role.RadioButton, onClick = onClick).clearAndSetSemantics { selected = on; role = Role.RadioButton; contentDescription = "Search with $name"; onClick { onClick(); true } }.padding(vertical = 2.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    val c = look
    Box(Modifier.size(72.dp), Alignment.Center) {
        if (on) Box(Modifier.matchParentSize().border(3.dp, if (c.dark) Gold else Navy, CircleShape))
        Box(Modifier.size(60.dp).background(if (on) Sky else if (letter.isEmpty()) c.field else c.pick, CircleShape), Alignment.Center) {
            if (letter.isEmpty()) Glyph("plus", c.fg, 26.dp, weight = 2.2f) else Say(letter, size = 24.sp, color = if (on) Navy else c.fg, weight = FontWeight.Bold)
        }
        if (on) Tick(Modifier.align(Alignment.BottomEnd).padding(2.dp), 24)
    }
    val scale = LocalDensity.current.fontScale
    Say(name, Modifier.padding(top = 2.dp, bottom = 4.dp), (13.5f * minOf(scale, 1.15f) / scale).sp, weight = if (on) FontWeight.Bold else FontWeight.Medium, align = TextAlign.Center, lines = 1)
}

/** A slider with a few fixed stops. Dragging shows where it would land; letting go chooses it. */
@Composable
private fun Stops(name: String, names: List<String>, now: Int, onPick: (Int) -> Unit, modifier: Modifier, spots: List<Float>, content: @Composable BoxScope.(Int) -> Unit = { }, draw: DrawScope.(Int) -> Unit) {
    var held by remember { mutableStateOf<Int?>(null) }
    val at = held ?: now
    val pick by rememberUpdatedState(onPick)
    fun near(x: Float, width: Int) = spots.indices.minBy { abs(spots[it] * width - x) }
    Box(modifier
        .pointerInput(name) { detectTapGestures { pick(near(it.x, size.width)) } }
        .pointerInput(name) {
            detectHorizontalDragGestures({ held = near(it.x, size.width) }, { held?.let { pick(it) }; held = null }, { held = null }) { change, _ -> change.consume(); held = near(change.position.x, size.width) }
        }
        .semantics {
            contentDescription = name; stateDescription = names[at]
            progressBarRangeInfo = ProgressBarRangeInfo(at.toFloat(), 0f..names.lastIndex.toFloat(), names.size - 2)
            setProgress { pick(it.roundToInt().coerceIn(names.indices)); true }
        }) {
        Canvas(Modifier.matchParentSize()) { draw(at) }
        content(at)
    }
}

private val TextSizes = listOf(85 to "Small", 100 to "Normal", 120 to "Larger", 150 to "Largest")
private val Days = listOf(1 to "1 day", 7 to "7 days", 30 to "30 days", 90 to "90 days")
private fun spot(i: Int) = .06f + .88f * i / TextSizes.lastIndex

@Composable
private fun TextSize(now: Int, onPick: (Int) -> Unit) {
    val c = look; val full = if (c.dark) Gold else Navy
    Row(Modifier.fillMaxWidth().heightIn(min = 66.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Say("A", Modifier.clearAndSetSemantics { }, weight = FontWeight.Bold)
        Stops("Text on websites", TextSizes.map { it.second }, TextSizes.indexOfFirst { it.first == now }.coerceAtLeast(0), { onPick(TextSizes[it].first) }, Modifier.weight(1f).height(48.dp), TextSizes.indices.map(::spot)) { i ->
            val y = size.height / 2; val x = size.width * spot(i); val edge = 3.dp.toPx()
            drawLine(c.line, Offset(edge, y), Offset(size.width - edge, y), edge * 2, StrokeCap.Round)
            drawLine(full, Offset(edge, y), Offset(x, y), edge * 2, StrokeCap.Round)
            drawCircle(Navy, 15.dp.toPx(), Offset(x, y)); drawCircle(Gold, 11.dp.toPx(), Offset(x, y))
        }
        Say("A", Modifier.clearAndSetSemantics { }, 27.sp, weight = FontWeight.Bold)
    }
    Text("Websites will look like this.", Modifier.fillMaxWidth().padding(bottom = 8.dp).background(c.field, RoundedCornerShape(18.dp)).padding(16.dp, 12.dp), c.fg, fontSize = (17f * now / 100).sp, fontFamily = FontFamily.Serif, lineHeight = (24f * now / 100).sp)
}

private val trailLines by lazy {
    listOf(path("M0 70c60-30 120-6 180-16s110-34 162-14v78H0z"), path("M0 92c70-20 150-6 210-14s90-14 132-8v48H0z"), path("M24 62C60 40 90 28 124 34S180 66 224 58C260 52 280 26 318 30"))
}
private val trailDots = listOf(Offset(24f, 62f), Offset(124f, 34f), Offset(224f, 58f), Offset(318f, 30f))

/** How long Rewind keeps pages, as stops along a trail. */
@Composable
private fun DaysTrail(now: Int, onPick: (Int) -> Unit) {
    val c = look
    val line = remember { PathMeasure().apply { setPath(trailLines[2], false) } }
    val ends = remember { trailDots.map { d -> (0..300).map { line.length * it / 300 }.minBy { (line.getPosition(it) - d).getDistanceSquared() } } }
    val scale = LocalDensity.current.fontScale
    Stops("Keep my pages for", Days.map { it.second }, Days.indexOfFirst { it.first == now }.coerceAtLeast(0), { onPick(Days[it].first) },
        Modifier.fillMaxWidth().aspectRatio(342f / 118f).clip(RoundedCornerShape(26.dp)), trailDots.map { it.x / 342f }, content = { i ->
            Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 6.dp).clearAndSetSemantics { }) {
                Days.forEachIndexed { k, d -> Say(d.second, Modifier.weight(1f), (13.5f * minOf(scale, 1.2f) / scale).sp, Color.White, if (k == i) FontWeight.Bold else FontWeight.SemiBold, 1, TextAlign.Center) }
            }
        }) { i ->
        drawRect(if (c.dark) Color(0xFF102647) else Color(0xFFCFE6FF))
        withTransform({ scale(size.width / 342f, size.height / 118f, Offset.Zero) }) {
            drawPath(trailLines[0], if (c.dark) Color(0xFF1D3F73) else Sky); drawPath(trailLines[1], if (c.dark) Color(0xFF17335F) else Color(0xFF3672BE))
            val dots = Stroke(5f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(1f, 11f)))
            val walked = Path().also { line.getSegment(0f, ends[i], it, true) }
            val ahead = Path().also { line.getSegment(ends[i], line.length, it, true) }
            drawPath(ahead, if (c.dark) Color(0xFF6F8DBF) else Color.White, style = dots); drawPath(walked, if (c.dark) Gold else Navy, style = dots)
            trailDots.forEachIndexed { k, d -> drawCircle(Navy, if (k == i) 15f else 8f, d); drawCircle(if (k == i) Gold else Color.White, if (k == i) 11f else 4f, d) }
        }
    }
}

/** What the engine's date says about it. */
internal fun engineAge(): String {
    val built = runCatching { java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).parse(BuildConfig.ENGINE.substringAfterLast('.').take(8))!!.time }.getOrDefault(0L)
    val age = ((System.currentTimeMillis() - built) / DAY).coerceAtLeast(0)
    return "$age ${if (age == 1L) "day" else "days"} old. " + when { age <= 35 -> "Up to date"; age <= 60 -> "Getting old"; else -> "Too old, please update" }
}

@Composable
internal fun SettingsPage(way: Way) {
    val b = way.browser; val s = b.settings; val c = look
    var search by remember { mutableStateOf("") }
    var sheet by remember { mutableStateOf("") }
    var fewer by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(search.isEmpty()) { if (search.isNotEmpty()) way.settings.scrollTo(0) }
    BackHandler { if (search.isNotEmpty()) search = "" else way.page() }
    fun keep(days: Int) { s.rewindDays = days; b.apply() }
    val shots = way.screenshots.choices
    val groups = listOf(
        Group("Look", "theme appearance", listOf(
            Setting("dark light night day phone color colour") {
                Row(Modifier.padding(vertical = 6.dp).selectableGroup(), Arrangement.spacedBy(6.dp)) { LookChoice.entries.forEach { kind -> MiniPhone(kind, kind == s.look) { s.look = kind; b.apply() } } }
            },
            Setting("bigger smaller text size font zoom letters websites") {
                Row(Modifier.fillMaxWidth().heightIn(min = 62.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Tile("letters", Tone.Pale); Label("Text on websites", TextSizes.find { it.first == s.textPercent }?.second ?: "Normal") }
                TextSize(s.textPercent) { s.textPercent = it; b.apply() }
            },
            Setting("frosted glass blur see through bars solid") { Flips("glass", Tone.Pale, "Frosted glass", "See the page through the bars", s.glass) { s.glass = it } },
        )),
        Group("Search", "engine find", listOf(
            Setting("startpage brave duckduckgo mojeek goreecloud own server default") {
                val now = b.engine.id
                Row(Modifier.padding(top = 4.dp, bottom = 8.dp).selectableGroup()) {
                    // GoreeCloud Search is first. Without a server it asks for one, and Startpage searches until then.
                    val mine = Engines.own(s.searchServer) != null
                    EngineButton(if (mine) "G" else "", "GoreeCloud", now == Engines.OWN) { if (mine && now != Engines.OWN) s.engine = Engines.OWN else sheet = "engine" }
                    listOf("startpage" to "Startpage", "brave" to "Brave").forEach { (id, name) -> EngineButton(name.take(1), name, now == id) { s.engine = id } }
                    if (now == "mojeek") EngineButton("M", "Mojeek", true) { sheet = "engine" } else EngineButton("D", "DuckDuckGo", now == "duckduckgo") { s.engine = "duckduckgo" }
                }
            },
            Setting("live suggestions typing letters send") {
                Flips("lines", Tone.Pale, "Live suggestions", if (b.engine.suggest == null) "${b.engine.name} doesn’t offer them" else "Sends each letter to ${b.engine.name}", s.liveSuggestions) { s.liveSuggestions = it }
            },
        )),
        Group("Rewind", "history", listOf(
            Setting("days keep pages trail how long moments delete") {
                Say("Keep my pages for ${Days.find { it.first == s.rewindDays }?.second ?: "30 days"}, encrypted on this phone.", Modifier.padding(bottom = 8.dp), color = c.soft)
                // Fewer days delete older pages for good, so that asks first.
                DaysTrail(s.rewindDays) { days ->
                    val edge = System.currentTimeMillis() - days * DAY
                    if (days < s.rewindDays && b.moments.any { it.at < edge }) fewer = days else keep(days)
                }
            },
            Setting("forget everything clear delete history") { Opens("rewind", Tone.Blue, "Forget everything", "Clears Rewind and today’s trail") { sheet = "forget" } },
        )),
        Group("Privacy", "private data", listOf(
            Setting("cookie notices banner consent pop-ups newsletter block trackers ads tracking protection ad blocker steven black oisd lists clean links") {
                val n = b.protection.week().stopped
                Opens("shield", Tone.Blue, "Protection", if (!s.blockTrackers) "Ads and trackers can load" else if (n == 0) "Ads, trackers and cookie notices" else "%,d stopped this week".format(n)) { way.to(Screen.Protection) }
            },
            Setting("location gps permission where") { Flips("pin", Tone.Sky, "Location", if (s.askLocation) "Sites have to ask every time" else "Every site is told no", s.askLocation) { s.askLocation = it } },
            Setting("clear cookies leave sign out data last tab") {
                Flips("cookie", Tone.Gold, "Clear cookies when I leave", "After the last tab closes. Signs you out", s.cookies == CookieChoice.WhenTabsClose) { s.cookies = if (it) CookieChoice.WhenTabsClose else CookieChoice.WhenAsked }
            },
            Setting("clear cookies now sign out site data") { Opens("sweep", Tone.Blue, "Clear cookies now", "Signs you out of every website") { sheet = "clear" } },
            Setting("screenshots private tabs recording capture") { Flips("mask", Tone.Sky, "Screenshots in private tabs", if (s.privateScreenshots) "Allowed" else "Blocked", s.privateScreenshots) { s.privateScreenshots = it } },
            Setting("other screenshots recording recent apps capture") {
                Opens("shot", Tone.Gold, "Other screenshots", when (shots.app) { GoreeScreenshotMode.Always -> "Always allowed"; GoreeScreenshotMode.UntilLeaving -> "Allowed until you leave"; GoreeScreenshotMode.Block -> "Blocked" }) { way.to(Screen.Screenshots) }
            },
        )),
        Group("Home screen", "widget launcher", listOf(
            Setting("widget trail names show hide page titles") {
                val stop = b.visits.firstOrNull()?.title ?: "Your trail starts here"
                Box(Modifier.padding(vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp)).clearAndSetSemantics { contentDescription = "The widget, as others see it" }) {
                    Landscape(c.dark, Modifier.matchParentSize(), "M-10 446C80 428 200 456 400 430", sun = Offset(330f, 196f), pines = listOf(Pine(60f, 440f, .8f), Pine(330f, 430f, .6f), Pine(352f, 438f, .8f)))
                    Column(Modifier.padding(top = 48.dp).fillMaxWidth().background(if (c.dark) Color(0xFF102647) else Navy).padding(18.dp, 9.dp)) {
                        Say("Pick up here", size = 13.sp, color = Gold, weight = FontWeight.Bold)
                        Say(if (s.widgetNames) stop else "Your trail is hidden", size = 16.sp, color = Color.White, weight = FontWeight.SemiBold, lines = 1)
                    }
                }
                Flips("eye", Tone.Pale, "Show page names on the widget", "Others can see your home screen", s.widgetNames) { s.widgetNames = it; b.onChange() }
            },
        )),
        Group("More", "", listOf(
            Setting("ai artificial intelligence openrouter server") { Opens("spark", Tone.Gold, "AI", "Off unless you connect your own") { way.to(Screen.Ai) } },
            Setting("downloads files folder") { Opens("down", Tone.Sky, "Downloads", "Saved in your Downloads folder") { way.to(Screen.Downloads) } },
            Setting("goreecloud labs experiments experimental try new features local copies decentraleyes") {
                val new = s.labsDot && Experiments.any { it !in s.labsSeen.split(',') }
                Box {
                    Opens("flask", Tone.Blue, "GoreeCloud Labs", if (new) "Something new to try" else "Try it before it’s finished") { way.to(Screen.Labs) }
                    if (new) Box(Modifier.padding(start = 36.dp, top = 8.dp).size(14.dp).background(Gold, CircleShape).border(2.dp, c.bg, CircleShape))
                }
            },
            Setting("help answers questions tips") { Opens("help", Tone.Blue, "Help", "Answers, and the tips again") { way.to(Screen.Help) } },
            Setting("report problem suggest idea bug") { Opens("flag", Tone.Gold, "Report or suggest", "You see exactly what is sent") { way.idea = false; way.to(Screen.Report) } },
            Setting("about version update engine license") {
                Row(Modifier.padding(top = 14.dp).fillMaxWidth().heightIn(min = 80.dp).clip(RoundedCornerShape(24.dp)).clickable(role = Role.Button) { way.to(Screen.About) }.semantics(mergeDescendants = true) { }, Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                    Box(Modifier.clearAndSetSemantics { }) { Mark(68.dp) }
                    Column(Modifier.weight(1f)) { Say("About Browser", size = 18.sp, weight = FontWeight.Bold); Say("Version ${BuildConfig.VERSION_NAME}. Engine is ${engineAge()}", color = c.soft) }
                    Glyph("next", c.soft, 20.dp)
                }
            },
        )),
    )
    val words = search.trim().lowercase().split(' ').filter { it.isNotEmpty() }
    val found = groups.map { g -> g to g.all.filter { r -> words.all { w -> w in g.title.lowercase() || w in g.find || w in r.find } } }.filter { it.second.isNotEmpty() }
    val scroll = way.settings
    val status = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Column(Modifier.fillMaxSize().background(c.bg).aboveButtons().imePadding().verticalScroll(scroll)) {
        Box(Modifier.fillMaxWidth()) {
            Landscape(c.dark, Modifier.fillMaxWidth().height(status + 160.dp), "M-10 456C100 430 220 466 400 436", sun = Offset(312f, 120f), pines = listOf(Pine(330f, 408f, 1f), Pine(356f, 416f, 1.2f)), label = "Hills with a trail")
            Canvas(Modifier.padding(top = status + 121.dp).fillMaxWidth().height(40.dp)) {
                val w = size.width; val h = size.height
                drawPath(Path().apply { moveTo(0f, h); lineTo(0f, h * .45f); cubicTo(w * .28f, -h * .25f, w * .59f, h * .8f, w, h * .25f); lineTo(w, h); close() }, c.bg)
            }
            Row(Modifier.padding(start = 12.dp, end = 24.dp, top = status + 8.dp), verticalAlignment = Alignment.CenterVertically) { Tap("back", "Back", color = Color.White, size = 25.dp) { way.page() }; Title("Settings", size = 31.sp, color = Color.White) }
            Row(Modifier.padding(start = 24.dp, end = 24.dp, top = status + 92.dp).fillMaxWidth().shadow(10.dp, CircleShape).background(c.bar, CircleShape).heightIn(min = 54.dp).padding(start = 18.dp, end = 4.dp), Arrangement.spacedBy(11.dp), Alignment.CenterVertically) {
                Glyph("search", c.link, 21.dp, weight = 2.1f)
                BasicTextField(search, { search = it }, Modifier.weight(1f).semantics { contentDescription = "Find a setting" }, textStyle = TextStyle(c.fg, 16.sp), singleLine = true, cursorBrush = SolidColor(c.link), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search)) { inner ->
                    Box(Modifier.padding(vertical = 14.dp)) { if (search.isEmpty()) Say("Find a setting, like “bigger text”", Modifier.clearAndSetSemantics { }, 16.sp, c.soft, lines = 1); inner() }
                }
                if (search.isNotEmpty()) Tap("x", "Clear") { search = "" }
            }
        }
        Column(Modifier.align(Alignment.CenterHorizontally).widthIn(max = 640.dp).padding(horizontal = 24.dp)) {
            found.forEach { (g, all) ->
                Say(g.title, Modifier.padding(top = 26.dp, bottom = 6.dp).semantics { heading() }, 20.sp, weight = FontWeight.Bold)
                all.forEachIndexed { i, r ->
                    if (i > 0 && (g.title == "Privacy" || (g.title == "More" && i < 5))) Line(Modifier.padding(start = 58.dp))
                    r.body()
                }
            }
            if (found.isEmpty()) Say("No setting matches. Try another word, or look in Help.", Modifier.padding(vertical = 26.dp), 16.sp, c.soft)
        }
        Spacer(Modifier.height(24.dp).navigationBarsPadding())
    }
    // Once the hills are gone, the clock keeps a quiet strip to itself.
    Box(Modifier.fillMaxWidth().height(status).drawBehind { drawRect(c.bg, alpha = ((scroll.value / density - 100) / 40).coerceIn(0f, 1f)) })
    Choices(way, sheet) { sheet = "" }
    fewer?.let { days ->
        Rise({ fewer = null }) {
            Title("Delete pages older than ${Days.find { it.first == days }?.second}?", size = 22.sp)
            Say("Rewind can’t bring them back afterwards. Your open tabs and bookmarks stay.", Modifier.padding(top = 6.dp, bottom = 16.dp), 16.sp, c.soft)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Wide("Keep them", Modifier.weight(1f), c.pick, c.fg) { fewer = null }; Wide("Delete", Modifier.weight(1f)) { keep(days); fewer = null } }
        }
    }
}
