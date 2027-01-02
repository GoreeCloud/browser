package com.goreecloud.browser

import com.goreecloud.browser.core.Groups
import com.goreecloud.browser.core.TabGroup
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Test

class GroupsTest {
    private val trip = TabGroup("a", "Winter trip", 2)

    @Test fun `a group stands where its first tab stood, and holds all of its tabs`() {
        val tabs = listOf("1" to null, "2" to "a", "3" to null, "4" to "a", "5" to "gone")
        assertEquals(listOf(null to listOf("1"), "a" to listOf("2", "4"), null to listOf("3"), null to listOf("5")),
            Groups.cells(tabs, { it.second }, setOf("a")).map { (id, all) -> id to all.map { it.first } })
    }

    @Test fun `a name is tidied, and nothing typed gives the first free number`() {
        assertEquals("Winter trip", Groups.name("  Winter \n trip ", emptyList()))
        assertEquals("Group 1", Groups.name("  ", listOf(trip)))
        assertEquals("Group 2", Groups.name("", listOf(TabGroup("b", "Group 1"), TabGroup("c", "Group 3"))))
        assertEquals(Groups.LONGEST, Groups.name("x".repeat(500), emptyList()).length)
    }

    @Test fun `groups survive being written down, and damaged ones do no harm`() {
        assertEquals(listOf(trip), Groups.read(JSONArray(Groups.write(listOf(trip)).toString())))
        assertEquals(emptyList<TabGroup>(), Groups.read(null))
        assertEquals(listOf(TabGroup("a", "Group 1", 5)), Groups.read(JSONArray("""[{"name":"no id"},{"id":"a","color":99},{"id":"a","name":"twice"}]""")))
    }
}
