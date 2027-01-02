package com.goreecloud.browser.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class LookChoice { Phone, Light, Dark }
enum class CookieChoice { WhenAsked, WhenTabsClose }

/** The person's choices. Nothing here says where they have been. */
class Settings(context: Context) {
    private val saved: SharedPreferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private fun <T> choice(start: T, save: SharedPreferences.Editor.(T) -> Unit) = Choice(start, save)

    inner class Choice<T>(start: T, private val save: SharedPreferences.Editor.(T) -> Unit) {
        private var value by mutableStateOf(start)
        operator fun getValue(owner: Any?, property: Any?) = value
        operator fun setValue(owner: Any?, property: Any?, next: T) { value = next; saved.edit().apply { save(next) }.apply() }
    }
    private inline fun <reified E : Enum<E>> named(name: String, start: E) =
        choice(enumValues<E>().find { it.name == saved.getString(name, null) } ?: start) { putString(name, it.name) }
    private fun switch(name: String, start: Boolean) = choice(saved.getBoolean(name, start)) { putBoolean(name, it) }
    private fun number(name: String, start: Int) = choice(saved.getInt(name, start)) { putInt(name, it) }
    private fun words(name: String) = choice(saved.getString(name, "").orEmpty()) { putString(name, it) }

    var ready by switch("ready", false)
    /** Empty until someone picks an engine, so a better default can still reach them. */
    var engine by words("engine")
    var searchServer by words("search_server")
    var liveSuggestions by switch("live_suggestions", false)
    var rewindDays by number("rewind_days", 30)
    var blockTrackers by switch("block_trackers", true)
    /** Built-in lists that someone turned off, by name. */
    var listsOff by words("lists_off")
    /** Addresses of someone's own lists, one on each line. */
    var ownLists by words("own_lists")
    /** Sites without protection, each with the day that was chosen, one on each line. */
    var freeSites by words("free_sites")
    var cleanOpen by switch("clean_open", true)
    var cleanShare by switch("clean_share", true)
    var skipBetween by switch("skip_between", true)
    /** Cookie notices go, and Browser says no where a website offers that. */
    var notices by switch("notices", true)
    var noticesNo by switch("notices_no", true)
    /** Newsletter pop-ups and “open in our app” go too. */
    var nags by switch("nags", true)
    /** Sites where notices are shown, each with the day that was chosen, one on each line. */
    var noticeSites by words("notice_sites")
    /** GoreeCloud Labs: when Local copies was turned on, or 0. */
    var localSince by choice(saved.getLong("labs_local", 0L)) { putLong("labs_local", it) }
    var localStrict by switch("labs_local_strict", false)
    /** The experiments someone has already seen, and whether a new one may show a dot in Settings. */
    var labsSeen by words("labs_seen")
    var labsDot by switch("labs_dot", true)
    var cookies by named("cookies", CookieChoice.WhenAsked)
    var askLocation by switch("ask_location", true)
    var look by named("look", LookChoice.Phone)
    var glass by switch("glass", true)
    var textPercent by number("text_percent", 100)
    var privateScreenshots by switch("private_screenshots", false)
    var widgetNames by switch("widget_names", false)
    var tip by number("tip", 0)
    /** When Browser was last in use. After a long break it opens on Home. */
    var used by choice(saved.getLong("used", 0L)) { putLong("used", it) }
}
