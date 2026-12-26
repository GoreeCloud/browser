package com.goreecloud.browser.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.goreecloud.browser.core.*
import java.util.Calendar

// ---- Home: today's trail

internal const val Winding = "M340 296C340 350 300 345 195 345S50 340 50 390C50 440 90 437 195 437S340 435 340 482C340 535 300 536 195 536S50 540 50 594"
internal val Turns = listOf(Offset(340f, 296f), Offset(50f, 390f), Offset(340f, 482f), Offset(50f, 594f))
/** The scene begins this far down, so the hills stand clear of the bar at the top. */
private const val Down = 62f
private fun skyOf(dark: Boolean) = if (dark) Color(0xFF0B1A33) else Color(0xFFCFE6FF)
private fun paleOf(dark: Boolean) = if (dark) Color(0xFFC9DBF5) else Color(0xFF23436F)

@Composable
internal fun HomePage(way: Way) {
    val b = way.browser
    val now = System.currentTimeMillis()
    val today = remember(b.visits) { Trail.today(b.visits, now) }
    val stops = today.take(Trail.STOPS).reversed()
    val c = look
    BoxWithConstraints(Modifier.fillMaxSize().background(skyOf(c.dark))) {
        // The drawing is 390 by 844. It keeps its shape and sits at the bottom, where the bar is.
        val scale = maxOf(maxWidth.value / 390f, maxHeight.value / 844f)
        val left = (maxWidth.value - 390 * scale) / 2
        val top = maxHeight.value - 844 * scale
        Landscape(c.dark, Modifier.align(Alignment.BottomCenter).fillMaxWidth().requiredHeight(((844 - Down) * scale).dp), Winding, 844f - Down, Offset(318f, 168f), clouds = false, faint = stops.isEmpty(),
            pines = listOf(Pine(196f, 268f, .7f), Pine(222f, 274f, .9f), Pine(330f, 640f, 1.2f), Pine(292f, 662f, 1f), Pine(150f, 650f, .9f)), label = "A trail winding down blue hills")
        Column(Modifier.statusBarsPadding().padding(start = 24.dp, end = 24.dp, top = TopRoom + 6.dp)) {
            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            Title(if (stops.isNotEmpty()) "Today’s trail" else if (hour < 12) "Good morning" else if (hour < 18) "Good afternoon" else "Good evening", size = 28.sp, color = if (c.dark) Color.White else Navy)
            Say(if (stops.isEmpty()) "A fresh trail. It clears every night at midnight." else "${count(today.size, "stop")} so far. It clears at midnight.", Modifier.padding(top = 3.dp), color = paleOf(c.dark), weight = FontWeight.Medium)
        }
        val list = if (stops.isEmpty()) listOf(null) else stops
        list.forEachIndexed { i, visit ->
            val place = Turns.size - list.size + i
            val turn = Turns[place]
            val x = left + turn.x * scale; val y = top + (turn.y + Down) * scale
            val here = i == list.lastIndex
            val right = turn.x < 195
            val dot = if (here) 20f else 14f
            Box(Modifier.offset((x - dot / 2).dp, (y - dot / 2).dp).size(dot.dp).background(if (here) Gold else Color.White, CircleShape).border(4.dp, if (c.dark) Color(0xFF0B1A33) else Navy, CircleShape))
            val color = if (place == 0 && !c.dark) Navy else Color.White
            val soft = if (place == 0 && !c.dark) Color(0xFF23436F) else Color(0xFFE6F0FF)
            Box(Modifier.offset(if (right) (x + 16).dp else 0.dp, (y - 26).dp).width(if (right) (maxWidth.value - x - 32).coerceAtMost(280f).dp else (x - 16).dp), if (right) Alignment.CenterStart else Alignment.CenterEnd) {
                Column(
                    Modifier.heightIn(min = 52.dp).widthIn(max = 280.dp).clip(RoundedCornerShape(16.dp)).then(if (visit == null) Modifier else Modifier.clickable(role = Role.Button) { way.pick(visit.url) }).padding(horizontal = 4.dp).semantics(mergeDescendants = true) { },
                    Arrangement.Center, if (right) Alignment.Start else Alignment.End,
                ) {
                    Say(visit?.title ?: "Your trail starts here", size = 15.sp, color = color, weight = FontWeight.Bold, lines = 1)
                    Say(if (visit == null) "Open a page and it becomes a stop" else if (here) "Pick up here" else clock(visit.at), size = 13.sp, color = if (here && visit != null) Gold else soft)
                }
            }
        }
    }
}
internal fun count(n: Int, one: String): String {
    val words = listOf("No", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine")
    return "${words.getOrNull(n) ?: n} $one${if (n == 1) "" else "s"}"
}

// ---- New Tab: a signpost where paths meet. Every arm is a place to go

private val Tilt = listOf(-1.6f, 1.3f, -1.1f, 1.7f, -1.4f, 1.2f)

/** One arm of the signpost, pointing left or right. */
private class ArmShape(private val left: Boolean) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = Outline.Generic(arm(size, left, density.density))
}
private fun arm(size: Size, left: Boolean, d: Float) = Path().apply {
    val w = size.width; val h = size.height; val r = 14 * d
    fun x(v: Float) = if (left) w - v else v
    moveTo(x(r), 0f); lineTo(x(w - 20 * d), 0f); lineTo(x(w - 2 * d), h * .43f); quadraticTo(x(w), h / 2, x(w - 2 * d), h * .57f); lineTo(x(w - 20 * d), h)
    lineTo(x(r), h); quadraticTo(x(0f), h, x(0f), h - r); lineTo(x(0f), r); quadraticTo(x(0f), 0f, x(r), 0f); close()
}

@Composable
private fun ColumnScope.Arm(i: Int, room: Dp, name: String, words: String, said: String, bg: Color, tile: Color, mark: Color, ink: Color = Navy, letter: String = "", glyph: String = "", onClick: () -> Unit) {
    val left = i % 2 == 1
    val width = (room / 2 + 46.dp - 11.dp).coerceAtMost(260.dp)
    val shape = remember(left) { ArmShape(left) }
    Row(
        Modifier.align(Alignment.CenterHorizontally).offset(x = (width / 2 - 46.dp) * (if (left) -1 else 1)).graphicsLayer { rotationZ = Tilt[i] }.width(width).heightIn(min = 60.dp)
            .drawBehind { translate(top = 5.dp.toPx()) { drawPath(arm(size, left, density), Color(0x470B1A33)) } }
            .clip(shape).background(bg).clickable(role = Role.Button, onClick = onClick).clearAndSetSemantics { contentDescription = said; role = Role.Button; onClick { onClick(); true } }
            .padding(start = if (left) 30.dp else 12.dp, end = if (left) 14.dp else 30.dp, top = 6.dp, bottom = 6.dp),
        Arrangement.spacedBy(11.dp), Alignment.CenterVertically,
    ) {
        Box(Modifier.size(38.dp).background(tile, RoundedCornerShape(13.dp)), Alignment.Center) { if (letter.isNotEmpty()) Say(letter, size = 19.sp, color = mark, weight = FontWeight.Bold) else Glyph(glyph, mark, 22.dp, weight = 2.3f) }
        Column(Modifier.weight(1f)) {
            Say(name, size = 16.sp, color = ink, weight = FontWeight.Bold, lines = nameLines, height = 1.25.em)
            Say(words, size = 13.sp, color = ink.copy(alpha = .85f), lines = nameLines, height = 1.3.em)
        }
    }
}

/** The post, its knob by day or its lamp by night, and the ground it stands on. */
private fun DrawScope.post(top: Float, ground: Float, dark: Boolean) {
    val d = density; val x = size.width / 2
    if (dark) drawCircle(Brush.radialGradient(listOf(Gold.copy(alpha = .55f), Gold.copy(alpha = 0f)), Offset(x, top), 92 * d), 92 * d, Offset(x, top))
    drawLine(if (dark) Color(0xFF4A2A1C) else Color(0xFF6B3A22), Offset(x, top + 6 * d), Offset(x, ground - 12 * d), 17 * d, StrokeCap.Round)
    drawLine(Color.White.copy(alpha = .16f), Offset(x - 5 * d, top + 14 * d), Offset(x - 5 * d, ground - 14 * d), 2.5f * d, StrokeCap.Round)
    drawPath(Path().apply { moveTo(x - 49 * d, ground); cubicTo(x - 35 * d, ground - 17 * d, x - 17 * d, ground - 22 * d, x, ground - 22 * d); cubicTo(x + 17 * d, ground - 22 * d, x + 35 * d, ground - 17 * d, x + 49 * d, ground); close() }, if (dark) Color(0xFF0C1E3B) else Navy)
    if (!dark) drawCircle(Navy, 15 * d, Offset(x, top))
    drawCircle(Gold, (if (dark) 13 else 11) * d, Offset(x, top))
}

@Composable
internal fun NewTabPage(way: Way) {
    val b = way.browser
    val c = look; val dark = c.dark
    val context = LocalContext.current
    val first = b.places.isEmpty()
    var editing by remember { mutableStateOf(false) }
    if (first) editing = false
    val bring = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let {
        val said = runCatching { b.import(context.contentResolver.openInputStream(it)!!.use { i -> i.readBytes().decodeToString() }) }.fold({ n -> if (n == 0) "No new bookmarks in that file." else "$n bookmarks added. Now pick the ones for your signpost." }, { "That file couldn’t be read." })
        way.adding = said } }
    val closed = b.moments.firstOrNull { m -> m.closed && System.currentTimeMillis() - m.at < DAY && b.tabs.none { it.id == m.main } }
    BoxWithConstraints(Modifier.fillMaxSize().background(skyOf(dark))) {
        val scale = maxOf(maxWidth.value / 390f, maxHeight.value / 844f)
        Landscape(dark, Modifier.align(Alignment.BottomCenter).fillMaxWidth().requiredHeight(((844 - Down) * scale).dp), "M150 612C110 622 60 618 -8 640M240 612C290 620 330 612 398 630", 844f - Down, if (first) Offset(318f, 168f) else Offset(66f, 150f), clouds = false,
            pines = listOf(Pine(34f, 392f, .8f), Pine(356f, 380f, .7f), Pine(372f, 392f, .95f), Pine(44f, 650f, 1.1f), Pine(350f, 640f, 1.2f)), label = "A signpost where paths meet")
        val room = maxWidth; val tall = maxHeight
        val foot = navRoom
        var arms by remember { mutableFloatStateOf(0f) }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min = tall).statusBarsPadding().padding(top = TopRoom).drawBehind { if (arms > 0) post(arms - 32.dp.toPx(), size.height - (foot + 84.dp).toPx(), dark) }) {
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 20.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Title("Where to?", Modifier.padding(vertical = 8.dp), 28.sp, if (dark) Color.White else Navy)
                if (!first) Words(if (editing) "Done" else "Edit", color = if (dark) Color.White else Navy) { editing = !editing }
            }
            if (first) Say("Put the places you go most on the signpost. Each one is a tap away in every new tab.", Modifier.padding(horizontal = 24.dp), 16.sp, paleOf(dark))
            else if (editing) Say("Tap a place to change it.", Modifier.padding(horizontal = 24.dp), color = paleOf(dark))
            Spacer(Modifier.height(if (first) 92.dp else if (editing) 38.dp else 58.dp))
            Column(Modifier.fillMaxWidth().onPlaced { arms = it.positionInParent().y }, Arrangement.spacedBy(14.dp)) {
                val board = if (dark) Color(0xFFDCE8F8) else Color(0xFFF3F8FF); val pale = Color(0xFFDCEBFF)
                if (first) {
                    Arm(0, room, "Add a place", "Type or pick one", "Add a place", Gold, Color(0xFFFFE29A), Navy, glyph = "plus") { way.adding = "" }
                    if (b.bookmarks.isEmpty()) Arm(1, room, "Bring bookmarks", "From a file", "Bring bookmarks from a file", board, pale, Navy, glyph = "star") { bring.launch(arrayOf("text/html", "application/xhtml+xml", "text/plain")) }
                } else {
                    b.places.forEachIndexed { i, p ->
                        val site = Pages.site(p.url)
                        Arm(i, room, p.title, if (editing) "Tap to change" else site, if (editing) "Change ${p.title}" else "${p.title}, $site", if (i == 0) Gold else board, if (i == 0) Navy else pale, if (i == 0) Gold else Navy,
                            letter = if (editing) "" else p.title.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: site.take(1).uppercase(), glyph = "edit") { if (editing) way.changing = p else b.go(p.url) }
                    }
                    if (b.places.size < Places.MOST) Arm(b.places.size, room, "Add a place", "Up to six", "Add a place", if (dark) Color(0xFF24406B) else Color(0xFF2A5EA6), Navy, if (dark) Gold else Color.White, Color.White, glyph = "plus") { way.adding = "" }
                }
            }
            Spacer(Modifier.height(104.dp)); Spacer(Modifier.weight(1f))
            if (closed != null) {
                val name = if (closed.pages.size == 1) closed.page.title.ifEmpty { Pages.site(closed.page.url) } else "${closed.pages.size} tabs"
                Row(Modifier.padding(horizontal = 24.dp).fillMaxWidth().heightIn(min = 58.dp).clip(RoundedCornerShape(24.dp)).background(if (dark) Color(0xFF1D3C6B) else Navy).clickable(role = Role.Button) { way.rewind(closed) }
                    .clearAndSetSemantics { contentDescription = "Just closed: $name. Bring back"; role = Role.Button; onClick { way.rewind(closed); true } }.padding(18.dp, 8.dp), Arrangement.spacedBy(13.dp), Alignment.CenterVertically) {
                    Glyph("rewind", Gold, 24.dp, weight = 2.1f)
                    Column(Modifier.weight(1f)) { Say("Just closed", size = 13.sp, color = Gold, weight = FontWeight.Bold); Say(name, size = 15.5.sp, color = Color.White, weight = FontWeight.SemiBold, lines = nameLines) }
                    Say("Bring back", size = 14.5.sp, color = Color(0xFFC9DBF5), weight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(foot + 12.dp))
        }
        // Behind three navigation buttons nothing scrolls, there is only the hill.
        ButtonStrip(if (dark) Color(0xFF102647) else Color(0xFF1F4F91))
    }
}

@Composable
internal fun AddPlace(way: Way, said: String, onAway: () -> Unit) = Rise(onAway) {
    val b = way.browser
    var text by remember { mutableStateOf("") }
    val typed = (Typed.read(text.trim()) as? Typed.Page)?.url
    fun add(title: String, url: String) { b.keepPlaces(Places.add(b.places, Place(title, url))); onAway() }
    Title("Add a place", size = 22.sp)
    if (said.isNotEmpty()) Say(said, Modifier.padding(top = 4.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = look.soft)
    Spacer(Modifier.height(12.dp))
    Entry(text, { text = it.take(2000) }, "Address", hint = "library.example", options = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done), actions = KeyboardActions(onDone = { typed?.let { add(Places.name(it), it) } }))
    Spacer(Modifier.height(12.dp))
    if (typed != null) { Wide("Add ${Places.name(typed)}", Modifier.fillMaxWidth()) { add(Places.name(typed), typed) }; Spacer(Modifier.height(12.dp)) }
    val ideas = remember(b.visits, b.bookmarks.size) { Places.ideas(b.places, b.bookmarks, b.visits) }.filter { p -> text.isBlank() || typed != null || listOf(p.title, p.url).any { it.contains(text.trim(), true) } }
    if (ideas.isNotEmpty()) {
        Say("Or pick one", Modifier.semantics { heading() }, weight = FontWeight.Bold)
        ideas.forEach { p ->
            Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button) { add(p.title, p.url) }.semantics(mergeDescendants = true) { }.padding(vertical = 6.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                Shot(null, p.url, 44); Column(Modifier.weight(1f)) { Say(p.title, size = 16.sp, weight = FontWeight.SemiBold, lines = nameLines); Say(Pages.site(p.url), size = 13.5.sp, color = look.soft, lines = 1) }
                Glyph("plus", look.link)
            }
        }
        Spacer(Modifier.height(8.dp))
    }
    Wide("Cancel", Modifier.fillMaxWidth(), look.pick, look.fg, onClick = onAway)
}

@Composable
internal fun ChangePlace(way: Way, place: Place, onAway: () -> Unit) = Rise(onAway) {
    val b = way.browser
    var name by remember { mutableStateOf(place.title) }
    var text by remember { mutableStateOf(place.url) }
    val url = (Typed.read(text.trim()) as? Typed.Page)?.url
    val at = b.places.indexOf(place)
    Title("Change this place", size = 22.sp)
    Entry(name, { name = it.take(60) }, "Name", Modifier.padding(top = 12.dp))
    Entry(text, { text = it.take(2000) }, "Address", Modifier.padding(top = 12.dp), options = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri))
    if (at > 0) Words("Move it up", Modifier.padding(top = 6.dp)) { b.keepPlaces(b.places.toMutableList().apply { add(at - 1, removeAt(at)) }); onAway() }
    Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(10.dp)) {
        Wide("Remove", Modifier.weight(1f), look.pick, look.fg) { b.keepPlaces(b.places - place); onAway() }
        Wide("Save", Modifier.weight(1f), enabled = url != null && name.isNotBlank()) { url?.let { u -> b.keepPlaces(b.places.map { if (it == place) Place(name.trim(), u) else it }) }; onAway() }
    }
}
