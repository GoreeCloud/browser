package com.goreecloud.browser

import android.content.ContentProvider
import android.content.ContentValues
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Lets the test script drive the proof build over USB. Not in any other build. */
class ProofControls : ContentProvider() {
    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val app = requireNotNull(context)
        app.enforceCallingOrSelfPermission(android.Manifest.permission.DUMP, "Test controls")
        val input = JSONObject(arg?.let { Base64.decode(it, Base64.DEFAULT).decodeToString() } ?: "{}")
        var answer = JSONObject()
        val done = CountDownLatch(1)
        Handler(Looper.getMainLooper()).post {
            answer = runCatching { run(method, input) }.getOrElse { JSONObject().put("error", it.toString()) }
            done.countDown()
        }
        check(done.await(20, TimeUnit.SECONDS)) { "Timed out" }
        return Bundle().apply { putString("b64", Base64.encodeToString(answer.toString().toByteArray(), Base64.NO_WRAP)) }
    }

    private fun run(method: String, input: JSONObject): JSONObject {
        val app = requireNotNull(context)
        if (method == "options") { Options.write(app, input); return JSONObject().put("saved", true) }
        val browser = Browser.get(app)
        when (method) {
            "status" -> Unit
            "open" -> browser.open(input.getString("url"), input.optString("space", Options.HOME), input.optBoolean("select", true))
            "select" -> browser.select(input.getInt("index"))
            "close" -> browser.close(input.getInt("index"))
            "flush" -> browser.flush()
            else -> error("Unknown control")
        }
        return JSONObject()
            .put("version", BuildConfig.VERSION_NAME).put("revision", BuildConfig.REVISION).put("engine", BuildConfig.ENGINE)
            .put("options", browser.options.toString()).put("ready", browser.ready).put("guards", browser.guards)
            .put("uptime", SystemClock.elapsedRealtime() - browser.created).put("selected", browser.selected)
            .put("tabs", JSONArray(browser.tabs.map {
                JSONObject().put("space", it.space).put("url", it.url).put("title", it.title).put("live", it.session != null)
                    .put("placed", it.placed).put("loading", it.loading).put("secure", it.secure)
                    .put("problem", it.problem ?: "").put("history", it.state?.size ?: 0)
            }))
    }

    override fun query(uri: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?) = null
    override fun getType(uri: Uri) = null
    override fun insert(uri: Uri, values: ContentValues?) = null
    override fun delete(uri: Uri, s: String?, a: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, s: String?, a: Array<String>?) = 0
}
