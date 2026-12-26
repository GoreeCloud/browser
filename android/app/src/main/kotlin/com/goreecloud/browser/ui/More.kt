package com.goreecloud.browser.ui

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goreecloud.browser.BuildConfig
import com.goreecloud.browser.core.Bookmark
import com.goreecloud.browser.core.Bookmarks
import com.goreecloud.browser.core.DAY
import com.goreecloud.browser.core.FileNames
import com.goreecloud.browser.core.Pages
import com.goreecloud.browser.data.CookieChoice
import com.goreecloud.browser.engine.Download
import com.goreecloud.ui.material3.GoreeAi
import com.goreecloud.ui.material3.GoreeAiSettings
import com.goreecloud.ui.material3.GoreeScreenshotMode
import com.goreecloud.ui.material3.GoreeScreenshotSettings
import java.net.URLEncoder

private const val HOME = "https://github.com/GoreeCloud/browser"

// ---- Downloads

@Composable
private fun FileRow(glyph: String, name: String, words: String, action: String?, onAction: () -> Unit, more: (@Composable () -> Unit)? = null, below: (@Composable () -> Unit)? = null) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(vertical = 12.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(look.pick), Alignment.Center) { Glyph(glyph, look.fg) }
            Column(Modifier.weight(1f)) { Say(name, size = 16.sp, weight = FontWeight.SemiBold, lines = 2); Say(words, size = 14.sp, color = look.soft) }
            action?.let { Words(it, onClick = onAction) }
            more?.invoke()
        }
        below?.invoke()
        Line()
    }
}

@Composable
internal fun DownloadsPage(way: Way) {
    val d = way.browser.downloads
    var asked by remember { mutableStateOf<Download?>(null) }
    Sheetless("Downloads", { way.page() }, "Saved in your phone’s Downloads folder", scroll = false) {
        LazyColumn(Modifier.weight(1f).padding(horizontal = 24.dp)) {
            if (d.list.isEmpty()) item { Say("Nothing here yet. Files you save from websites appear here.", Modifier.padding(vertical = 24.dp), 16.sp, look.soft) }
            items(d.list, { it.id }) { f ->
                val part = if (f.total > 0) (f.done * 100 / f.total).toInt().coerceIn(0, 100) else -1
                val words = when (f.state) {
                    Download.Is.Running -> (if (part >= 0) "$part%." else "${FileNames.size(f.done)} so far.") + if (f.secondsLeft >= 0) " About ${left(f.secondsLeft)} left" else ""
                    Download.Is.Paused -> "Paused at ${FileNames.size(f.done)}" + if (f.total > 0) " of ${FileNames.size(f.total)}" else ""
                    Download.Is.Stopped -> "Stopped at ${FileNames.size(f.done)}" + if (f.total > 0) " of ${FileNames.size(f.total)}" else ""
                    Download.Is.Done -> if (f.risky) "Can install or run something. Kept closed" else "${FileNames.size(f.done)}. ${day(f.at)} at ${clock(f.at)}"
                }
                val (action, go) = when (f.state) {
                    Download.Is.Running -> "Pause" to { d.pause(f) }
                    Download.Is.Paused, Download.Is.Stopped -> "Resume" to { d.resume(f) }
                    Download.Is.Done -> (if (f.risky) "Review" else "Open") to { if (f.risky) asked = f else d.open(f); Unit }
                }
                FileRow(if (f.risky) "warn" else "file", f.name, words, action, go, { Tap("more", "More for ${f.name}") { asked = f } }) {
                    if (f.state == Download.Is.Running && part >= 0) Box(Modifier.padding(start = 62.dp, bottom = 12.dp).fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(look.line).semantics { contentDescription = "$part percent done" }) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(part / 100f).background(look.link))
                    }
                }
            }
            item { Say("Browser never opens a download by itself.", Modifier.padding(vertical = 18.dp).navigationBarsPadding(), color = look.soft) }
        }
    }
    asked?.let { f ->
        Rise({ asked = null }) {
            Title(f.name, size = 20.sp)
            Say(if (f.risky) "This file can install an app or run commands. If you didn’t mean to download it, delete it. To install it, open it yourself in the Files app." else "From ${Pages.site(f.url)}", Modifier.padding(top = 6.dp, bottom = 16.dp), 16.sp, look.soft)
            Wide("Delete the file", Modifier.fillMaxWidth(), if (f.risky) Gold else look.pick, if (f.risky) Navy else look.fg) { d.remove(f, true); asked = null }
            Spacer(Modifier.height(8.dp))
            if (f.state == Download.Is.Done) { Wide("Take it off this list, keep the file", Modifier.fillMaxWidth(), look.pick, look.fg) { d.remove(f, false); asked = null }; Spacer(Modifier.height(8.dp)) }
            Wide(if (f.risky) "Show it in Files" else "Close", Modifier.fillMaxWidth(), look.pick, look.fg) { if (f.risky) d.open(f); asked = null }
        }
    }
}
private fun left(seconds: Long) = if (seconds < 60) "$seconds seconds" else if (seconds < 3600) "${seconds / 60 + 1} minutes" else "${seconds / 3600 + 1} hours"

// ---- Bookmarks

@Composable
internal fun BookmarksPage(way: Way) {
    val b = way.browser
    val context = LocalContext.current
    var folder by remember { mutableStateOf<String?>(null) }
    var search by remember { mutableStateOf("") }
    var asked by remember { mutableStateOf<Bookmark?>(null) }
    var said by remember { mutableStateOf("") }
    val bring = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let {
        said = runCatching { b.import(context.contentResolver.openInputStream(it)!!.use { i -> i.readBytes().decodeToString() }) }.fold({ n -> if (n == 0) "No new bookmarks in that file." else "$n bookmarks added." }, { "That file couldn’t be read." }) } }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/html")) { uri -> uri?.let {
        said = runCatching { context.contentResolver.openOutputStream(it)!!.use { o -> o.write(Bookmarks.export(b.bookmarks).toByteArray()) } }.fold({ "Bookmarks saved." }, { "They couldn’t be saved there." }) } }
    fun up() { if (search.isNotEmpty()) search = "" else if (folder != null) folder = null else way.page() }
    Sheetless(folder ?: "Bookmarks", ::up, scroll = false) {
        Entry(search, { search = it }, "Find a bookmark", Modifier.padding(24.dp, 10.dp, 24.dp, 4.dp))
        LazyColumn(Modifier.weight(1f).padding(horizontal = 24.dp)) {
            val found = b.bookmarks.filter { m -> if (search.isNotBlank()) listOf(m.title, m.url, m.folder).any { it.contains(search.trim(), true) } else m.folder == folder.orEmpty() }
            if (said.isNotEmpty()) item { Say(said, Modifier.padding(vertical = 10.dp).semantics { liveRegion = LiveRegionMode.Polite }, weight = FontWeight.SemiBold) }
            if (folder == null && search.isBlank()) items(b.bookmarks.filter { it.folder.isNotEmpty() }.groupBy { it.folder }.toSortedMap().toList(), { "f-" + it.first }) { (name, list) ->
                Box(Modifier.clickable(role = Role.Button) { folder = name }) { FileRow("folder", name, "${list.size} ${if (list.size == 1) "bookmark" else "bookmarks"}", null, { }, { Glyph("next", look.soft, 20.dp) }) }
            }
            if (b.bookmarks.isEmpty()) item { Say("No bookmarks yet. Open a page and choose Bookmark in the menu.", Modifier.padding(vertical = 18.dp), 16.sp, look.soft) }
            else if (found.isEmpty() && search.isNotBlank()) item { Say("Nothing matches.", Modifier.padding(vertical = 18.dp), 16.sp, look.soft) }
            else if (found.isNotEmpty() && folder == null && search.isBlank() && found.size < b.bookmarks.size) item { Say("Not in a folder", Modifier.padding(top = 16.dp, bottom = 4.dp).semantics { heading() }, weight = FontWeight.Bold) }
            items(found, { it.id }) { m ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button) { b.open(m.url); way.page() }.semantics(mergeDescendants = true) { }.padding(vertical = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                        Shot(null, m.url, 48); Column { Say(m.title, size = 16.sp, weight = FontWeight.SemiBold, lines = nameLines); Say(Pages.site(m.url), size = 13.5.sp, color = look.soft, lines = 1) }
                    }
                    Tap("more", "More for ${m.title}") { asked = m }
                }
            }
            item {
                Row(Modifier.padding(vertical = 14.dp).navigationBarsPadding(), Arrangement.spacedBy(18.dp)) {
                    Words("Bring in a file") { bring.launch(arrayOf("text/html", "application/xhtml+xml", "text/plain")) }
                    if (b.bookmarks.isNotEmpty()) Words("Save a copy") { save.launch("bookmarks.html") }
                }
            }
        }
    }
    asked?.let { m ->
        var name by remember(m) { mutableStateOf(m.folder) }
        Rise({ asked = null }) {
            Title(m.title, size = 20.sp); Say(m.url, Modifier.padding(top = 4.dp, bottom = 14.dp), 13.5.sp, look.soft, lines = 2)
            Entry(name, { name = it.take(80) }, "Folder", hint = "None")
            Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(10.dp)) {
                Wide("Delete", Modifier.weight(1f), look.pick, look.fg) { b.unbookmark(setOf(m.id)); asked = null }
                Wide("Save", Modifier.weight(1f)) { b.move(setOf(m.id), name.trim()); asked = null }
            }
        }
    }
}

// ---- Settings, in sentences

private class Part(val title: String, val find: String, val body: @Composable () -> Unit)

@Composable
internal fun SettingsPage(way: Way) {
    val b = way.browser; val s = b.settings
    var search by remember { mutableStateOf("") }
    var sheet by remember { mutableStateOf("") }
    fun pick(words: String, which: String) = Pick(words, "$words. Change") { sheet = which }
    val shots = way.screenshots.choices
    val parts = listOf(
        Part("Search", "engine startpage brave duckduckgo goreecloud suggestions default find") {
            Sentence(Plain("Use "), pick(b.engine.name, "engine"), Plain(". "), pick(if (s.liveSuggestions) "Send" else "Don’t send", "live"), Plain(" what I type until I press Search.")) },
        Part("Rewind", "history forget delete days trail moments closed tabs") {
            Sentence(Plain("Keep my pages for "), pick("${s.rewindDays} ${if (s.rewindDays == 1) "day" else "days"}", "days"), Plain(". "), pick("Forget everything", "forget"), Plain(" now.")) },
        Part("Privacy", "trackers cookies location ads clear sign out data permission") {
            Sentence(pick(if (s.blockTrackers) "Block" else "Allow", "trackers"), Plain(" trackers. Clear cookies "), pick(if (s.cookies == CookieChoice.WhenAsked) "when I ask" else "when I close my last tab", "cookies"), Plain(", or "), pick("now", "clear"), Plain(". Location: "), pick(if (s.askLocation) "ask every time" else "always say no", "location"), Plain(".")) },
        Part("Look", "dark light theme glass blur bigger text size font") {
            Sentence(pick(lookName(s.look).replaceFirstChar(Char::uppercase), "look"), Plain(", with "), Pick(if (s.glass) "frosted glass" else "solid bars", if (s.glass) "Frosted glass is on. Turn it off" else "Frosted glass is off. Turn it on") { s.glass = !s.glass }, Plain(" and "), pick(when (s.textPercent) { 100 -> "normal"; 120 -> "larger"; else -> "largest" }, "text"), Plain(" text on websites.")) },
        Part("Screenshots", "screen recording recent apps capture private") {
            Sentence(Pick(when (shots.app) { GoreeScreenshotMode.Always -> "Always allow"; GoreeScreenshotMode.UntilLeaving -> "Allow until I leave"; GoreeScreenshotMode.Block -> "Block" }, "Screenshots. Change") { way.to(Screen.Screenshots) },
                Plain(". In private tabs: "), pick(if (s.privateScreenshots) "allow" else "never", "privateshots"), Plain(".")) },
        Part("Home screen", "widget names trail") { Sentence(pick(if (s.widgetNames) "Show" else "Hide", "names"), Plain(" page names on the widget.")) },
        Part("AI", "artificial intelligence openrouter server key") { Sentence(Plain("Off unless you connect one. "), Pick("Your server or OpenRouter") { way.to(Screen.Ai) }, Plain(".")) },
    )
    val words = search.trim().lowercase().split(' ').filter { it.isNotEmpty() }
    val shown = parts.filter { p -> words.all { it in p.title.lowercase() || it in p.find } }
    Sheetless("Settings", { way.page() }) {
        Entry(search, { search = it }, "Find a setting", Modifier.padding(24.dp, 10.dp, 24.dp, 0.dp), hint = "Like “bigger text”")
        Column(Modifier.padding(horizontal = 24.dp)) {
            shown.forEach { p ->
                Column(Modifier.padding(vertical = 14.dp)) { Say(p.title, Modifier.semantics { heading() }, 17.sp, weight = FontWeight.Bold); p.body() }
                Line()
            }
            if (shown.isEmpty()) Say("No setting matches. Try another word, or look in Help.", Modifier.padding(vertical = 18.dp), 16.sp, look.soft)
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(Modifier.padding(top = 8.dp), Arrangement.spacedBy(22.dp)) {
                Words("Downloads") { way.to(Screen.Downloads) }; Words("Help") { way.to(Screen.Help) }; Words("Report a problem") { way.idea = false; way.to(Screen.Report) }; Words("About") { way.to(Screen.About) }
            }
        }
    }
    Choices(way, sheet) { sheet = "" }
}

@Composable
internal fun ScreenshotsPage(way: Way) = Sheetless("Screenshots", { way.to(Screen.Settings) }) {
    GoreeScreenshotSettings(way.screenshots, Modifier.padding(24.dp, 14.dp), hasSecretScreens = true)
}

/** The shared AI page of GoreeCloud UI. Browser has no AI feature yet, and the page says so. */
@Composable
internal fun AiPage(way: Way) {
    val context = LocalContext.current
    val ai by produceState<GoreeAi?>(null) { value = GoreeAi.open(context) }
    BackHandler { way.to(Screen.Settings) }
    Box(Modifier.fillMaxSize().background(look.bg)) { ai?.let { GoreeAiSettings(it, way.screenshots, { way.to(Screen.Settings) }, hasAiFeature = false) } }
}

// ---- Help, reports, About

private val Answers = listOf(
    "A tab says it is asleep" to "Your phone has room to keep only a few pages awake. Browser saves the rest, with your place and what you typed, and opens them again when you tap them.",
    "I closed something by mistake" to "Open Rewind. Tabs you closed together come back together. Private tabs can’t come back.",
    "A site looks broken" to "Open the menu and tap Reload. If that doesn’t help, go to Settings, Privacy, and let trackers load for a moment. A few sites need them.",
    "A site says I’m signed out" to "Cookies were cleared, or the site ended your visit. Signing in again fixes it. In Settings you can choose when cookies are cleared.",
    "What does the number in the address bar mean?" to "It’s how many trackers the page tried to load and Browser blocked. Tap it to see their names.",
    "A site can’t prove who it is" to "Its certificate is missing, old or wrong. Browser doesn’t open it, because someone could be pretending to be that site. It is usually fixed within a day or two.",
    "A video won’t play" to "Some paid video services check the phone first. When Browser asks, allow protected video for that site.",
    "Where do my downloads go?" to "To your phone’s Downloads folder. If one stops, tap Resume. Browser has to stay open while it saves a file.",
    "What does Browser send, and to whom?" to "Nothing to GoreeCloud. There are no statistics and no accounts. Websites and your search engine see only what you send them. The engine fetches its tracker and security lists from Mozilla.",
    "How do I move my bookmarks here?" to "Save them as a file in your other browser. Then open Bookmarks here and tap Bring in a file.",
)

@Composable
internal fun HelpPage(way: Way) {
    var search by remember { mutableStateOf("") }
    var open by remember { mutableStateOf("") }
    Sheetless("Help", { way.to(Screen.Settings) }) {
        Entry(search, { search = it }, "What do you need?", Modifier.padding(24.dp, 10.dp, 24.dp, 6.dp))
        Column(Modifier.padding(horizontal = 24.dp)) {
            val found = Answers.filter { (q, a) -> search.isBlank() || search.trim().split(' ').all { it.lowercase() in (q + a).lowercase() } }
            found.forEach { (q, a) ->
                val on = q == open || search.isNotBlank()
                Column(Modifier.fillMaxWidth().clickable(role = Role.Button) { open = if (q == open) "" else q }.semantics { stateDescription = if (on) "Open" else "Closed" }.padding(vertical = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) { Say(q, Modifier.weight(1f), 17.sp, weight = FontWeight.Bold); Glyph(if (on) "up" else "low", look.soft, 18.dp) }
                    if (on) Say(a, Modifier.padding(top = 6.dp), 16.sp, look.soft)
                }
                Line()
            }
            if (found.isEmpty()) Say("No answer for that yet. You can ask by reporting a problem.", Modifier.padding(vertical = 18.dp), 16.sp, look.soft)
            Words("Report a problem", Modifier.padding(top = 6.dp)) { way.idea = false; way.to(Screen.Report) }
            Words("Show the tips again") { way.browser.settings.tip = 0; way.page() }
            Words("Privacy and security") { way.open("$HOME/blob/main/SECURITY.md") }
        }
    }
}

@Composable
internal fun ReportPage(way: Way) {
    val shelf = way.browser.shelf
    val saved = remember { shelf.text("report")?.split('\u0000').orEmpty() }
    var what by remember { mutableStateOf(saved.getOrElse(0) { "" }) }
    var doing by remember { mutableStateOf(saved.getOrElse(1) { "" }) }
    var idea by way::idea
    var version by remember { mutableStateOf(true) }
    var phone by remember { mutableStateOf(true) }
    var preview by remember { mutableStateOf(false) }
    val body = buildString {
        append(doing.trim()); append("\n")
        if (version) append("\nBrowser ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}, ${BuildConfig.REVISION}), GeckoView ${BuildConfig.ENGINE}")
        if (phone) append("\n${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}")
    }
    Sheetless(if (idea) "Suggest something" else "Report a problem", { way.to(Screen.Settings) }, "Nothing is sent from this page. You send it on GitHub.") {
        Column(Modifier.padding(24.dp, 12.dp)) {
            Entry(what, { what = it.take(200) }, if (idea) "What would you like?" else "What went wrong?", hint = if (idea) "Bookmarks in two columns" else "The page jumps when I scroll")
            Spacer(Modifier.height(14.dp))
            Entry(doing, { doing = it.take(4000) }, if (idea) "How would it help?" else "What were you doing?", tall = true, hint = if (idea) "" else "Reading a long recipe, then I turned the phone sideways.")
            Say("What goes with it", Modifier.padding(top = 20.dp).semantics { heading() }, 17.sp, weight = FontWeight.Bold)
            Sentence(Pick(if (version) "My Browser version" else "Not my Browser version") { version = !version }, Plain(" and "), Pick(if (phone) "phone model" else "not my phone model") { phone = !phone }, Plain(". Never the page address. No screenshot."))
            Words(if (preview) "Hide it" else "See exactly what will be sent") { preview = !preview }
            if (preview) Say("${what.trim()}\n\n${body.trim()}", Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(look.field).padding(16.dp), 14.sp)
            Say("Reports are public. You need a GitHub account.", Modifier.padding(vertical = 12.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(look.pick).padding(18.dp, 14.dp))
            Wide("Continue on GitHub", Modifier.fillMaxWidth(), enabled = what.isNotBlank()) {
                shelf.remove("report")
                fun e(t: String) = URLEncoder.encode(t, "UTF-8")
                way.open("$HOME/issues/new?title=${e(what.trim())}&body=${e(body.trim())}")
            }
            Words("Save for later", Modifier.fillMaxWidth()) { val text = "$what\u0000$doing"; shelf.write("report") { text.toByteArray() }; way.to(Screen.Settings) }
            Line()
            Words(if (idea) "Report a problem instead" else "Suggest something instead") { idea = !idea }
            Words("Report a security flaw privately") { way.open("$HOME/security/advisories/new") }
        }
    }
}

@Composable
internal fun AboutPage(way: Way) {
    BackHandler { way.to(Screen.Settings) }
    val built = remember { runCatching { java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).parse(BuildConfig.ENGINE.substringAfterLast('.').take(8))!!.time }.getOrDefault(0L) }
    val age = ((System.currentTimeMillis() - built) / DAY).coerceAtLeast(0)
    LazyColumn(Modifier.fillMaxSize().background(look.bg).aboveButtons()) {
        item {
            Box(Modifier.fillMaxWidth().height(280.dp)) {
                Landscape(look.dark, Modifier.fillMaxWidth().height(236.dp), "M-10 480C100 440 240 500 400 440", pines = listOf(Pine(344f, 352f, .8f), Pine(366f, 364f, 1.05f), Pine(30f, 470f, 1.3f)))
                Box(Modifier.statusBarsPadding().padding(12.dp, 8.dp)) { Tap("back", "Back", color = if (look.dark) Color.White else Navy, size = 24.dp) { way.to(Screen.Settings) } }
                Box(Modifier.align(Alignment.BottomStart).padding(start = 24.dp).clip(RoundedCornerShape(26.dp)).background(look.bg).padding(6.dp)) { Mark(88.dp) }
            }
            Column(Modifier.padding(24.dp, 8.dp)) {
                Title("Browser"); Say("Browse anywhere, lose nothing.", Modifier.padding(top = 2.dp, bottom = 12.dp), color = look.soft)
                listOf(
                    "Version" to "${BuildConfig.VERSION_NAME}, build ${BuildConfig.VERSION_CODE}", "Channel" to BuildConfig.CHANNEL, "Made from" to "${BuildConfig.REVISION}, ${BuildConfig.REVISION_DATE}",
                    "Web engine" to "GeckoView ${BuildConfig.ENGINE.substringBefore('.')}",
                    "Engine age" to "$age days" + when { age <= 35 -> ". Up to date"; age <= 60 -> ". Getting old"; else -> ". Too old, please update" },
                    "License" to "GPL-3.0-or-later",
                ).forEach { (name, value) -> Line(); Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }.padding(vertical = 11.dp), Arrangement.spacedBy(16.dp)) { Say(name, color = look.soft); Say(value, Modifier.weight(1f), weight = FontWeight.SemiBold, align = androidx.compose.ui.text.style.TextAlign.End) } }
                Line()
                listOf(
                    "Help and answers" to { way.to(Screen.Help) }, "Report a problem" to { way.idea = false; way.to(Screen.Report) }, "Suggest something" to { way.idea = true; way.to(Screen.Report) },
                    "What’s new" to { way.open("$HOME/blob/main/docs/CHANGELOGS.md") }, "Known issues" to { way.open("$HOME/issues") }, "Source code" to { way.open(HOME) },
                    "Thanks and licenses" to { way.to(Screen.Licenses) }, "Report a security flaw" to { way.open("$HOME/security/advisories/new") },
                ).chunked(2).forEach { pair -> Row(Modifier.fillMaxWidth()) { pair.forEach { (name, go) -> Box(Modifier.weight(1f)) { Words(name, onClick = go) } }; if (pair.size == 1) Spacer(Modifier.weight(1f)) } }
                Say("Part of GoreeCloud. Free and open source.", Modifier.padding(top = 12.dp).navigationBarsPadding(), 13.sp, look.soft)
            }
        }
    }
}

@Composable
internal fun LicensesPage(way: Way) = Sheetless("Thanks and licenses", { way.to(Screen.About) }) {
    Column(Modifier.padding(24.dp, 12.dp)) {
        listOf(
            Triple("GeckoView ${BuildConfig.ENGINE}", "Mozilla. The engine that opens every page. Mozilla Public License 2.0", "https://hg.mozilla.org/releases/mozilla-release"),
            Triple("GoreeCloud UI", "Theme, AI settings and screenshot settings. MIT", "https://github.com/GoreeCloud/gc-ui"),
            Triple("Lite Browser", "Address reading and link cleaning. GPL-3.0-or-later", "https://github.com/GoreeCloud/lite-browser"),
            Triple("Jetpack Compose and AndroidX", "The Android Open Source Project. Apache License 2.0", "https://github.com/androidx/androidx"),
            Triple("Kotlin", "JetBrains. Apache License 2.0", "https://github.com/JetBrains/kotlin"),
            Triple("SnakeYAML and Media3", "Used inside GeckoView. Apache License 2.0", "https://github.com/androidx/media"),
        ).forEach { (name, words, link) ->
            Column(Modifier.fillMaxWidth().clickable(role = Role.Button) { way.open(link) }.semantics(mergeDescendants = true) { }.padding(vertical = 12.dp)) { Say(name, size = 16.sp, weight = FontWeight.Bold); Say(words, color = look.soft) }
            Line()
        }
        Say("Browser itself is free software under the GNU General Public License, version 3 or later. It comes with no warranty.", Modifier.padding(top = 14.dp), color = look.soft)
        Words("Read the license") { way.open("$HOME/blob/main/LICENSE") }
    }
}
