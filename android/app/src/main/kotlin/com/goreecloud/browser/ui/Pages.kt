package com.goreecloud.browser.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goreecloud.browser.core.*
import com.goreecloud.browser.data.LookChoice
import com.goreecloud.browser.engine.Problem
import com.goreecloud.browser.engine.Tab
import com.goreecloud.ui.material3.GoreeBehindGlass
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.delay
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoWebExecutor
import org.mozilla.geckoview.WebRequest

internal fun clock(at: Long): String = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(at))
internal fun day(at: Long, now: Long = System.currentTimeMillis()): String = when {
    Trail.sameDay(at, now) -> "Today"
    Trail.sameDay(at, now - DAY) -> "Yesterday"
    now - at < 6 * DAY -> java.text.SimpleDateFormat("EEEE", java.util.Locale.getDefault()).format(Date(at))
    else -> DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(at))
}

// ---- A private tab

@Composable
internal fun PrivatePage() {
    Box(Modifier.fillMaxSize()) {
        Landscape(true, Modifier.fillMaxSize(), tall = 844f, sun = Offset(1000f, 90f), pines = listOf(Pine(40f, 560f, 1f), Pine(350f, 540f, .8f), Pine(370f, 552f, 1.05f), Pine(64f, 584f, 1.2f)), label = "Snow falling on dark hills, with no path") { snow() }
        Column(Modifier.statusBarsPadding().padding(24.dp, TopRoom + 22.dp)) {
            Glyph("mask", Sky, 44.dp, weight = 1.7f)
            Title("No trail here", Modifier.padding(top = 12.dp, bottom = 10.dp), 32.sp, Color.White)
            Say("When you close your private tabs, their history, cookies and typed text are gone. Rewind never sees them.", size = 17.sp, color = Color(0xFFDCE9FA))
            Say("Websites, your employer and your internet company can still see your visit. Files you download stay.", Modifier.padding(top = 12.dp), color = Color(0xFFB3C9E8))
        }
    }
}

// ---- When a page doesn't open

@Composable
internal fun ProblemPage(way: Way, tab: Tab, p: Problem) {
    val b = way.browser
    var detail by remember(p) { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(look.bg).verticalScroll(rememberScrollState())) {
        Landscape(look.dark, Modifier.fillMaxWidth().height(SceneTall), trail = if (p.kind == Problem.Kind.Unsafe) "" else OffPath,
            label = if (p.kind == Problem.Kind.Unsafe) "A bridge with its middle missing" else "A signpost where the path ends") { if (p.kind == Problem.Kind.Unsafe) brokenBridge() else signpost(if (p.kind == Problem.Kind.Offline) -1f else 1f) }
        Column(Modifier.padding(24.dp, 22.dp)) {
            Title(p.title, size = 26.sp)
            val site = Pages.site(tab.url)
            androidx.compose.material3.Text(androidx.compose.ui.text.buildAnnotatedString {
                append(p.words)
                p.words.indexOf(site).takeIf { it >= 0 && site.isNotEmpty() }?.let { addStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.Bold), it, it + site.length) }
            }, Modifier.padding(top = 8.dp), look.fg, fontSize = 16.sp, lineHeight = 22.4.sp, letterSpacing = 0.sp)
            Say(p.advice, Modifier.padding(top = 10.dp, bottom = 16.dp), color = look.soft)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val leave: () -> Unit = { if (!b.back()) b.close(listOf(tab)) }
                // The safe way out is the bright one when a site can't be trusted.
                if (p.kind == Problem.Kind.Unsafe) { Wide("Go back", Modifier.weight(1f), onClick = leave); Wide("Try again", Modifier.weight(1f), look.pick, look.fg) { b.reload() } }
                else { Wide(if (p.kind == Problem.Kind.Stopped) "Open it again" else "Try again", Modifier.weight(1f)) { b.reload() }; Wide("Go back", Modifier.weight(1f), look.pick, look.fg, onClick = leave) }
            }
            if (p.detail.isNotEmpty()) {
                Words(if (detail) "Hide the details" else "What went wrong, in detail", Modifier.padding(top = 4.dp)) { detail = !detail }
                if (detail) Say(p.detail, size = 13.sp, color = look.soft)
            }
            Spacer(Modifier.height(150.dp))
        }
    }
}

// ---- Typing an address

private class Idea(val glyph: String, val title: String, val words: String, val go: () -> Unit)

@Composable
internal fun AddressPage(way: Way) {
    val b = way.browser
    val tab = b.current
    val start = tab?.url.orEmpty()
    var text by remember { mutableStateOf(TextFieldValue(start, TextRange(0, start.length))) }
    val words = text.text.trim()
    var live by remember { mutableStateOf(emptyList<String>()) }
    val focus = remember { FocusRequester() }
    fun away() { way.typing = false }
    BackHandler(onBack = ::away)
    LaunchedEffect(Unit) { focus.requestFocus() }
    val remote = b.settings.liveSuggestions && tab?.private != true
    LaunchedEffect(words, remote) {
        if (!remote || words.length < 2 || Typed.read(words) !is Typed.Search) { live = emptyList(); return@LaunchedEffect }
        delay(250)
        val url = b.engine.suggestUrl(words) ?: return@LaunchedEffect
        GeckoWebExecutor(b.runtime).fetch(WebRequest.Builder(url).build(), GeckoWebExecutor.FETCH_FLAGS_ANONYMOUS).accept({ r ->
            val body = r?.body ?: return@accept
            kotlin.concurrent.thread {
                val found = runCatching { Engines.readSuggestions(body.use { String(it.readBytes().copyOf(20_000)).trimEnd('\u0000') }) }.getOrDefault(emptyList())
                android.os.Handler(android.os.Looper.getMainLooper()).post { live = found }
            }
        }, { })
    }
    val ideas = remember(words, live, b.visits) {
        buildList {
            fun match(vararg s: String) = words.split(' ').all { w -> s.any { it.contains(w, true) } }
            when (val t = Typed.read(words)) {
                is Typed.Search -> add(Idea("search", t.words, "Search with ${b.engine.name}") { b.typed(words); away() })
                is Typed.Page -> if (words != start) add(Idea("next", Pages.site(t.url), "Go to this address") { b.typed(words); away() })
                null -> Unit
            }
            if (words.isNotEmpty() && words != start) {
                b.tabs.filter { it !== tab && it.url.isNotEmpty() && it.private == tab?.private && match(it.title, it.url) }.take(2).forEach { t -> add(Idea("tabs", t.name, "Open in a tab. Tap to go there") { b.select(t); away() }) }
                b.bookmarks.filter { match(it.title, it.url, it.folder) }.take(2).forEach { m -> add(Idea("star", m.title, "Your bookmarks") { b.go(m.url); away() }) }
                b.visits.filter { v -> match(v.title, v.url) && b.bookmarks.none { it.url == v.url } }.distinctBy { it.url }.take(3).forEach { v -> add(Idea("rewind", v.title, day(v.at)) { b.go(v.url); away() }) }
                live.filterNot { it.equals(words, true) }.forEach { s -> add(Idea("search", s, "Suggested by ${b.engine.name}") { b.go(b.engine.url(s)); away() }) }
            }
        }
    }
    val c = if (tab?.private == true) Dark else look
    CompositionLocalProvider(LocalLook provides c) {
        Column(Modifier.fillMaxSize().background(c.bg).pointerInput(Unit) { detectTapGestures { } }.statusBarsPadding().navigationBarsPadding().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.padding(start = 12.dp, end = 12.dp, top = 6.dp).widthIn(max = 560.dp).fillMaxWidth().shadow(12.dp, RoundedCornerShape(28.dp)).clip(RoundedCornerShape(28.dp)).background(c.bar).heightIn(min = 56.dp).padding(start = 18.dp, end = 4.dp), Arrangement.spacedBy(11.dp), Alignment.CenterVertically) {
                Glyph(if (tab?.private == true) "mask" else "search", c.link, 21.dp, weight = 2.1f)
                BasicTextField(text, { text = it }, Modifier.weight(1f).focusRequester(focus).semantics { contentDescription = "Search or type an address" }, textStyle = TextStyle(c.fg, 16.sp, FontWeight.SemiBold), singleLine = true, cursorBrush = SolidColor(c.link),
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { if (words.isNotEmpty()) b.typed(words); away() })) { inner ->
                    Box(contentAlignment = Alignment.CenterStart) { if (text.text.isEmpty()) Say(if (tab?.private == true) "Search privately" else "Search or type an address", Modifier.clearAndSetSemantics { }, 16.sp, c.soft, FontWeight.Medium, 1); inner() }
                }
                if (text.text.isNotEmpty()) Tap("x", "Clear", color = c.fg, size = 21.dp) { text = TextFieldValue("") } else Tap("up", "Close", color = c.fg) { away() }
            }
            LazyColumn(Modifier.weight(1f).padding(start = 12.dp, end = 12.dp, top = 8.dp)) {
                itemsIndexed(ideas) { i, idea ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(20.dp)).background(if (i == 0) c.pick else Color.Transparent).clickable(role = Role.Button, onClick = idea.go).padding(horizontal = 14.dp, vertical = 8.dp),
                        Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                        Glyph(idea.glyph, c.link)
                        Column(Modifier.weight(1f)) { Say(idea.title, size = 16.sp, weight = FontWeight.SemiBold, lines = nameLines); Say(idea.words, size = 13.5.sp, color = c.soft, lines = nameLines) }
                    }
                }
                item {
                    if (tab?.private == true) Say("What you type here is not remembered.", Modifier.padding(14.dp), 13.5.sp, c.soft)
                    else if (!b.settings.liveSuggestions) Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                        Say("What you type goes to ${b.engine.name} only when you press Search.", Modifier.padding(horizontal = 4.dp), 13.5.sp, c.soft)
                        if (b.engine.suggest != null) Words("Turn on live suggestions") { b.settings.liveSuggestions = true }
                    }
                }
            }
        }
    }
}

// ---- Tabs

@Composable
internal fun Shot(tab: Tab?, url: String, size: Int = 56) {
    val shape = RoundedCornerShape(16.dp)
    val picture = tab?.thumb
    if (picture != null) Image(picture, null, Modifier.size(size.dp).clip(shape).alpha(if (tab.asleep) .78f else 1f))
    else Box(Modifier.size(size.dp).clip(shape).background(look.pick), Alignment.Center) { Say(Pages.site(url).take(1).uppercase().ifEmpty { "•" }, size = 22.sp, color = look.link, weight = FontWeight.Bold) }
}

@Composable
internal fun TabsPage(way: Way) {
    val b = way.browser
    var private by remember { mutableStateOf(b.current?.private == true) }
    val picked = remember { mutableStateListOf<Tab>() }
    var picking by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    val mine = b.tabs.filter { it.private == private && it.url.isNotEmpty() }
    val awake = mine.filter { !it.asleep }; val asleep = mine.filter { it.asleep }
    LaunchedEffect(Unit) { b.tabs.forEach(b::loadPicture) }
    DisposableEffect(private) { way.privateList = private; onDispose { way.privateList = false } }
    val c = if (private) Dark else look
    BackHandler { if (picking) { picking = false; picked.clear() } else way.page() }
    // The bar steps aside in a long list too, and stays for a screen reader.
    var bar by remember { mutableStateOf(true) }
    val list = rememberLazyListState()
    val watch = remember { object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset { if (consumed.y < -6) bar = false else if (consumed.y > 6) bar = true; return Offset.Zero }
    } }
    val top by remember { derivedStateOf { list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset < 40 } }
    val gone by animateFloatAsState(if (bar || top || picking || screenReader()) 0f else 1f, tween(220), label = "bar")
    CompositionLocalProvider(LocalLook provides c) {
        Box(Modifier.fillMaxSize().background(c.bg).then(if (way.menu) Modifier.clearAndSetSemantics { } else Modifier)) {
            GoreeBehindGlass(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding()) {
                    Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 20.dp, top = 10.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Title(if (picking) "${picked.size} selected" else "All Tabs", Modifier.weight(1f))
                        // Private tabs have their own button under the list.
                        if (mine.isNotEmpty() && !picking && !private) { Words("Close all") { closing = true }; Spacer(Modifier.size(12.dp)) }
                        if (mine.isNotEmpty()) Words(if (picking) "Cancel" else "Select") { picking = !picking; picked.clear() }
                    }
                    Row(Modifier.padding(24.dp, 12.dp, 24.dp, 8.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(c.field).padding(4.dp)) {
                        listOf(false, true).forEach { side ->
                            val on = side == private
                            val n = b.tabs.count { it.private == side && it.url.isNotEmpty() }
                            Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).background(if (!on) Color.Transparent else if (c.dark) Sky else Navy).clickable(role = Role.Tab) { private = side; picking = false; picked.clear() }.semantics { selected = on }, Alignment.Center) {
                                Say(if (side) "Private, $n" else "Open, $n", color = if (!on) c.soft else if (c.dark) Navy else Color.White, weight = FontWeight.Bold)
                            }
                        }
                    }
                    LazyColumn(Modifier.weight(1f).nestedScroll(watch).padding(horizontal = 12.dp), list, contentPadding = PaddingValues(bottom = navRoom + 16.dp)) {
                        if (mine.isEmpty()) item { Say(if (private) "No private tabs. They leave no trail and vanish when you close them." else "No open tabs. Rewind can bring back the ones you closed.", Modifier.padding(12.dp, 24.dp), 16.sp, c.soft) }
                        fun toggle(t: Tab) { if (!picked.remove(t)) picked.add(t) }
                        items(awake, { it.id }) { t -> TabRow(way, t, picking, t in picked) { toggle(t) } }
                        if (asleep.isNotEmpty()) item { Say("Asleep to save memory", Modifier.padding(12.dp, 14.dp, 12.dp, 4.dp).semantics { heading() }, weight = FontWeight.Bold) }
                        items(asleep, { it.id }) { t -> TabRow(way, t, picking, t in picked) { toggle(t) } }
                        if (!picking) item {
                            Row(Modifier.padding(12.dp, 10.dp, 12.dp, 0.dp).fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(22.dp)).background(if (c.dark) c.pick else Navy).clickable(role = Role.Button) {
                                if (private) { b.close(b.tabs.filter { it.private }); private = false } else way.to(Screen.Rewind)
                            }.padding(18.dp, 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                                Glyph(if (private) "x" else "rewind", Gold, 24.dp, weight = 2.1f)
                                Say(if (private) "Close all private tabs" else "Closed something? Rewind", size = 16.sp, color = Color.White, weight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
            ButtonStrip(c.bg)
            if (picking) Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(c.bg).navigationBarsPadding().padding(24.dp, 10.dp, 24.dp, 14.dp), Arrangement.spacedBy(10.dp)) {
                Wide("Bookmark", Modifier.weight(1f), c.pick, c.fg, enabled = picked.isNotEmpty() && !private) { picked.forEach { b.bookmark(it.url, it.name) }; picking = false; picked.clear() }
                Wide(if (picked.size == 1) "Close 1 tab" else "Close ${picked.size} tabs", Modifier.weight(1.4f), enabled = picked.isNotEmpty()) { b.close(picked.toList()); picking = false; picked.clear() }
            } else if (gone < 1f) NavBar(way, b.current, Modifier.align(Alignment.BottomCenter).graphicsLayer { translationY = gone * (size.height + 40.dp.toPx()) }.navPlace(), glass = true, on = "All Tabs", private = private)
            if (closing) Rise({ closing = false }) {
                Title(if (mine.size == 1) "Close your open tab?" else "Close all ${mine.size} open tabs?", size = 22.sp)
                Say("Rewind can bring each one back. Private tabs stay open.", Modifier.padding(top = 6.dp, bottom = 16.dp), 16.sp, c.soft)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Wide("Keep", Modifier.weight(1f), c.pick, c.fg) { closing = false }
                    Wide(if (mine.size == 1) "Close 1 tab" else "Close ${mine.size} tabs", Modifier.weight(1f)) { closing = false; b.close(mine); if (b.tabs.isEmpty()) way.page() }
                }
            }
        }
    }
}

@Composable
private fun TabRow(way: Way, tab: Tab, picking: Boolean, picked: Boolean, toggle: () -> Unit) {
    val b = way.browser
    val here = tab === b.current
    val state = when {
        here -> "You are here"
        !tab.asleep -> "Awake"
        tab.form -> "Asleep. Your form is saved"
        else -> "Asleep. Opens at the same spot"
    }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(if (here || picked) look.pick else Color.Transparent), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).clickable(role = if (picking) Role.Checkbox else Role.Button) { if (picking) toggle() else { b.select(tab); way.page() } }.semantics(mergeDescendants = true) { if (picking) toggleableState = androidx.compose.ui.state.ToggleableState(picked) }.padding(12.dp, 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Shot(tab, tab.url)
            Column(Modifier.weight(1f)) { Say(tab.name, size = 16.sp, weight = FontWeight.SemiBold, lines = nameLines); Say(state, size = 13.5.sp, color = look.soft, lines = nameLines) }
        }
        if (picking) Box(Modifier.size(48.dp), Alignment.Center) { if (picked) Glyph("check", look.link, 24.dp, weight = 2.4f) else Box(Modifier.size(22.dp).border(2.dp, look.soft, CircleShape)) }
        else Tap("x", "Close ${tab.name}") { b.close(listOf(tab)) }
    }
}

// ---- Rewind

@Composable
internal fun RewindPage(way: Way) {
    val b = way.browser
    val now = System.currentTimeMillis()
    BackHandler { way.page() }
    val days = remember(b.moments) { b.moments.groupBy { day(it.at, now) } }
    var opened by remember { mutableStateOf(setOf("Today")) }
    val shown = if (days.keys.none { it in opened }) opened + days.keys.take(1) else opened
    CompositionLocalProvider(LocalLook provides Dark) {
        LazyColumn(Modifier.fillMaxSize().background(Dark.bg).aboveButtons()) {
            item {
                Box(Modifier.fillMaxWidth().height(214.dp)) {
                    Landscape(true, Modifier.fillMaxSize(), "M-10 456C100 430 220 466 400 436", pines = listOf(Pine(330f, 408f, 1f), Pine(356f, 416f, 1.2f)))
                    androidx.compose.foundation.Canvas(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(40.dp)) {
                        val w = size.width; val h = size.height
                        drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(0f, h); lineTo(0f, h * .45f); cubicTo(w * .28f, -h * .25f, w * .59f, h * .8f, w, h * .25f); lineTo(w, h); close() }, Dark.bg)
                    }
                    Row(Modifier.statusBarsPadding().padding(start = 12.dp, end = 24.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Tap("back", "Back", color = Color.White, size = 24.dp) { way.page() }
                        Column { Title("Rewind", color = Color.White); Say(if (b.moments.isEmpty()) "Nothing to go back to yet." else "Go back to any moment.", size = 16.sp, color = Color(0xFFC9DBF5)) }
                    }
                }
            }
            if (b.moments.isEmpty()) item { Say("Pages you open and tabs you close will show up here, so you can pick them up again.", Modifier.padding(24.dp, 10.dp), 16.sp) }
            days.forEach { (name, list) ->
                item(name) {
                    val on = name in shown
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp).heightIn(min = 56.dp).clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button) { opened = if (on) shown - name else shown + name }.semantics { stateDescription = if (on) "Open" else "Closed"; heading() }.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Say(name, Modifier.weight(1f), weight = FontWeight.SemiBold)
                        Say("${list.size} ${if (list.size == 1) "moment" else "moments"}", Modifier.padding(end = 8.dp), color = Dark.soft)
                        Glyph(if (on) "up" else "low", Dark.soft, 18.dp)
                    }
                }
                if (name in shown) itemsIndexed(list, { _, m -> "${m.at}${m.main}${m.closed}" }) { i, m -> MomentRow(way, m, i == 0 && name == "Today", i < list.lastIndex) }
            }
            item {
                Column(Modifier.padding(24.dp, 14.dp).navigationBarsPadding()) {
                    Line()
                    Say("Kept on this phone for ${b.settings.rewindDays} days, encrypted. Private tabs, passwords and card details are never recorded.", Modifier.padding(top = 14.dp), color = Dark.soft)
                    Words("Change this") { way.to(Screen.Settings) }
                }
            }
        }
    }
}

@Composable
private fun MomentRow(way: Way, m: Moment, first: Boolean, more: Boolean) {
    val main = m.page
    val title = if (m.closed) (if (m.pages.size == 1) "You closed ${main.title.ifEmpty { Pages.site(main.url) }}" else "You closed ${m.pages.size} tabs") else main.title.ifEmpty { Pages.site(main.url) }
    val under = if (m.closed) (if (m.pages.size == 1) "Bring it back" else "Bring them back") else if (main.form) "A half-written form, saved" else "${m.pages.size} ${if (m.pages.size == 1) "tab" else "tabs"} open"
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).clickable(role = Role.Button) { way.rewind(m) }.semantics(mergeDescendants = true) { }.padding(horizontal = 24.dp), Arrangement.spacedBy(14.dp)) {
        Say(clock(m.at), Modifier.width(66.dp).padding(top = 8.dp), 14.sp, Dark.soft, FontWeight.SemiBold)
        androidx.compose.foundation.Canvas(Modifier.width(16.dp).fillMaxHeight()) {
            val x = size.width / 2; val y = 19.dp.toPx()
            drawCircle(if (first) Gold else Sky, (if (first) 8 else 5.5f.toInt()).dp.toPx(), Offset(x, y))
            if (more) drawLine(Color(0xFF3B5C91), Offset(x, y + 14.dp.toPx()), Offset(x, size.height), 3.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(1f, 6.dp.toPx())))
        }
        Column(Modifier.weight(1f).heightIn(min = 72.dp).padding(top = 7.dp, bottom = 10.dp)) { Say(title, size = 16.sp, weight = FontWeight.SemiBold, lines = 2); Say(under, color = if (m.closed) Gold else Dark.soft) }
    }
}

// ---- Setup: one landscape that carries on from step to step

@Composable
internal fun Setup(way: Way) {
    val b = way.browser; val s = b.settings
    var step by way::step
    var sheet by remember { mutableStateOf("") }
    var brought by remember { mutableStateOf<Int?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { brought = runCatching { b.import(context.contentResolver.openInputStream(it)!!.use { i -> i.readBytes().decodeToString() }) }.getOrDefault(0) } }
    val role = remember { context.getSystemService(android.app.role.RoleManager::class.java) }
    var isDefault by remember { mutableStateOf(role?.isRoleHeld(android.app.role.RoleManager.ROLE_BROWSER) == true) }
    val askRole = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { isDefault = role?.isRoleHeld(android.app.role.RoleManager.ROLE_BROWSER) == true }
    fun done() { s.ready = true; if (b.tabs.isEmpty()) b.open() }
    BackHandler(step > 1) { step-- }
    val ground = if (step == 3) Color(0xFF0B1A33) else Navy
    val screen = LocalConfiguration.current.screenHeightDp
    Column(Modifier.fillMaxSize().background(ground)) {
        Box(Modifier.fillMaxWidth().height((screen * (if (step == 1) .52f else .37f)).dp)) {
            when (step) {
                1 -> Landscape(false, Modifier.fillMaxSize(), "M-10 452C70 404 170 420 240 396S330 330 268 300S200 262 214 236", label = "A path through blue hills")
                2 -> Landscape(false, Modifier.fillMaxSize(), "M-10 430C70 400 150 400 200 440S330 480 400 420", label = "The path goes on")
                else -> Landscape(true, Modifier.fillMaxSize(), "M-10 400C60 380 120 420 190 400S250 330 262 300", label = "A lit cabin at the end of the path at night") { cabin() }
            }
            androidx.compose.foundation.Canvas(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(56.dp)) {
                val w = size.width; val h = size.height
                drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(0f, h + 1); lineTo(0f, h * .55f); cubicTo(w * .24f, 0f, w * .5f, h * .22f, w * .68f, h * .5f); cubicTo(w * .85f, h * .7f, w * .94f, h * .5f, w, h * .4f); lineTo(w, h + 1); close() }, ground)
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 28.dp)) {
            val pale = Color(0xFFE6F0FF)
            when (step) {
                1 -> {
                    Mark(76.dp)
                    Title("Browse anywhere,\nlose nothing.", Modifier.padding(top = 14.dp), 38.sp, Color.White)
                    Say("Your tabs, your place on the page and what you typed all come back. No account needed.", Modifier.padding(top = 14.dp), 16.sp, Color(0xFFC9DBF5))
                }
                2 -> {
                    Title("Make it yours", size = 27.sp, color = Color.White)
                    Spacer(Modifier.height(8.dp))
                    val big = 20.sp
                    Sentence(Plain("Search with "), Pick(b.engine.name, "Search with ${b.engine.name}. Change") { sheet = "engine" }, size = big, plain = pale, pick = Gold)
                    Sentence(Plain("Bring bookmarks from "), Pick(brought?.let { "a file, $it added" } ?: "a file", "Bring bookmarks from a file") { pickFile.launch(arrayOf("text/html", "application/xhtml+xml", "text/plain")) }, size = big, plain = pale, pick = Gold)
                    Sentence(Plain("Look "), Pick(lookName(s.look), "Look: ${lookName(s.look)}. Change") { sheet = "look" }, size = big, plain = pale, pick = Gold)
                    if (isDefault) Sentence(Plain("Links from other apps open here."), size = big, plain = pale, pick = Gold)
                    else Sentence(Pick("Open links here") { role?.createRequestRoleIntent(android.app.role.RoleManager.ROLE_BROWSER)?.let(askRole::launch) }, Plain(" from other apps."), size = big, plain = pale, pick = Gold)
                    Say("Tap a gold word to change it. You can change all of this later in Settings.", Modifier.padding(top = 12.dp), color = Color(0xFFB3C9E8))
                }
                else -> {
                    Title("It all stays on this phone", size = 27.sp, color = Color.White)
                    Say("Browser saves your open pages for ${s.rewindDays} days so it can bring them back. They are encrypted. Passwords, card details and private tabs are never saved.", Modifier.padding(top = 12.dp), 17.sp, pale)
                    Say("Nothing is sent to GoreeCloud. There are no ads, trackers or paid features.", Modifier.padding(top = 12.dp), 17.sp, pale)
                    Words("Keep pages for less time", Modifier.padding(top = 6.dp), Sky) { sheet = "days" }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(28.dp, 8.dp, 28.dp, 20.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Row(Modifier.semantics { contentDescription = "Step $step of 3" }, Arrangement.spacedBy(8.dp)) {
                (1..3).forEach { i -> Box(Modifier.size(if (i == step) 28.dp else 8.dp, 8.dp).background(if (i <= step) Gold else Color(0xFF3A5480), RoundedCornerShape(4.dp))) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Words(if (step == 1) "Skip" else "Back", color = Color(0xFFC9DBF5)) { if (step == 1) done() else step-- }
                Wide(listOf("Set up", "Next", "Start")[step - 1]) { if (step == 3) done() else step++ }
            }
        }
    }
    Choices(way, sheet) { sheet = "" }
}
internal fun lookName(l: LookChoice) = when (l) { LookChoice.Phone -> "like my phone"; LookChoice.Light -> "light"; LookChoice.Dark -> "dark" }

// ---- Find in page

@Composable
internal fun FindBar(way: Way, tab: Tab) {
    var text by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<GeckoSession.FinderResult?>(null) }
    val focus = remember { FocusRequester() }
    val finder = tab.session?.finder
    fun look(back: Boolean = false) { if (text.isEmpty()) { finder?.clear(); result = null } else finder?.find(text, if (back) GeckoSession.FINDER_FIND_BACKWARDS else 0)?.accept({ result = it }, { }) }
    fun away() { finder?.clear(); way.finding = false }
    BackHandler { away() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val c = look
    Row(Modifier.fillMaxWidth().shadow(16.dp, RoundedCornerShape(30.dp)).clip(RoundedCornerShape(30.dp)).background(c.bar).heightIn(min = 60.dp).padding(start = 18.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        BasicTextField(text, { text = it; look() }, Modifier.weight(1f).focusRequester(focus).semantics { contentDescription = "Find on this page" }, textStyle = TextStyle(c.fg, 16.sp), singleLine = true, cursorBrush = SolidColor(c.link),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { look() })) { inner -> if (text.isEmpty()) Say("Find on this page", size = 16.sp, color = c.soft); inner() }
        if (text.isNotEmpty()) Say(result?.let { if (it.found) "${it.current} of ${it.total}" else "None" }.orEmpty(), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, 13.sp, c.soft)
        Tap("up", "Previous") { look(true) }; Tap("low", "Next") { look() }; Tap("x", "Close find") { away() }
    }
}
