package com.goreecloud.browser

import android.content.Context
import org.json.JSONObject
import java.io.File

/** Engine choices read once at start. Milestone 0 has no settings page, so only the proof build writes them. */
class Options(private val json: JSONObject) {
    /** Space name to proxy settings. No settings means a direct connection. */
    val spaces: JSONObject = json.optJSONObject("spaces") ?: JSONObject().put(HOME, JSONObject.NULL)
    val isolateSites = json.optBoolean("isolateSites", true)
    val sharedStart = json.optBoolean("sharedStart", true)
    val secureDns: String = json.optString("secureDns")
    val testWorkers = json.optBoolean("testWorkers", false)

    override fun toString() = json.toString()

    companion object {
        const val HOME = "personal"
        private fun file(context: Context) = File(context.filesDir, "options.json")
        fun read(context: Context) =
            Options(runCatching { JSONObject(file(context).readText()) }.getOrDefault(JSONObject()))
        fun write(context: Context, json: JSONObject) = file(context).writeText(json.toString())
    }
}
