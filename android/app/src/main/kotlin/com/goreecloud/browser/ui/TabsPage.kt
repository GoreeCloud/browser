package com.goreecloud.browser.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.*
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goreecloud.browser.core.Groups
import com.goreecloud.browser.core.Pages
import com.goreecloud.browser.core.TabGroup
import com.goreecloud.browser.engine.Tab
import com.goreecloud.ui.material3.GoreeBehindGlass

/** The colors of [Groups.COLORS], in the same order. */
internal val GroupColors = listOf(Sky, Gold, Color(0xFF2F6F73), Color(0xFFC9512B), Color(0xFF7A4E9E), Color(0xFF1F4F91))

private enum class Picking { Nothing, Group, Some }

/** Every open tab as a small picture of its page, with its own toolbar in place of the bar. */
@Composable
internal fun TabsPage(way: Way) {
    val b = way.browser
    var private by remember { mutableStateOf(b.current?.private == true) }
    var inside by remember { mutableStateOf<String?>(null) }
    var picking by remember { mutableStateOf(Picking.Nothing) }
    val picked = remember { mutableStateListOf<Tab>() }
    var closing by remember { mutableStateOf<List<Tab>?>(null) }
    var about by remember { mutableStateOf<TabGroup?>(null) }
    var editing by remember { mutableStateOf<TabGroup?>(null) }
    fun done() { picking = Picking.Nothing; picked.clear() }

    val side = b.tabs.filter { it.private == private && it.url.isNotEmpty() }
    val group = b.groups.find { it.id == inside }?.takeIf { g -> side.any { it.group == g.id } }
    val shown = if (group == null) side else side.filter { it.group == group.id }
    val cells = if (picking != Picking.Nothing || group != null) shown.map { null to listOf(it) }
        else Groups.cells(shown, { it.group }, b.groups.mapTo(HashSet()) { it.id })
    LaunchedEffect(group == null) { if (group == null) inside = null }
    DisposableEffect(private) { way.privateList = private; onDispose { way.privateList = false } }
    DisposableEffect(Unit) { b.looking = true; onDispose { b.looking = false; b.dropPictures() } }
    val c = if (private) Dark else look
    fun out() { if (picking != Picking.Nothing) done() else if (inside != null) inside = null else way.page() }
    BackHandler { out() }

    // The toolbar steps aside in a long list, and stays for a screen reader.
    var bar by remember { mutableStateOf(true) }
    val grid = rememberLazyGridState(cells.indexOfFirst { (_, tabs) -> b.current in tabs }.coerceAtLeast(0))
    val watch = remember { object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset { if (consumed.y < -6) bar = false else if (consumed.y > 6) bar = true; return Offset.Zero }
    } }
    val top by remember { derivedStateOf { grid.firstVisibleItemIndex == 0 && grid.firstVisibleItemScrollOffset < 40 } }
    val gone by animateFloatAsState(if (bar || top || screenReader()) 0f else 1f, tween(220), label = "bar")

    CompositionLocalProvider(LocalLook provides c) {
        Box(Modifier.fillMaxSize().background(c.bg)) {
            GoreeBehindGlass(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding()) {
                    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 14.dp, top = 8.dp).heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (picking != Picking.Nothing) Tap("x", "Stop choosing", color = c.fg, size = 24.dp) { done() } else Tap("back", "Back", color = c.fg, size = 24.dp) { out() }
                        if (group != null && picking == Picking.Nothing) { Spacer(Modifier.width(4.dp)); Dot(group.color, 16.dp); Spacer(Modifier.width(6.dp)) }
                        Title(if (picking != Picking.Nothing) "${picked.size} selected" else group?.name ?: "Tabs", Modifier.weight(1f).padding(start = 4.dp), 29.sp)
                        if (picking == Picking.Nothing) { if (group != null) Tap("more", "More for the group ${group.name}", color = c.fg, size = 24.dp) { about = group } else Tap("rewind", "Rewind. Bring back a closed tab", color = c.fg, size = 24.dp) { way.to(Screen.Rewind) } }
                    }
                    if (picking == Picking.Nothing && group == null) Row(Modifier.padding(24.dp, 8.dp, 24.dp, 4.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(c.field).padding(4.dp)) {
                        listOf(false, true).forEach { one ->
                            val on = one == private
                            val n = b.tabs.count { it.private == one && it.url.isNotEmpty() }
                            Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).background(if (!on) Color.Transparent else if (c.dark) Sky else Navy).clickable(role = Role.Tab) { private = one; done() }.semantics { selected = on }, Alignment.Center) {
                                Say(if (one) "Private, $n" else "Open, $n", color = if (!on) c.soft else if (c.dark) Navy else Color.White, weight = FontWeight.Bold)
                            }
                        }
                    }
                    LazyVerticalGrid(
                        GridCells.Adaptive(150.dp), Modifier.weight(1f).nestedScroll(watch), grid,
                        PaddingValues(16.dp, 8.dp, 16.dp, if (picking == Picking.Group) 330.dp else navRoom + 20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        if (shown.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { Say(if (private) "No private tabs. They leave no trail and vanish when you close them." else "No open tabs. Rewind can bring back the ones you closed.", Modifier.padding(8.dp, 24.dp), 16.sp, c.soft) }
                        items(cells, { (id, tabs) -> id ?: tabs[0].id }) { (id, tabs) ->
                            val g = id?.let { b.groups.find { g -> g.id == it } }
                            if (g != null) GroupCard(way, g, tabs, { about = g }) { inside = g.id }
                            else TabCard(way, tabs[0], picking != Picking.Nothing, tabs[0] in picked, { if (picking == Picking.Nothing) picking = Picking.Some; if (tabs[0] !in picked) picked.add(tabs[0]) }) { if (!picked.remove(tabs[0])) picked.add(tabs[0]) }
                        }
                    }
                }
            }
            ButtonStrip(c.bg)
            when (picking) {
                Picking.Nothing -> if (gone < 1f) TabsBar(Modifier.align(Alignment.BottomCenter).graphicsLayer { translationY = gone * (size.height + 40.dp.toPx()) }.navPlace(), private, shown.isNotEmpty(),
                    onNew = { way.newTab(private, group?.id) }, onPrivate = { way.newTab(private = true) }, onClose = { closing = shown }, onGroup = { done(); picking = Picking.Group })
                Picking.Group -> GroupSheet(Modifier.align(Alignment.BottomCenter), "Name the group", "", b.groups.size % GroupColors.size, if (picked.size == 1) "Group 1 tab" else "Group ${picked.size} tabs", picked.isNotEmpty()) { name, color -> b.group(picked.toList(), name, color); done(); inside = null }
                Picking.Some -> Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(c.bg).navigationBarsPadding().padding(24.dp, 10.dp, 24.dp, 14.dp), Arrangement.spacedBy(10.dp)) {
                    Wide("Bookmark", Modifier.weight(1f), c.pick, c.fg, enabled = picked.isNotEmpty() && !private) { picked.forEach { b.bookmark(it.url, it.name) }; done() }
                    Wide(if (picked.size == 1) "Close 1 tab" else "Close ${picked.size} tabs", Modifier.weight(1.4f), enabled = picked.isNotEmpty()) { b.close(picked.toList()); done() }
                }
            }
            closing?.let { all -> Rise({ closing = null }) {
                val n = all.size
                Title(if (group != null) "Close this group?" else if (private) "Close all private tabs?" else if (n == 1) "Close your open tab?" else "Close all $n open tabs?", size = 22.sp)
                Say(if (private) "They leave no trail, so they can’t come back." else "Rewind can bring each one back." + if (group == null) " Private tabs stay open." else "", Modifier.padding(top = 6.dp, bottom = 16.dp), 16.sp, c.soft)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Wide("Keep", Modifier.weight(1f), c.pick, c.fg) { closing = null }
                    Wide(if (n == 1) "Close 1 tab" else "Close $n tabs", Modifier.weight(1f)) { closing = null; b.close(all); if (private) private = false; if (b.tabs.isEmpty()) way.page() }
                }
            } }
            about?.let { g -> Rise({ about = null }) {
                val tabs = side.filter { it.group == g.id }
                Row(verticalAlignment = Alignment.CenterVertically) { Dot(g.color, 18.dp); Spacer(Modifier.width(12.dp)); Title(g.name, size = 22.sp) }
                Spacer(Modifier.height(8.dp))
                Act("edit", "Change name or color") { about = null; editing = g }
                Act("tabs", "Take the tabs out of the group") { about = null; b.ungroup(g.id) }
                Act("x", if (tabs.size == 1) "Close its tab" else "Close its ${tabs.size} tabs") { about = null; b.close(tabs) }
            } }
            editing?.let { g ->
                BackHandler { editing = null }
                Box(Modifier.fillMaxSize().background(Color(0x66081630)).clickable(onClickLabel = "Close") { editing = null })
                GroupSheet(Modifier.align(Alignment.BottomCenter), "Name the group", g.name, g.color, "Save", true) { name, color -> b.rename(g.id, name, color); editing = null }
            }
        }
    }
}

@Composable
private fun Act(glyph: String, name: String, go: () -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 54.dp).clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button, onClick = go).padding(horizontal = 6.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
) { Glyph(glyph, look.link); Say(name, Modifier.weight(1f), 16.sp, weight = FontWeight.Medium) }

/** A group's color. The thin edge keeps navy visible at night. */
@Composable
private fun Dot(color: Int, size: Dp) = Box(Modifier.size(size).background(GroupColors[color.coerceIn(GroupColors.indices)], CircleShape).border(1.dp, look.soft.copy(alpha = .5f), CircleShape))

/** What the page looked like when someone last left it, or its first letter when it has not been on screen yet. */
@Composable
private fun Preview(way: Way, tab: Tab, modifier: Modifier, letter: Int = 34, lit: Boolean = false) {
    LaunchedEffect(tab.id, tab.thumb == null) { way.browser.loadPicture(tab) }
    val picture = tab.thumb
    Box(modifier.background(if (lit) look.bg else look.pick), Alignment.Center) {
        if (picture != null) Image(picture, null, Modifier.fillMaxSize().alpha(if (tab.asleep) .86f else 1f), Alignment.TopCenter, ContentScale.Crop)
        else Say(Pages.site(tab.url).take(1).uppercase().ifEmpty { "•" }, size = letter.sp, color = look.link, weight = FontWeight.Bold)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TabCard(way: Way, tab: Tab, picking: Boolean, picked: Boolean, hold: () -> Unit, toggle: () -> Unit) {
    val b = way.browser
    val here = tab === b.current
    val state = when {
        here -> "You are here"
        !tab.asleep -> "Awake"
        tab.form -> "Asleep, form saved"
        else -> "Asleep, same spot"
    }
    val shape = RoundedCornerShape(22.dp)
    val lit = if (picking) picked else here
    Column(
        Modifier.fillMaxWidth().clip(shape).background(if (lit) look.pick else look.field).then(if (lit) Modifier.border(3.dp, Gold, shape) else Modifier)
            .combinedClickable(role = if (picking) Role.Checkbox else Role.Button, onLongClickLabel = "Choose several", onLongClick = hold) { if (picking) toggle() else { b.select(tab); way.page() } }
            .semantics(mergeDescendants = true) { if (picking) toggleableState = ToggleableState(picked) },
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 13.dp), verticalAlignment = Alignment.CenterVertically) {
            Say(tab.name, Modifier.weight(1f), 14.sp, weight = FontWeight.SemiBold, lines = 1)
            if (!picking) Tap("x", "Close ${tab.name}", size = 18.dp) { b.close(listOf(tab)) }
            else Box(Modifier.padding(start = 6.dp, end = 11.dp).size(24.dp).then(if (picked) Modifier.background(Gold, CircleShape) else Modifier.border(2.dp, look.soft, CircleShape)), Alignment.Center) { if (picked) Glyph("check", Navy, 15.dp, weight = 3f) }
        }
        Preview(way, tab, Modifier.padding(horizontal = 7.dp).fillMaxWidth().aspectRatio(1.38f).clip(RoundedCornerShape(14.dp)), lit = lit)
        Say(state, Modifier.padding(13.dp, 6.dp, 8.dp, 9.dp), 12.5.sp, look.soft, lines = nameLines)
    }
}

@Composable
private fun GroupCard(way: Way, group: TabGroup, tabs: List<Tab>, onMore: () -> Unit, onOpen: () -> Unit) {
    val here = tabs.any { it === way.browser.current }
    val shape = RoundedCornerShape(22.dp)
    val count = if (tabs.size == 1) "1 tab" else "${tabs.size} tabs"
    Column(
        Modifier.fillMaxWidth().clip(shape).background(if (here) look.pick else look.field).then(if (here) Modifier.border(3.dp, Gold, shape) else Modifier)
            .clickable(role = Role.Button, onClickLabel = "Open the group", onClick = onOpen).semantics(mergeDescendants = true) { },
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 13.dp), verticalAlignment = Alignment.CenterVertically) {
            Dot(group.color, 13.dp); Spacer(Modifier.width(8.dp))
            Say(group.name, Modifier.weight(1f), 14.sp, weight = FontWeight.SemiBold, lines = 1)
            Tap("more", "More for the group ${group.name}", onClick = onMore)
        }
        // Three pages and the number of tabs.
        Column(Modifier.padding(horizontal = 7.dp).fillMaxWidth().aspectRatio(1.38f), Arrangement.spacedBy(6.dp)) {
            @Composable fun RowScope.small(tab: Tab?) { val m = Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(11.dp)); if (tab == null) Box(m.background(look.bg)) else Box(m.clearAndSetSemantics { }) { Preview(way, tab, Modifier.fillMaxSize(), 18, here) } }
            Row(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) { small(tabs.getOrNull(0)); small(tabs.getOrNull(1)) }
            Row(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
                small(tabs.getOrNull(2))
                Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(11.dp)).background(look.bg).clearAndSetSemantics { }, Alignment.Center) { Say("${tabs.size}", size = 17.sp, weight = FontWeight.Bold, lines = 1) }
            }
        }
        Say(if (here) "$count. You are here" else "$count in this group", Modifier.padding(13.dp, 6.dp, 8.dp, 9.dp), 12.5.sp, look.soft, lines = nameLines)
    }
}

/** A name and a color, for a new group or an old one. */
@Composable
private fun GroupSheet(modifier: Modifier, title: String, name: String, color: Int, button: String, ready: Boolean, onDone: (String, Int) -> Unit) {
    var words by remember { mutableStateOf(name) }
    var dot by remember { mutableIntStateOf(color) }
    Column(modifier.navigationBarsPadding().imePadding().padding(12.dp).widthIn(max = 560.dp).fillMaxWidth().shadow(14.dp, RoundedCornerShape(30.dp)).clip(RoundedCornerShape(30.dp)).background(look.sheet).clickable(enabled = false) { }.padding(18.dp, 18.dp, 18.dp, 16.dp)) {
        Entry(words, { words = it.take(Groups.LONGEST) }, title, hint = "For example, Winter trip")
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), Arrangement.SpaceBetween) {
            GroupColors.forEachIndexed { i, paint ->
                val on = i == dot
                Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.RadioButton) { dot = i }.semantics { selected = on; contentDescription = Groups.COLORS[i] }, Alignment.Center) {
                    if (on) Box(Modifier.size(42.dp).border(3.dp, look.fg, CircleShape))
                    Box(Modifier.size(28.dp).background(paint, CircleShape).border(1.dp, look.soft.copy(alpha = .5f), CircleShape))
                }
            }
        }
        Wide(if (ready) button else "Choose tabs to group", Modifier.fillMaxWidth(), enabled = ready) { onDone(words, dot) }
    }
}
