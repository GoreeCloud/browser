package com.goreecloud.browser.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goreecloud.browser.core.Engines
import com.goreecloud.browser.core.FileNames
import com.goreecloud.browser.core.Pages
import com.goreecloud.browser.data.CookieChoice
import com.goreecloud.browser.data.LookChoice
import com.goreecloud.browser.engine.Ask
import com.goreecloud.browser.engine.Reply
import com.goreecloud.browser.engine.Want
import com.goreecloud.ui.material3.GoreeSecretScreen
import kotlinx.coroutines.launch
import org.mozilla.geckoview.GeckoSession.PromptDelegate.DateTimePrompt.Type

@Composable
private fun Item(glyph: String, name: String, end: String = "", onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Glyph(glyph, look.link); Say(name, Modifier.weight(1f), 16.sp, weight = FontWeight.Medium); if (end.isNotEmpty()) Say(end, size = 14.sp, color = look.soft)
    }
}

@Composable
internal fun MenuSheet(way: Way) {
    val b = way.browser; val tab = b.current
    val page = way.screen == Screen.Page && tab != null && tab.url.isNotEmpty()
    fun away() { way.menu = false }
    BackHandler { away() }
    Box(Modifier.fillMaxSize().background(Color(0x66081630)).pointerInput(Unit) { detectTapGestures { away() } }.semantics { contentDescription = "Close"; onClick { away(); true } }) {
        Column(
            Modifier.align(Alignment.BottomCenter).statusBarsPadding().padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = navRoom + 8.dp).widthIn(max = 560.dp).fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(look.sheet)
                .pointerInput(Unit) { detectTapGestures { } }.semantics { isTraversalGroup = true; paneTitle = "Menu" }.verticalScroll(rememberScrollState()).padding(14.dp),
        ) {
            Box(Modifier.fillMaxWidth().heightIn(min = 92.dp).clip(RoundedCornerShape(22.dp)).clickable(role = Role.Button) { way.to(Screen.Rewind) }.semantics(mergeDescendants = true) { }) {
                Landscape(true, Modifier.matchParentSize(), "M-10 506C80 496 200 516 400 498", sun = Offset(330f, 196f), pines = listOf(Pine(336f, 470f, .75f), Pine(360f, 478f, 1f)))
                Row(Modifier.padding(start = 18.dp, end = 18.dp, top = 13.dp, bottom = 26.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Glyph("rewind", Gold, 30.dp, weight = 2f)
                    Column { Say("Rewind", size = 18.sp, color = Color.White, weight = FontWeight.Bold); Say("Bring back a tab, a page or a form", color = Color(0xFFC9DBF5)) }
                }
            }
            Spacer(Modifier.height(10.dp))
            if (page) {
                val marked = b.isBookmarked(tab.url)
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    @Composable fun quick(glyph: String, name: String, go: () -> Unit) = Column(
                        Modifier.weight(1f).fillMaxHeight().heightIn(min = 66.dp).clip(RoundedCornerShape(20.dp)).background(look.field).clickable(role = Role.Button) { away(); go() }.semantics(mergeDescendants = true) { }.padding(vertical = 8.dp),
                        Arrangement.spacedBy(5.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
                    ) { Glyph(glyph, look.fg); val s = androidx.compose.ui.platform.LocalDensity.current.fontScale; Say(name, size = (13f * minOf(s, 1.15f) / s).sp, weight = FontWeight.SemiBold, lines = 1) }
                    quick("star", if (marked) "Saved" else "Bookmark") { if (marked) b.unbookmark(b.bookmarks.filter { it.url == tab.url }.mapTo(HashSet()) { it.id }) else b.bookmark(tab.url, tab.name) }
                    quick("share", "Share") { b.share(tab.url) }
                    quick("find", "Find") { way.finding = true }
                    quick("reload", "Reload") { b.reload() }
                }
                Spacer(Modifier.height(10.dp))
            }
            Item("plus", "New Tab") { way.newTab() }
            Item("down", "Downloads", b.downloads.list.count { it.state == com.goreecloud.browser.engine.Download.Is.Running }.takeIf { it > 0 }?.let { "$it running" }.orEmpty()) { way.to(Screen.Downloads) }
            Item("star", "Bookmarks") { way.to(Screen.Bookmarks) }
            if (page) Item("desk", "Desktop site", if (tab.desktop) "On" else "Off") { away(); b.desktop(!tab.desktop) }
            Item("mask", "New private tab") { way.newTab(private = true) }
            val start = rememberCoroutineScope()
            Item("gear", "Settings") { start.launch { way.settings.scrollTo(0) }; way.to(Screen.Settings) }
        }
        NavBar(way, tab, Modifier.align(Alignment.BottomCenter).navPlace(), glass = false, on = "Menu", private = if (way.screen == Screen.Tabs) way.privateList else tab?.private == true)
    }
}

@Composable
internal fun BlockedSheet(way: Way) {
    val tab = way.browser.current ?: return
    Rise({ way.blocked = false }) {
        Title("Blocked on this page", size = 22.sp)
        Say("${if (tab.blocked.size == 1) "One ad or tracker" else "${tab.blocked.size} ads and trackers"} tried to load on ${Pages.site(tab.url)}. ${if (tab.blocked.size == 1) "It was stopped." else "All of them were stopped."}", Modifier.padding(top = 6.dp, bottom = 10.dp), 16.sp, look.soft)
        tab.blocked.take(60).forEach { Say(it, Modifier.fillMaxWidth().padding(vertical = 9.dp), 16.sp, weight = FontWeight.Medium); Line() }
        // A private tab's site is never written down, so there it lasts until Browser closes.
        Words("Something not working? Turn protection off here", Modifier.padding(top = 6.dp)) { way.blocked = false; way.browser.protection.free(tab.url, keep = !tab.private) }
        Words("Clear what ${Pages.site(tab.url)} saved here") { way.browser.clearSite(tab.url); way.blocked = false; way.browser.reload() }
        Wide("Close", Modifier.fillMaxWidth()) { way.blocked = false }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AskSheet(way: Way, ask: Ask) {
    val b = way.browser
    fun end(answer: () -> Unit) { b.answered(ask); answer() }
    fun no() = end { ask.refuse() }
    key(ask) {
        when (ask) {
            is Ask.Permission -> Rise(::no) {
                Glyph(ask.want.icon, look.link, 40.dp, weight = 1.7f)
                Title(ask.want.question.format(ask.site), Modifier.padding(top = 10.dp, bottom = 6.dp), 24.sp)
                Say(when (ask.want) {
                    Want.Location -> "The site gets your location only while it is open."
                    Want.HomeNetwork -> "It could see printers, cameras and other devices at home. Most sites don’t need this."
                    Want.Protected -> "The video service checks this phone before it plays."
                    Want.Cookies -> "It could recognize you on other sites that use it too."
                    else -> "Your phone shows a dot while it is in use."
                }, Modifier.padding(bottom = 16.dp), 16.sp, look.soft)
                val brief = ask.want == Want.Camera || ask.want == Want.Microphone || ask.want == Want.CameraAndMicrophone
                Wide("Only this time", Modifier.fillMaxWidth()) { end { ask.answer(Reply.Once, false) } }
                if (!brief) { Spacer(Modifier.height(8.dp)); Wide("While I use this site", Modifier.fillMaxWidth(), look.pick, look.fg) { end { ask.answer(Reply.While, false) } } }
                Spacer(Modifier.height(8.dp))
                Wide(if (ask.want == Want.Location) "Don’t share" else "Don’t allow", Modifier.fillMaxWidth(), look.pick, look.fg) { end { ask.answer(Reply.No, false) } }
                if (ask.canBeRough) Words("Share a rough area instead", Modifier.fillMaxWidth()) { end { ask.answer(Reply.Once, true) } }
            }
            is Ask.Message -> Rise(::no) {
                Say("${ask.site} says", color = look.soft, weight = FontWeight.SemiBold)
                Say(ask.text.take(2000), Modifier.padding(top = 8.dp, bottom = 18.dp), 18.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ask.no?.let { Wide(it, Modifier.weight(1f), look.pick, look.fg) { end { ask.answer(false) } } }
                    Wide(ask.yes, Modifier.weight(1f)) { end { ask.answer(true) } }
                }
            }
            is Ask.Words -> Rise(::no) {
                var text by remember { mutableStateOf(ask.start) }
                Say("${ask.site} asks", Modifier.padding(bottom = 8.dp), color = look.soft, weight = FontWeight.SemiBold)
                Entry(text, { text = it }, ask.text.take(1000).ifEmpty { "Your answer" })
                Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(10.dp)) { Wide("Cancel", Modifier.weight(1f), look.pick, look.fg, onClick = ::no); Wide("OK", Modifier.weight(1f)) { end { ask.answer(text) } } }
            }
            is Ask.SignIn -> GoreeSecretScreen(way.screenshots) {
                Rise(::no) {
                    var name by remember { mutableStateOf("") }; var word by remember { mutableStateOf("") }
                    Title("Sign in to ${ask.site}", size = 22.sp)
                    Say(if (ask.secure) "The site asks for a name and password." else "This connection isn’t secure. Others on the network could read what you type.", Modifier.padding(top = 4.dp, bottom = 14.dp), color = look.soft)
                    Entry(name, { name = it }, "User name", options = KeyboardOptions(autoCorrectEnabled = false))
                    Spacer(Modifier.height(12.dp))
                    Entry(word, { word = it }, "Password", options = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password), change = PasswordVisualTransformation())
                    Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(10.dp)) { Wide("Cancel", Modifier.weight(1f), look.pick, look.fg, onClick = ::no); Wide("Sign in", Modifier.weight(1f)) { end { ask.answer(name, word) } } }
                }
            }
            is Ask.Choose -> Rise(::no) {
                val picked = remember { mutableStateListOf<String>().apply { addAll(ask.choices.filter { it.chosen }.map { it.id }) } }
                Title(if (ask.several) "Pick any" else "Pick one", size = 22.sp); Spacer(Modifier.height(6.dp))
                ask.choices.take(400).forEach { c ->
                    if (c.heading) Say(c.label, Modifier.padding(top = 12.dp, bottom = 2.dp), color = look.soft, weight = FontWeight.Bold)
                    else {
                        val on = c.id in picked
                        Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).clip(RoundedCornerShape(18.dp)).background(if (on) look.pick else Color.Transparent).clickable(!c.off, role = if (ask.several) Role.Checkbox else Role.RadioButton) {
                            if (!ask.several) end { ask.answer(listOf(c.id)) } else if (!picked.remove(c.id)) picked.add(c.id)
                        }.semantics { selected = on }.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Say(c.label, Modifier.weight(1f), 16.sp, if (c.off) look.soft.copy(alpha = .7f) else look.fg, if (on) FontWeight.Bold else FontWeight.Medium)
                            if (on) Glyph("check", look.link)
                        }
                    }
                }
                if (ask.several) Wide("Done", Modifier.fillMaxWidth().padding(top = 10.dp)) { end { ask.answer(picked.toList()) } }
            }
            is Ask.Time -> Rise(::no) { TimeAsk(ask) { answer -> end { ask.answer(answer) } } }
            is Ask.Save -> Rise(::no) {
                Glyph(if (ask.risky) "warn" else "down", look.link, 40.dp, weight = 1.7f)
                Title("Save ${ask.name}?", Modifier.padding(top = 10.dp, bottom = 6.dp), 22.sp)
                Say("${FileNames.size(ask.size)}, from ${ask.site}." + if (ask.risky) " This kind of file can install or run something. Save it only if you trust the site." else " It goes to your Downloads folder.", Modifier.padding(bottom = 16.dp), 16.sp, look.soft)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Wide("Don’t save", Modifier.weight(1f), if (ask.risky) Gold else look.pick, if (ask.risky) Navy else look.fg, onClick = ::no)
                    Wide("Save", Modifier.weight(1f), if (ask.risky) look.pick else Gold, if (ask.risky) look.fg else Navy) { end { ask.answer(true) }; way.to(Screen.Downloads) }
                }
            }
            is Ask.Link -> Rise(::no) {
                if (ask.text.isNotEmpty()) Title(ask.text.take(120), size = 20.sp)
                Say(ask.url.take(300), Modifier.padding(top = 4.dp, bottom = 10.dp), 13.5.sp, look.soft, lines = 3)
                val same = ask.tab.private
                Item("plus", "Open in a new tab") { end { b.open(ask.url, ask.tab.space, private = same) } }
                Item("tabs", "Open behind this page") { end { b.open(ask.url, ask.tab.space, select = false, private = same) } }
                if (!same) Item("mask", "Open in a private tab") { end { b.open(ask.url, private = true) } }
                val clip = androidx.compose.ui.platform.LocalContext.current.getSystemService(android.content.ClipboardManager::class.java)
                Item("copy", "Copy the address") { end { clip?.setPrimaryClip(android.content.ClipData.newPlainText("Address", way.browser.tidy(ask.url))) } }
                Item("share", "Share") { end { b.share(ask.url) } }
                if (ask.image != null && ask.image != ask.url) Item("file", "Open the picture") { end { b.open(ask.image, ask.tab.space, private = same) } }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeAsk(ask: Ask.Time, answer: (String?) -> Unit) {
    fun two(n: Int) = n.toString().padStart(2, '0')
    val utc = java.util.TimeZone.getTimeZone("UTC")
    val needsDay = ask.type != Type.TIME
    val needsTime = ask.type == Type.TIME || ask.type == Type.DATETIME_LOCAL
    val day = rememberDatePickerState(runCatching { java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).apply { timeZone = utc }.parse(ask.start.take(10))!!.time }.getOrNull() ?: System.currentTimeMillis())
    val clock = ask.start.substringAfter('T', ask.start).split(':').mapNotNull { it.take(2).toIntOrNull() }.takeIf { it.size >= 2 && ':' in ask.start } ?: listOf(12, 0)
    val time = rememberTimePickerState(clock[0].coerceIn(0, 23), clock[1].coerceIn(0, 59))
    Title(if (needsDay && needsTime) "Pick a day and time" else if (needsDay) "Pick a day" else "Pick a time", size = 22.sp)
    Spacer(Modifier.height(8.dp))
    if (needsDay) DatePicker(day, title = null, headline = null, showModeToggle = false)
    if (needsTime) TimePicker(time, Modifier.align2())
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Wide("Cancel", Modifier.weight(1f), look.pick, look.fg) { answer(null) }
        Wide("OK", Modifier.weight(1f)) {
            val c = java.util.Calendar.getInstance(utc).apply { timeInMillis = day.selectedDateMillis ?: System.currentTimeMillis() }
            val date = "${c.get(java.util.Calendar.YEAR)}-${two(c.get(java.util.Calendar.MONTH) + 1)}-${two(c.get(java.util.Calendar.DAY_OF_MONTH))}"
            val at = "${two(time.hour)}:${two(time.minute)}"
            answer(when (ask.type) {
                Type.TIME -> at
                Type.DATETIME_LOCAL -> "${date}T$at"
                Type.MONTH -> date.take(7)
                Type.WEEK -> java.util.GregorianCalendar(utc).run { firstDayOfWeek = java.util.Calendar.MONDAY; minimalDaysInFirstWeek = 4; timeInMillis = c.timeInMillis; "$weekYear-W${two(get(java.util.Calendar.WEEK_OF_YEAR))}" }
                else -> date
            })
        }
    }
}
private fun Modifier.align2() = fillMaxWidth()

/** The choices behind the underlined words in Settings and setup. */
@Composable
internal fun Choices(way: Way, which: String, onAway: () -> Unit) {
    val b = way.browser; val s = b.settings
    when (which) {
        "engine" -> {
            var own by remember { mutableStateOf(false) }
            if (!own) {
                val mine = Engines.own(s.searchServer)
                val list = listOf((if (mine == null) "add" else Engines.OWN) to "GoreeCloud Search") + Engines.outside.map { it.id to it.name } + (if (mine == null) emptyList() else listOf("add" to "Change your search server"))
                Rise(onAway) {
                    Title("Search with", size = 22.sp); Spacer(Modifier.height(8.dp))
                    list.forEach { (id, name) ->
                        val on = id == b.engine.id
                        Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).clip(RoundedCornerShape(20.dp)).background(if (on) look.pick else Color.Transparent).clickable(role = Role.RadioButton) { if (id == "add") own = true else { s.engine = id; onAway() } }.semantics { selected = on }.padding(horizontal = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Say(name, size = 16.sp, weight = if (on) FontWeight.Bold else FontWeight.Medium)
                                if (id == "add" && mine == null) Say("Add your server. Until then, Startpage searches.", size = 14.sp, color = look.soft)
                            }
                            if (on) Glyph("check", look.link) else if (id == "add") Glyph("next", look.soft, 20.dp)
                        }
                    }
                    Say("No search engine pays to be here.", Modifier.padding(top = 10.dp, bottom = 8.dp), 14.sp, look.soft)
                }
            } else Rise(onAway) {
                var address by remember { mutableStateOf(s.searchServer) }
                val good = Engines.own(address) != null
                Title("Your own GoreeCloud Search", size = 22.sp)
                Say("Enter the address of the server you run, or one you were invited to.", Modifier.padding(top = 4.dp, bottom = 14.dp), color = look.soft)
                Entry(address, { address = it }, "Address", hint = "https://", options = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri))
                if (address.isNotBlank() && !good) Say("It needs https, unless it is on your home network.", Modifier.padding(top = 8.dp), 14.sp, look.soft)
                Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(10.dp)) {
                    if (s.searchServer.isNotEmpty()) Wide("Remove", Modifier.weight(1f), look.pick, look.fg) { s.searchServer = ""; if (s.engine == Engines.OWN) s.engine = ""; onAway() }
                    else Wide("Cancel", Modifier.weight(1f), look.pick, look.fg, onClick = onAway)
                    Wide("Use it", Modifier.weight(1f), enabled = good) { s.searchServer = address.trim(); s.engine = Engines.OWN; onAway() }
                }
            }
        }
        "look" -> PickOne("Look", LookChoice.entries.map { it to lookName(it).replaceFirstChar(Char::uppercase) }, s.look, onAway) { s.look = it; b.apply() }
        "days" -> PickOne("Keep my pages for", listOf(1 to "1 day", 7 to "7 days", 30 to "30 days", 90 to "90 days"), s.rewindDays, onAway, "Older pages are deleted from this phone.") { s.rewindDays = it; b.apply() }
        "clear" -> Rise(onAway) {
            Title("Clear all cookies and site data?", size = 22.sp)
            Say("You’ll be signed out of every website. Your tabs, bookmarks and Rewind stay.", Modifier.padding(top = 6.dp, bottom = 16.dp), 16.sp, look.soft)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Wide("Keep", Modifier.weight(1f), look.pick, look.fg, onClick = onAway); Wide("Clear", Modifier.weight(1f)) { b.clearSites(); onAway() } }
        }
        "forget" -> Rise(onAway) {
            Title("Forget everything in Rewind?", size = 22.sp)
            Say("Every moment and today’s trail are deleted from this phone. Your open tabs and bookmarks stay. This can’t be undone.", Modifier.padding(top = 6.dp, bottom = 16.dp), 16.sp, look.soft)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Wide("Keep", Modifier.weight(1f), look.pick, look.fg, onClick = onAway); Wide("Forget", Modifier.weight(1f)) { b.forgetEverything(); onAway() } }
        }
    }
}
