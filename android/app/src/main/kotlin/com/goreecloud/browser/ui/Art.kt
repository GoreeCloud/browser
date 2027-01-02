package com.goreecloud.browser.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal val Navy = Color(0xFF13294B)
internal val Sky = Color(0xFF7DB8FF)
internal val Gold = Color(0xFFFFC53D)

internal fun path(d: String): Path = PathParser().parsePathString(d).toPath()

/** The colors of the hills, by day and by night. */
private class Hills(val sky: Color, val far: Color, val near: Color, val mid: Color, val front: Color, val trail: Color, val orb: Color, val tree: Color)
private val Day = Hills(Color(0xFFCFE6FF), Color(0xFFA9D0FF), Sky, Color(0xFF3672BE), Color(0xFF1F4F91), Color(0xFFFFF4D6), Gold, Navy)
private val Night = Hills(Color(0xFF0B1A33), Color(0xFF16305A), Color(0xFF1D3F73), Color(0xFF17335F), Color(0xFF102647), Gold, Color(0xFFFFE3A0), Color(0xFF0C1E3B))

internal class Pine(val x: Float, val y: Float, val size: Float)
private val UsualPines = listOf(Pine(42f, 372f, 1f), Pine(344f, 352f, .8f), Pine(366f, 364f, 1.05f), Pine(30f, 470f, 1.3f))
private val Stars = listOf(Triple(40f, 40f, 1.6f), Triple(96f, 150f, 1.2f), Triple(150f, 34f, 1.4f), Triple(352f, 150f, 1.6f), Triple(330f, 40f, 1.2f), Triple(66f, 168f, 1.3f), Triple(250f, 150f, 1.1f))

/**
 * Browser's landscape. It is 390 wide and [tall] high in its own units, and fills the space from the bottom up,
 * so more room shows more sky.
 */
@Composable
internal fun Landscape(
    night: Boolean, modifier: Modifier = Modifier, trail: String = "", tall: Float = 520f, sun: Offset = Offset(292f, 92f),
    clouds: Boolean = true, pines: List<Pine> = UsualPines, faint: Boolean = false, label: String? = null, orb: () -> Offset = { sun }, extra: DrawScope.() -> Unit = {},
) {
    val c = if (night) Night else Day
    val shapes = remember(tall) {
        listOf(
            path("M0 230l70-60 60 44 72-92 84 84 50-38 54 48V${tall}H0z"), path("M0 262c70-40 150-30 210-8s120 10 180-22V${tall}H0z"),
            path("M0 330c90-44 170-18 240 4s110 0 150-20V${tall}H0z"), path("M0 424c80-36 180-26 250-4s110 6 140-8V${tall}H0z"),
        )
    }
    val line = remember(trail) { if (trail.isEmpty()) null else path(trail) }
    val cloud = remember { path("M44 120h70a16 16 0 0 0-6-30 24 24 0 0 0-46-4 18 18 0 0 0-18 34zM250 168h52a12 12 0 0 0-4-23 18 18 0 0 0-34-2 13 13 0 0 0-14 25z") }
    val tree = remember { path("M0 -46l15 24h-7l13 22h-42l13-22h-7z") }
    Canvas(if (label == null) modifier else modifier.semantics { contentDescription = label }) {
        drawRect(c.sky)
        val scale = maxOf(size.width / 390f, size.height / tall)
        withTransform({
            translate((size.width - 390f * scale) / 2, size.height - tall * scale)
            scale(scale, scale, Offset.Zero)
        }) {
            if (night) Stars.forEach { (x, y, r) -> drawCircle(Color(0xFFDCEBFF), r, Offset(x, y)) }
            else if (clouds) drawPath(cloud, Color.White)
            orb().let { at -> drawCircle(c.orb, 30f, at); if (night) drawCircle(c.sky, 26f, Offset(at.x + 12, at.y - 8)) }
            drawPath(shapes[0], c.far); drawPath(shapes[1], c.near); drawPath(shapes[2], c.mid); drawPath(shapes[3], c.front)
            line?.let { drawPath(it, c.trail, if (faint) .55f else 1f, Stroke(7f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(1f, 15f)))) }
            pines.forEach { p -> translate(p.x, p.y) { withTransform({ scale(p.size, p.size, Offset.Zero) }) { drawPath(tree, c.tree) } } }
            extra()
        }
    }
}

private val hut by lazy { listOf(path("M236 300v-34l28-20 28 20v34z"), path("M230 268l34-25 34 25"), path("M256 278h16v22h-16z")) }
internal fun DrawScope.cabin() {
    drawPath(hut[0], Color(0xFFF3F8FF))
    drawPath(hut[1], Sky, style = Stroke(6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(hut[2], Gold)
}
private val gap by lazy {
    listOf(path("M0 520V356h112l-14 60 10 104zM390 520V356H282l12 56-12 108z"), path("M0 352h118M390 352H278"), path("M118 352l22 20M278 352l-18 24"),
        path("M20 350v-34M60 350v-34M100 350v-34M290 350v-34M330 350v-34M370 350v-34M0 318h112M282 318h108"))
}
internal fun DrawScope.brokenBridge() {
    val wood = Color(0xFF8A4B2A)
    drawPath(gap[0], Navy)
    drawPath(gap[1], wood, style = Stroke(12f)); drawPath(gap[2], wood, style = Stroke(12f, cap = StrokeCap.Round)); drawPath(gap[3], wood, style = Stroke(6f))
}
private val post by lazy { listOf(path("M196 420v-70"), path("M176 366h52l12 12-12 12h-52z")) }
/** [turn] is 1 when the sign points on, and -1 when it points back. */
internal fun DrawScope.signpost(turn: Float = 1f) {
    drawPath(post[0], Color(0xFF0B1A33), style = Stroke(5f))
    withTransform({ scale(turn, 1f, Offset(196f, 378f)) }) { drawPath(post[1], Gold); drawPath(post[1], Color(0xFF0B1A33), style = Stroke(3f, join = StrokeJoin.Round)) }
}
internal const val OffPath = "M-10 470C80 440 150 460 190 430"
internal val SceneTall = 350.dp
private val Flakes = listOf(60 to 420, 120 to 470, 200 to 440, 260 to 500, 330 to 430, 90 to 560, 170 to 530, 300 to 590, 230 to 620, 40 to 500, 350 to 540, 150 to 640, 280 to 400)
internal fun DrawScope.snow() = Flakes.forEach { (x, y) -> drawCircle(Color(0xFFDCEBFF), 3f, Offset(x.toFloat(), y.toFloat())) }

/** The approved icon, for Browser's own pages. */
@Composable
internal fun Mark(size: Dp, modifier: Modifier = Modifier) {
    val parts = remember { listOf(path("M12 45H102M12 69H102M41 57a16 41.75 0 1 0 32 0a16 41.75 0 1 0-32 0"), path("M62 60L110 78L88 87L79 109Z")) }
    Canvas(modifier.size(size).semantics { contentDescription = "Browser" }) {
        val s = this.size.width / 128f
        withTransform({ scale(s, s, Offset.Zero) }) {
            drawRoundRect(Navy, Offset(4f, 4f), androidx.compose.ui.geometry.Size(120f, 120f), androidx.compose.ui.geometry.CornerRadius(30f))
            drawCircle(Sky, 39f, Offset(57f, 57f))
            drawPath(parts[0], Navy, style = Stroke(5.5f))
            drawPath(parts[1], Navy, style = Stroke(17f, join = StrokeJoin.Round)); drawPath(parts[1], Navy)
            drawPath(parts[1], Gold, style = Stroke(6f, join = StrokeJoin.Round)); drawPath(parts[1], Gold)
        }
    }
}

/** One line-drawn set of small pictures, all on the same 24 grid. */
private val Glyphs = mapOf(
    "lock" to "M7.5 11h9a2.5 2.5 0 0 1 2.5 2.5v4a2.5 2.5 0 0 1-2.5 2.5h-9a2.5 2.5 0 0 1-2.5-2.5v-4a2.5 2.5 0 0 1 2.5-2.5zM8 11V8a4 4 0 0 1 8 0v3",
    "open" to "M7.5 11h9a2.5 2.5 0 0 1 2.5 2.5v4a2.5 2.5 0 0 1-2.5 2.5h-9a2.5 2.5 0 0 1-2.5-2.5v-4a2.5 2.5 0 0 1 2.5-2.5zM8 11V7a4 4 0 0 1 7.6-1.7",
    "back" to "M14 6l-6 6 6 6", "next" to "M10 6l6 6-6 6",
    "rewind" to "M4 12a8 8 0 1 0 3-6.2M4 4v4.5h4.5M12 8v4.5l3 2",
    "tabs" to "M8 4l12 3v11M4 8l12 3v10L4 18z", "menu" to "M4 7h16M4 12h16M4 17h10",
    "search" to "M5 11a6 6 0 1 0 12 0a6 6 0 1 0-12 0M16 16l4 4", "x" to "M6 6l12 12M18 6L6 18", "plus" to "M12 5v14M5 12h14", "check" to "M5 12.5l4.5 4.5L19 7.5",
    "star" to "M7 4h10v16l-5-4-5 4z", "down" to "M12 4v11M7 11l5 5 5-5M5 20h14", "share" to "M12 15V4M8 8l4-4 4 4M6 12v8h12v-8",
    "gear" to "M9 12a3 3 0 1 0 6 0a3 3 0 1 0-6 0M12 3v3M12 18v3M3 12h3M18 12h3M5.6 5.6l2.1 2.1M16.3 16.3l2.1 2.1M5.6 18.4l2.1-2.1M16.3 7.7l2.1-2.1",
    "find" to "M4 6h16M4 11h7M4 16h5M12.5 15a3.5 3.5 0 1 0 7 0a3.5 3.5 0 1 0-7 0M18.7 17.7l2 2",
    "desk" to "M5 5h14a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2zM9 20h6M12 16v4",
    "pin" to "M12 21s6-6 6-11a6 6 0 0 0-12 0c0 5 6 11 6 11zM10 10a2 2 0 1 0 4 0a2 2 0 1 0-4 0",
    "mask" to "M3 9c3-2 6-2 9 0 3-2 6-2 9 0 0 6-3 8-5 8-2 0-3-3-4-3s-2 3-4 3c-2 0-5-2-5-8z",
    "file" to "M7 3h7l4 4v14H7zM14 3v4h4", "folder" to "M3 7h6l2 2h10v10H3z", "reload" to "M20 12a8 8 0 1 1-2.5-5.8M20 4v4.5h-4.5",
    "warn" to "M12 4l9 16H3zM12 10v4M12 17v.2", "receipt" to "M6 3h12v18l-3-2-3 2-3-2-3 2zM9.5 8h5M9.5 12h5", "more" to "M10.9 5.5a1.1 1.1 0 1 0 2.2 0a1.1 1.1 0 1 0-2.2 0M10.9 12a1.1 1.1 0 1 0 2.2 0a1.1 1.1 0 1 0-2.2 0M10.9 18.500a1.1 1.1 0 1 0 2.2 0a1.1 1.1 0 1 0-2.2 0",
    "camera" to "M4 8h4l2-3h4l2 3h4v11H4zM9 13a3 3 0 1 0 6 0a3 3 0 1 0-6 0", "mic" to "M12 4a3 3 0 0 1 3 3v4a3 3 0 0 1-6 0V7a3 3 0 0 1 3-3zM6 11a6 6 0 0 0 12 0M12 17v3",
    "edit" to "M5 19l1-4L16 5l3 3L9 18zM14 7l3 3",
    "shield" to "M12 3l7 3v5c0 5-3 8-7 10-4-2-7-5-7-10V6zM9 12l2 2 4-4", "cookie" to "M20 12a8 8 0 1 1-8-8 3 3 0 0 0 4 4 3 3 0 0 0 4 4zM9 11v.1M12 15v.1M9 16v.1M14 11v.1",
    "letters" to "M4 7V5h11v2M9.5 5v14M7.5 19h4M14 12v-1.5h7V12M17.5 10.5V19", "glass" to "M9 4h6a5 5 0 0 1 5 5v6a5 5 0 0 1-5 5H9a5 5 0 0 1-5-5V9a5 5 0 0 1 5-5zM8 15l7-7M12 17l5-5",
    "shot" to "M4 8V5h3M17 5h3v3M20 16v3h-3M7 19H4v-3M9 12a3 3 0 1 0 6 0a3 3 0 1 0-6 0", "spark" to "M12 4l1.8 5.2L19 11l-5.2 1.8L12 18l-1.8-5.2L5 11l5.2-1.8z",
    "help" to "M3.5 12a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0-17 0M9.7 9.5a2.4 2.4 0 1 1 3.3 2.2c-.7.3-1 .8-1 1.6M12 16.3v.1", "flag" to "M6 21V4h11l-2 4 2 4H6",
    "lines" to "M5 7h14M5 12h9M5 17h11", "eye" to "M3 12c4-7 14-7 18 0-4 7-14 7-18 0zM9.4 12a2.6 2.6 0 1 0 5.2 0a2.6 2.6 0 1 0-5.2 0", "sweep" to "M5 7h14M10 7V4h4v3M7 7l1 13h8l1-13M10.5 11v5M13.5 11v5",
    "cut" to "M3.5 7a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0-5 0M3.5 17a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0-5 0M8.2 8.3L20 16M8.2 15.7L20 8",
    "flask" to "M9 3h6M10 3v6L4.5 18.5A1.7 1.7 0 0 0 6 21h12a1.7 1.7 0 0 0 1.5-2.5L14 9V3M7.5 15h9", "layers" to "M12 4l8 4-8 4-8-4zM4 12l8 4 8-4M4 16l8 4 8-4",
    "link" to "M10 14a4 4 0 0 0 6 .4l3-3a4 4 0 0 0-5.7-5.7l-1 1M14 10a4 4 0 0 0-6-.4l-3 3a4 4 0 0 0 5.7 5.7l1-1", "sign" to "M12 3v18M12 5h6l2.5 2.5L18 10h-6M12 12H7l-2.500 2.500L7 17h5",
    "bell" to "M6 16V11a6 6 0 0 1 12 0v5l1.5 2h-15zM10 20.5h4", "phone" to "M9.5 3h5a2.5 2.5 0 0 1 2.5 2.5v13a2.5 2.5 0 0 1-2.5 2.5h-5a2.5 2.5 0 0 1-2.5-2.5v-13a2.5 2.5 0 0 1 2.5-2.5zM11 18h2",
    "home" to "M4 11l8-7 8 7v9H4zM10 20v-6h4v6", "shut" to "M6.5 7h7a3.5 3.5 0 0 1 3.5 3.5v6a3.5 3.5 0 0 1-3.5 3.5h-7a3.5 3.5 0 0 1-3.5-3.5v-6a3.5 3.5 0 0 1 3.5-3.5zM8 3.5h8.5a4.5 4.5 0 0 1 4.5 4.5V16M7.5 11l5 5M12.5 11l-5 5",
    "group" to "M5.5 3.5h3a2 2 0 0 1 2 2v3a2 2 0 0 1-2 2h-3a2 2 0 0 1-2-2v-3a2 2 0 0 1 2-2zM15.5 3.5h3a2 2 0 0 1 2 2v3a2 2 0 0 1-2 2h-3a2 2 0 0 1-2-2v-3a2 2 0 0 1 2-2zM5.5 13.5h3a2 2 0 0 1 2 2v3a2 2 0 0 1-2 2h-3a2 2 0 0 1-2-2v-3a2 2 0 0 1 2-2zM17 14v6M14 17h6",
    "no" to "M3.5 12a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0-17 0M6 6l12 12", "nags" to "M4 7h16M4 12h10M4 17h7M15 15l5 5M20 15l-5 5", "arrow" to "M5 12h13M13 6l6 6-6 6", "copy" to "M9 9h11v11H9zM15 9V4H4v11h5", "up" to "M6 14l6-6 6 6", "low" to "M6 10l6 6 6-6",
)
private val glyphPaths = HashMap<String, Path>()

internal fun DrawScope.glyph(name: String, color: Color, weight: Float, alpha: Float = 1f) =
    drawPath(glyphPaths.getOrPut(name) { path(Glyphs.getValue(name)) }, color, alpha, Stroke(weight, cap = StrokeCap.Round, join = StrokeJoin.Round))

@Composable
internal fun Glyph(name: String, color: Color, size: Dp = 22.dp, modifier: Modifier = Modifier, weight: Float = 1.9f) {
    Canvas(modifier.size(size)) {
        val s = this.size.width / 24f
        withTransform({ scale(s, s, Offset.Zero) }) { glyph(name, color, weight) }
    }
}
