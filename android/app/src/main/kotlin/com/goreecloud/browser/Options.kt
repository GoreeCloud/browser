package com.goreecloud.browser

import android.content.Context
import org.json.JSONObject
import java.io.File

/** Engine choices read once at start. They have no page in Settings yet, so only the proof build writes them. */
class Options(private val json: JSONObject) {
    /** Space name to proxy settings. No settings means a direct connection. */
    val spaces: JSONObject = json.optJSONObject("spaces") ?: JSONObject().put(HOME, JSONObject.NULL)
    val isolateSites = json.optBoolean("isolateSites", true)
    /** Which sites get a process of their own: 0 none, 1 all, 2 only sensitive ones. Below zero keeps the engine's choice. */
    val isolation = json.optInt("isolation", -1)
    val sharedStart = json.optBoolean("sharedStart", true)
    val secureDns: String = json.optString("secureDns")
    val testWorkers = json.optBoolean("testWorkers", false)
    internal val holdShield = BuildConfig.PROOF_CONTROLS && json.optBoolean("holdShield", false)

    override fun toString() = json.toString()

    companion object {
        const val HOME = "personal"
        private fun file(context: Context) = File(context.filesDir, "options.json")
        fun read(context: Context) =
            Options(runCatching { JSONObject(file(context).readText()) }.getOrDefault(JSONObject()))
        fun write(context: Context, json: JSONObject) = file(context).writeText(json.toString())
    }
}
