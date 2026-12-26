package com.goreecloud.browser.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** Browser's own colors, taken from its icon. Every text pair has at least 4.5:1 contrast. */
@Immutable
internal class Look(val dark: Boolean, val bg: Color, val fg: Color, val soft: Color, val line: Color, val bar: Color, val field: Color, val link: Color, val pick: Color, val sheet: Color)
internal val Light = Look(false, Color(0xFFF6FAFF), Navy, Color(0xFF475B7A), Color(0xFFD5E3F5), Color(0xFFFFFFFF), Color(0xFFE9F2FE), Color(0xFF1B55A3), Color(0xFFDCEBFF), Color.White)
internal val Dark = Look(true, Color(0xFF0B1A33), Color(0xFFF3F8FF), Color(0xFFB3C5E0), Color(0xFF24406B), Color(0xFF183056), Color(0xFF0F2444), Color(0xFF9CC9FF), Color(0xFF1D3C6B), Color(0xFF13294B))
internal val LocalLook = staticCompositionLocalOf { Light }
internal val look @Composable get() = LocalLook.current

@Composable
internal fun Say(
    text: String, modifier: Modifier = Modifier, size: TextUnit = 15.sp, color: Color = look.fg, weight: FontWeight = FontWeight.Normal,
    lines: Int = Int.MAX_VALUE, align: TextAlign? = null, height: TextUnit = 1.4.em,
) = Text(text, modifier, color, fontSize = size, fontWeight = weight, lineHeight = height, maxLines = lines, overflow = TextOverflow.Ellipsis, textAlign = align, letterSpacing = 0.sp)

/** Names stay on one line, unless someone needs much bigger text. */
internal val nameLines @Composable get() = if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.3f) 3 else 1

@Composable
internal fun Title(text: String, modifier: Modifier = Modifier, size: TextUnit = 30.sp, color: Color = look.fg) =
    Say(text, modifier.semantics { heading() }, size, color, FontWeight.Bold, height = 1.15.em)

@Composable
internal fun Wide(text: String, modifier: Modifier = Modifier, bg: Color = Gold, fg: Color = Navy, icon: String? = null, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        modifier.heightIn(min = 52.dp).clip(RoundedCornerShape(26.dp)).background(if (enabled) bg else look.pick)
            .clickable(enabled, role = Role.Button, onClick = onClick).padding(horizontal = 22.dp, vertical = 12.dp),
        Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) {
        icon?.let { Glyph(it, fg) }
        Say(text, size = 16.sp, color = if (enabled) fg else look.soft, weight = FontWeight.Bold, align = TextAlign.Center)
    }
}

/** A quiet button that is only words. */
@Composable
internal fun Words(text: String, modifier: Modifier = Modifier, color: Color = look.link, onClick: () -> Unit) {
    Box(modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 4.dp), Alignment.Center) {
        Say(text, color = color, weight = FontWeight.SemiBold)
    }
}

@Composable
internal fun Tap(glyph: String, name: String, modifier: Modifier = Modifier, color: Color = look.soft, size: Dp = 20.dp, onClick: () -> Unit) {
    Box(modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = name }, Alignment.Center) { Glyph(glyph, color, size) }
}

/** Three navigation buttons get a strip of their own, so nothing scrolls under them. A thin gesture line may float. */
@Composable
internal fun Modifier.aboveButtons(): Modifier {
    val strip = PaddingValues(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding().takeIf { it > 30.dp } ?: 0.dp)
    return padding(strip).consumeWindowInsets(strip)
}

/** A page of Browser's own, with its title and a way back. */
@Composable
internal fun Sheetless(title: String, onBack: () -> Unit, sub: String? = null, action: (@Composable () -> Unit)? = null, scroll: Boolean = true, bottom: Dp = 24.dp, content: @Composable ColumnScope.() -> Unit) {
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().background(look.bg).statusBarsPadding().aboveButtons().imePadding().then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier)) {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 20.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Tap("back", "Back", color = look.fg, size = 24.dp, onClick = onBack)
            Title(title, Modifier.weight(1f).padding(start = 2.dp))
            action?.invoke()
        }
        sub?.let { Say(it, Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp), color = look.soft) }
        content()
        if (scroll) Spacer(Modifier.height(bottom).navigationBarsPadding())
    }
}

/** A question or a menu that rises from the bottom over the page. */
@Composable
internal fun Rise(onAway: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    BackHandler(onBack = onAway)
    Box(Modifier.fillMaxSize().background(Color(0x66081630)).pointerInput(Unit) { detectTapGestures { onAway() } }.semantics { contentDescription = "Close"; onClick { onAway(); true } }) {
        Column(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding().padding(12.dp).widthIn(max = 560.dp).fillMaxWidth()
                .clip(RoundedCornerShape(32.dp)).background(look.sheet)
                .pointerInput(Unit) { detectTapGestures { } }.semantics { isTraversalGroup = true; paneTitle = "Question" }
                .verticalScroll(rememberScrollState()).padding(22.dp, 22.dp, 22.dp, 14.dp),
            content = content,
        )
    }
}

/** Words with choices inside them. Each choice is a real button, tall enough to tap. */
internal sealed interface Bit
internal class Plain(val text: String) : Bit
internal class Pick(val text: String, val name: String = text, val onClick: () -> Unit) : Bit

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Sentence(vararg bits: Bit, size: TextUnit = 17.sp, plain: Color = look.fg, pick: Color = look.link) {
    FlowRow(verticalArrangement = Arrangement.Center, itemVerticalAlignment = Alignment.CenterVertically) {
        // A full stop, comma or space stays with the choice before it, never alone at the start of the next line.
        val mark = Regex("^[.,:]?\\s*")
        bits.forEachIndexed { i, bit ->
            when (bit) {
                is Plain -> Regex("\\s*\\S+\\s*").findAll(if (i > 0 && bits[i - 1] is Pick) bit.text.replace(mark, "") else bit.text).forEach { Say(it.value, size = size, color = plain) }
                is Pick -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f, false).heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = bit.onClick).semantics { contentDescription = bit.name }, Alignment.Center) {
                        Say(bit.text, Modifier.clearAndSetSemantics { }.drawBehind { drawLine(pick, Offset(0f, this.size.height), Offset(this.size.width, this.size.height), 2.dp.toPx()) }, size, pick, FontWeight.Bold)
                    }
                    (bits.getOrNull(i + 1) as? Plain)?.let { mark.find(it.text)?.value }?.takeIf { it.isNotEmpty() }?.let { Say(it, size = size, color = plain) }
                }
            }
        }
    }
}

/** Pick one from a few. */
@Composable
internal fun <T> PickOne(title: String, all: List<Pair<T, String>>, now: T, onAway: () -> Unit, note: String? = null, onPick: (T) -> Unit) = Rise(onAway) {
    Title(title, size = 22.sp)
    Spacer(Modifier.height(8.dp))
    all.forEach { (value, name) ->
        val on = value == now
        Row(
            Modifier.fillMaxWidth().heightIn(min = 54.dp).clip(RoundedCornerShape(20.dp)).background(if (on) look.pick else Color.Transparent)
                .clickable(role = Role.RadioButton) { onPick(value); onAway() }.semantics { selected = on }.padding(horizontal = 14.dp),
            Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
        ) {
            Say(name, Modifier.weight(1f), 16.sp, weight = if (on) FontWeight.Bold else FontWeight.Medium)
            if (on) Glyph("check", look.link)
        }
    }
    note?.let { Say(it, Modifier.padding(top = 10.dp, bottom = 8.dp), 14.sp, look.soft) }
}

@Composable
internal fun Entry(
    value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, hint: String = "", tall: Boolean = false,
    options: KeyboardOptions = KeyboardOptions.Default, actions: KeyboardActions = KeyboardActions.Default, change: VisualTransformation = VisualTransformation.None,
) {
    Column(modifier) {
        Say(label, weight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        BasicTextField(
            value, onChange, Modifier.fillMaxWidth().semantics { contentDescription = label }, textStyle = TextStyle(look.fg, 16.sp, lineHeight = 1.4.em), singleLine = !tall,
            minLines = if (tall) 4 else 1, cursorBrush = SolidColor(look.link), keyboardOptions = options, keyboardActions = actions, visualTransformation = change,
        ) { inner ->
            Box(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xFF6F8BB3)).padding(1.5.dp).clip(RoundedCornerShape(16.5.dp)).background(look.bg).padding(horizontal = 16.dp, vertical = 14.dp), Alignment.CenterStart) {
                if (value.isEmpty()) Say(hint, size = 16.sp, color = look.soft)
                inner()
            }
        }
    }
}

@Composable
internal fun Line(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(1.dp).background(look.line))

@Composable
internal fun quietly() = remember { MutableInteractionSource() }
