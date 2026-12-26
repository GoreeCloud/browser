package com.goreecloud.browser.ui

import android.animation.ValueAnimator
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goreecloud.browser.core.DAY
import com.goreecloud.browser.core.Moment
import com.goreecloud.browser.core.Trail
import com.goreecloud.browser.engine.Tab
import kotlinx.coroutines.currentCoroutineContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/*
 * Browser's own animations. They are drawn from its icon and its trail, need no files and no internet, and never take
 * a tap. The page loads underneath at full speed: when it is ready, they hurry to their end. When someone asked the
 * phone for less movement, the world in the address bar stands still and the other two do not play.
 */

/** False when the phone is set to remove animations. */
internal fun moves() = ValueAnimator.areAnimatorsEnabled()

/** Runs once for each frame with the seconds since the last one, until [each] returns false. It rests while Browser is out of sight. */
private suspend fun frames(each: (Float) -> Boolean) {
    val slow = currentCoroutineContext()[MotionDurationScale]?.scaleFactor?.coerceAtLeast(.01f) ?: 1f
    var last = 0L
    while (withFrameNanos { now ->
            val step = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(.05f) / slow
            last = now
            each(step)
        }) Unit
}
private fun part(t: Float, from: Float, to: Float) = ((t - from) / (to - from)).coerceIn(0f, 1f)
private fun ease(x: Float) = if (x < .5f) 2 * x * x else 1 - (2 - 2 * x) * (2 - 2 * x) / 2
private fun out(x: Float) = 1 - (1 - x) * (1 - x) * (1 - x)
private fun mix(a: Float, b: Float, k: Float) = a + (b - a) * k

// ---- 1. Opening a page

private const val Landed = 1.05f
private val pointer by lazy { path("M0 0L13 5L7 7.4L4.6 13Z") }

/** The world of the icon. [turn] goes from 0 to 1 for each step of its lines. */
private fun DrawScope.world(turn: Float, behind: Color) {
    drawCircle(Sky, 10f, Offset.Zero)
    val line = Stroke(1.5f)
    for (i in -2..3) {
        val angle = (i + turn - 1) * PI.toFloat() / 4
        if (abs(angle) >= 1.5f) continue
        val x = sin(angle) * 10
        drawArc(behind, -90f, if (x > 0) 180f else -180f, false, Offset(-abs(x), -10f), Size(abs(x) * 2, 20f), style = line)
    }
    drawLine(behind, Offset(-9.4f, -3.2f), Offset(9.4f, -3.2f), 1.5f); drawLine(behind, Offset(-9.4f, 3.2f), Offset(9.4f, 3.2f), 1.5f)
}

/** The sign in front of the address. The world turns while a page loads. Then the gold pointer lands on it with one click, and it becomes the lock. */
@Composable
internal fun Sign(tab: Tab, ink: Color, behind: Color, awake: Boolean) {
    var turn by remember(tab) { mutableFloatStateOf(0f) }
    var land by remember(tab) { mutableFloatStateOf(if (tab.loading) 0f else Landed) }
    LaunchedEffect(tab, tab.loading, tab.problem, awake) {
        if (tab.loading) { land = 0f; if (awake && moves()) frames { turn = (turn + it * 1.5f) % 1f; true } }
        else if (tab.problem != null || !awake || !moves()) land = Landed
        else if (land < Landed) frames { land = minOf(Landed, land + it); land < Landed }
    }
    val rest = when { tab.problem != null -> "warn"; tab.secure -> "lock"; else -> "open" }
    Box(Modifier.size(21.dp), Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val hit = part(land, 0f, .3f); val ring = part(land, .3f, .75f); val lock = part(land, .8f, Landed)
            translate(size.width / 2, size.height / 2) {
                scale(1.dp.toPx(), 1.dp.toPx(), Offset.Zero) {
                    if (lock < 1f) {
                        val press = if (land > .3f && land < .46f) .9f else 1f
                        fade(1 - lock) {
                            scale(press, press, Offset.Zero) { world(turn, behind) }
                            if (ring > 0 && ring < 1) drawCircle(Gold, mix(9f, 16f, out(ring)), Offset.Zero, style = Stroke(2.2f * (1 - ring)))
                            if (land > 0f) translate(mix(16f, 0f, out(hit)), mix(16f, 0f, out(hit))) {
                                scale(.72f, .72f, Offset.Zero) {
                                    drawPath(pointer, Navy, part(land, 0f, .1f), Stroke(3.6f, join = StrokeJoin.Round))
                                    drawPath(pointer, Gold, part(land, 0f, .1f)); drawPath(pointer, Gold, part(land, 0f, .1f), Stroke(1.2f, join = StrokeJoin.Round))
                                }
                            }
                        }
                    }
                    if (lock > 0f) translate(-10.5f, -10.5f) { scale(.875f, .875f, Offset.Zero) { glyph(rest, ink, 2.1f, lock) } }
                }
            }
        }
    }
}
private fun DrawScope.fade(alpha: Float, draw: DrawScope.() -> Unit) {
    if (alpha >= 1f) return draw()
    drawContext.canvas.saveLayer(androidx.compose.ui.geometry.Rect(-20f, -20f, 20f, 20f), Paint().apply { this.alpha = alpha })
    draw()
    drawContext.canvas.restore()
}

// ---- 2. Going back with Rewind

/** The day runs backwards: the sun returns to where it stood, the clock goes with it, and the marker walks back along the trail. */
@Composable
internal fun TurnBack(way: Way, moment: Moment) {
    val b = way.browser
    val c = look
    val now = remember(moment) { System.currentTimeMillis() }
    var go by remember(moment) { mutableFloatStateOf(0f) }
    var shown by remember(moment) { mutableFloatStateOf(0f) }
    LaunchedEffect(moment) {
        var t = 0f; var away = 0f
        frames { step ->
            val ready = b.current?.painted == true || b.current?.problem != null
            t += if (ready) step * 3 else step
            go = ease(part(t, .25f, 1.25f))
            if (t > 1.3f || (ready && t > .9f)) away += step / .25f
            shown = part(t, 0f, .2f) * (1 - away).coerceAtLeast(0f)
            away < 1f
        }
        way.turning = null
    }
    // The trail shows the newest stops, and the one being returned to.
    val (stops, target) = remember(moment) {
        val visits = b.visits.distinctBy { it.url }
        val i = visits.indexOfFirst { it.url == moment.page.url }.takeIf { it >= 0 } ?: visits.indexOfFirst { it.at <= moment.at }
        if (i in 0 until Trail.STOPS) visits.take(Trail.STOPS).reversed().let { it to it.lastIndex - i }
        else ((listOfNotNull(visits.getOrNull(i)) + visits.take(3).reversed())).let { it to 0 }
    }
    val places = remember { measure() }
    val first = Turns.size - stops.size
    val start = places.at.last(); val end = places.at[(first + target).coerceIn(0, Turns.lastIndex)].let { if (it == start) places.at[Turns.lastIndex - 1] else it }
    val minutes = ((now - moment.at) % DAY) / 60_000f
    val far = (318f - 60f * minutes / 60).coerceIn(60f, 230f)
    val ink = if (c.dark) Color.White else Navy
    BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer { alpha = shown }.background(if (c.dark) Color(0xFF0B1A33) else Color(0xFFCFE6FF)).clearAndSetSemantics { }) {
        val scale = maxOf(maxWidth.value / 390f, maxHeight.value / 844f)
        val left = (maxWidth.value - 390 * scale) / 2; val top = maxHeight.value - 844 * scale
        Landscape(c.dark, Modifier.fillMaxSize(), Winding, 844f, clouds = false, pines = TrailPines, orb = { Offset(mix(318f, far, go), mix(140f, 180f, go) - sin(go * PI.toFloat()) * 22) }) {
            if (!c.dark) drawRect(Brush.verticalGradient(listOf(Color(0xFFFFD98A), Color(0x00FFD98A)), 0f, 430f), Offset(-40f, 0f), Size(470f, 430f), alpha = .5f * go)
            for (i in stops.indices) places.line.getPosition(places.at[first + i]).let { drawCircle(Navy, 8f, it); drawCircle(Color.White, 4.5f, it) }
            places.line.getPosition(mix(start, end, go)).let { drawCircle(Navy, 14f, it); drawCircle(Gold, 10f, it) }
        }
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Say(clock(now - ((minutes * go).toLong()) * 60_000), size = 34.sp, color = ink, weight = FontWeight.Bold, align = TextAlign.Center)
            if (!Trail.sameDay(moment.at, now)) Say(day(moment.at, now), size = 16.sp, color = ink, weight = FontWeight.SemiBold)
        }
        stops.forEachIndexed { i, visit ->
            val turn = Turns[first + i]; val x = left + turn.x * scale; val y = top + turn.y * scale; val right = turn.x < 195
            Box(Modifier.offset(if (right) (x + 20).dp else 0.dp, (y - 14).dp).width(if (right) (maxWidth.value - x - 36).dp else (x - 20).dp), if (right) Alignment.CenterStart else Alignment.CenterEnd) {
                Say(visit.title, color = if (first + i == 0 && !c.dark) Navy else Color.White, weight = FontWeight.Bold, lines = 1)
            }
        }
    }
}
internal val TrailPines = listOf(Pine(196f, 268f, .7f), Pine(222f, 274f, .9f), Pine(330f, 668f, 1.2f), Pine(292f, 690f, 1f), Pine(150f, 690f, .9f))

/** The winding trail, and how far along it each stop is. */
private class Walk(val line: PathMeasure, val at: List<Float>)
private fun measure(): Walk {
    val line = PathMeasure().apply { setPath(path(Winding), false) }
    val all = (0..400).map { line.length * it / 400 }
    return Walk(line, Turns.map { turn -> all.minBy { (line.getPosition(it) - turn).getDistanceSquared() } })
}

// ---- 3. Back online

private val onward by lazy { PathMeasure().apply { setPath(path("M206 428C250 412 300 452 400 420"), false) } }

/** The signpost swings round, the dots carry on, and the page appears. */
@Composable
internal fun OnlineAgain(tab: Tab) {
    var t by remember(tab) { mutableFloatStateOf(0f) }
    var away by remember(tab) { mutableFloatStateOf(0f) }
    LaunchedEffect(tab) {
        if (moves()) frames { step ->
            t += if (tab.painted) step * 2 else step
            if (t > 1.15f || (tab.painted && t > .8f)) away += step / .35f
            away < 1f
        }
        tab.returned = false
    }
    val dotColor = if (look.dark) Gold else Color(0xFFFFF4D6)
    Column(Modifier.fillMaxSize().graphicsLayer { alpha = (1 - away).coerceIn(0f, 1f) }.background(look.bg).clearAndSetSemantics { }) {
        Landscape(look.dark, Modifier.fillMaxWidth().height(SceneTall), trail = OffPath) {
            val turn = part(t, 0f, .55f); val dots = part(t, .45f, 1.05f)
            for (i in 0..13) part(dots * 15, i.toFloat(), i + 1.6f).let { k -> if (k > 0) drawCircle(dotColor, 3.6f * out(k), onward.getPosition(onward.length * i / 13)) }
            val swing = if (turn < 1) 1 - (1 - turn) * (1 - turn) * cos(turn * 9) else 1f
            signpost(mix(-1f, 1f, swing.coerceIn(-.2f, 1.12f)))
        }
        Column(Modifier.padding(24.dp, 22.dp)) {
            Title("You’re back online", size = 26.sp)
            Say("Opening the page.", Modifier.padding(top = 8.dp), 16.sp)
        }
    }
}
