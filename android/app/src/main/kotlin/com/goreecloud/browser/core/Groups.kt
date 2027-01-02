package com.goreecloud.browser.core

import org.json.JSONArray
import org.json.JSONObject

/** Tabs that belong together. [color] is a place in [Groups.COLORS]. */
data class TabGroup(val id: String, val name: String, val color: Int = 0)

object Groups {
    /** Each color has a name, because a color alone says nothing to some people. */
    val COLORS = listOf("Sky", "Gold", "Pine", "Brick", "Plum", "Navy")
    const val LONGEST = 40

    /** What someone typed, or the first number that is still free. */
    fun name(typed: String, have: List<TabGroup>): String = typed.replace(Regex("\\s+"), " ").trim().take(LONGEST).ifEmpty {
        generateSequence(1) { it + 1 }.map { "Group $it" }.first { name -> have.none { it.name == name } }
    }

    /** What the list shows, in the order of the tabs: a tab by itself, or a group where its first tab stands. */
    fun <T> cells(tabs: List<T>, groupOf: (T) -> String?, known: Set<String>): List<Pair<String?, List<T>>> {
        val seen = HashSet<String>()
        return tabs.mapNotNull { tab ->
            val group = groupOf(tab)?.takeIf { it in known }
            when { group == null -> null to listOf(tab); seen.add(group) -> group to tabs.filter { groupOf(it) == group }; else -> null }
        }
    }

    fun write(list: List<TabGroup>) = JSONArray(list.map { JSONObject().put("id", it.id).put("name", it.name).put("color", it.color) })
    fun read(list: JSONArray?): List<TabGroup> = list?.objects().orEmpty().mapNotNull { j ->
        j.optString("id").ifEmpty { null }?.let { TabGroup(it, name(j.optString("name"), emptyList()), j.optInt("color").coerceIn(COLORS.indices)) }
    }.distinctBy { it.id }
}
