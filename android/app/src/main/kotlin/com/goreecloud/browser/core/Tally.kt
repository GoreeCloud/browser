package com.goreecloud.browser.core

import org.json.JSONObject

/** How much was stopped in the last seven days. Only numbers: no name, no page, and nothing from private tabs. */
data class Tally(val days: Map<Long, Day> = emptyMap()) {
    data class Day(val stopped: Int = 0, val cleaned: Int = 0, val kept: Int = 0) {
        operator fun plus(o: Day) = Day(stopped + o.stopped, cleaned + o.cleaned, kept + o.kept)
    }

    fun add(today: Long, more: Day) = Tally(days.filterKeys { it in today - 6..today } + (today to (days[today] ?: Day()) + more))

    /** Seven days, the oldest first and today last. */
    fun week(today: Long) = (today - 6..today).map { days[it] ?: Day() }
    fun sum(today: Long) = week(today).fold(Day(), Day::plus)

    fun write() = JSONObject().apply { days.forEach { (day, n) -> put("$day", "${n.stopped} ${n.cleaned} ${n.kept}") } }.toString()

    companion object {
        fun read(text: String): Tally {
            val json = JSONObject(text)
            return Tally(json.keys().asSequence().mapNotNull { key ->
                val n = json.optString(key).split(' ').mapNotNull(String::toIntOrNull)
                key.toLongOrNull()?.takeIf { n.size == 3 }?.let { it to Day(n[0], n[1], n[2]) }
            }.toMap())
        }
    }
}

/** A list of addresses that Browser stops. [inside] ones come with Browser; the others someone added. */
data class BlockList(val id: String, val name: String, val url: String, val inside: Boolean)

object BlockLists {
    val inside = listOf(
        BlockList("stevenblack", "Steven Black", "https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts", true),
        BlockList("oisd", "OISD", "https://big.oisd.nl/domainswild2", true),
    )

    /** A list by its address. Plain http is fine at home only, like everywhere else in Browser. */
    fun own(address: String): BlockList? {
        val ok = Address.parse(address) as? AddressResult.Ok ?: return null
        if (Address.isHttp(ok.url) && !Address.isPrivateHost(ok.host)) return null
        return BlockList("own-" + ok.url.hashCode().toUInt().toString(16), ok.host.removePrefix("www."), ok.url, false)
    }
    fun own(lines: List<String>) = lines.mapNotNull(::own).distinctBy { it.id }
}
