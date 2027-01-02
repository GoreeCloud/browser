package com.goreecloud.browser.engine

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.goreecloud.browser.BuildConfig
import com.goreecloud.browser.core.DownloadAttempts
import com.goreecloud.browser.core.DownloadFile
import com.goreecloud.browser.core.DownloadFile.Next
import com.goreecloud.browser.core.DownloadFile.Row
import com.goreecloud.browser.core.DownloadStream
import com.goreecloud.browser.core.DownloadRange
import com.goreecloud.browser.core.FileNames
import com.goreecloud.browser.core.objects
import org.json.JSONArray
import org.json.JSONObject
import org.mozilla.geckoview.GeckoWebExecutor
import org.mozilla.geckoview.WebRequest
import org.mozilla.geckoview.WebResponse
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.InputStream
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class Download(val id: String, val name: String, val url: String, val type: String?, val private: Boolean, val at: Long) {
    enum class Is { Running, Paused, Stopped, Done }
    var state by mutableStateOf(Is.Stopped)
    var done by mutableLongStateOf(0)
    var total by mutableLongStateOf(-1)
    var perSecond by mutableLongStateOf(0)
    var file: Uri? = null
    var mark: String? = null
    // Every byte is stored and checked. Only publication is left.
    internal var ready = false
    val risky = FileNames.isRisky(name)
    internal val attempts = DownloadAttempts()
    internal var stream: DownloadStream? = null
    @Volatile var stop = false
    val secondsLeft get() = if (perSecond > 0 && total > done) (total - done) / perSecond else -1
}

/** Files go to the phone's Downloads folder. Nothing opens by itself. */
class Downloads(private val browser: Browser) {
    val list = mutableStateListOf<Download>()
    private val context = browser.context
    private val workers = Executors.newFixedThreadPool(3)
    // Closing a blocked read must not wait for a free writer thread.
    private val closer = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    // Proof builds may hold one writer beside publication, so a test can end the process there.
    @Volatile private var proofHold = ""
    @Volatile internal var proofHeld = ""
        private set
    internal fun holdNextProofPublication(side: String) {
        check(BuildConfig.PROOF_CONTROLS && side in setOf("before", "after"))
        proofHold = side
        proofHeld = ""
    }
    private fun proofPoint(side: String) {
        if (!BuildConfig.PROOF_CONTROLS || proofHold != side) return
        proofHold = ""
        proofHeld = side
        Thread.sleep(120_000)
    }

    init {
        val kept = NAME in browser.shelf.names()
        val saved = browser.shelf.text(NAME)
        val read = runCatching {
            JSONArray(saved ?: "[]").objects().forEach { j ->
                list += Download(j.getString("id"), j.getString("name"), j.getString("url"), j.optString("type").ifEmpty { null }, false, j.getLong("at")).apply {
                    done = j.optLong("done"); total = j.optLong("total", -1); mark = j.optString("mark").ifEmpty { null }
                    file = j.optString("file").ifEmpty { null }?.let(Uri::parse)
                    // Something that was running when the app was stopped can be resumed.
                    state = if (j.optString("state") == Download.Is.Done.name) Download.Is.Done else Download.Is.Stopped
                    ready = state != Download.Is.Done && j.optBoolean("ready") && total >= 0
                    if (ready) done = total
                }
            }
        }
        list.filter { it.ready }.forEach(::finish)
        // Without a readable list nothing can be told apart, so then nothing goes.
        if (read.isSuccess && (saved != null || !kept)) tidy()
    }

    /**
     * Deletes Browser's own unfinished files that no download knows any more. A private download is never written to the
     * list, so a sudden stop leaves its file behind, hidden but there. Finished files and other apps' files are never touched.
     */
    private fun tidy() {
        // Up to and with this second. Browser has only just started and cannot have a download of its own yet, but the
        // one that was cut off may have begun a moment ago.
        val start = System.currentTimeMillis() / 1000 + 1
        workers.execute {
            // Only how many and which kind of error, never a name or an address.
            fun note(what: String) = android.util.Log.i("Browser", "Leftovers: $what")
            val left = runCatching { strays(start) }.onFailure { note("not read, ${it.javaClass.simpleName}") }.getOrDefault(emptyList())
            if (left.isNotEmpty()) main.post {
                val known = list.mapNotNull { it.file }.toSet()
                workers.execute {
                    val lost = left.filter { it !in known }
                    val gone = lost.count { uri ->
                        runCatching { row(uri) == Row.Pending && context.contentResolver.delete(uri, null, null) > 0 }
                            .onFailure { note("not removed, ${it.javaClass.simpleName}") }.getOrDefault(false)
                    }
                    if (lost.isNotEmpty()) note("$gone of ${lost.size} removed")
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun strays(before: Long): List<Uri> {
        val all = MediaStore.Downloads.EXTERNAL_CONTENT_URI; val c = MediaStore.Downloads._ID
        val where = "${MediaStore.Downloads.IS_PENDING}=1 AND ${MediaStore.Downloads.OWNER_PACKAGE_NAME}=? AND ${MediaStore.Downloads.DATE_ADDED}<?"
        val values = arrayOf(context.packageName, before.toString())
        val found = if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q) context.contentResolver.query(MediaStore.setIncludePending(all), arrayOf(c), where, values, null)
        else context.contentResolver.query(all, arrayOf(c), Bundle().apply {
            putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_ONLY)
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, where)
            putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, values)
        }, null)
        return found?.use { buildList { while (it.moveToNext()) add(ContentUris.withAppendedId(all, it.getLong(0))) } } ?: emptyList()
    }

    /** Asks first, then saves what the site is already sending. */
    fun offered(tab: Tab, response: WebResponse) {
        val body = response.body ?: return
        val connection = browser.connection
        if (connection == null) { workers.execute { runCatching { body.close() } }; return }
        val type = header(response, "content-type")
        val name = FileNames.from(header(response, "content-disposition"), response.uri, type)
        val identity = header(response, "content-encoding")?.equals("identity", true) != false
        val size = if (identity) header(response, "content-length")?.toLongOrNull() ?: -1 else -1L
        browser.ask(Ask.Save(tab, name, size, com.goreecloud.browser.core.Pages.site(tab.url.ifEmpty { response.uri }), FileNames.isRisky(name)) { yes ->
            if (!yes || browser.connection != connection) { workers.execute { runCatching { body.close() } }; return@Save }
            val d = Download(UUID.randomUUID().toString(), name, response.uri, type, tab.private, System.currentTimeMillis())
            d.total = size; d.mark = if (identity) DownloadRange.strong(header(response, "etag")) else null
            list.add(0, d)
            run(d, body, fresh = true)
        })
    }

    private fun interrupt(d: Download) {
        d.attempts.cancel()
        d.stop = true
        d.stream?.let { stream ->
            d.stream = null
            stream.cancel()
            closer.execute { runCatching { stream.close() } }
        }
    }

    internal fun connectionLost() {
        val running = list.filter { it.state == Download.Is.Running }
        if (running.isEmpty()) return
        running.forEach {
            interrupt(it)
            it.state = Download.Is.Stopped
            it.perSecond = 0
        }
        save()
    }

    fun pause(d: Download) {
        if (d.state != Download.Is.Running || d !in list) return
        interrupt(d)
        d.state = Download.Is.Paused
        save()
    }

    fun resume(d: Download) {
        val connection = browser.connection ?: return
        if (d !in list || d.state !in setOf(Download.Is.Paused, Download.Is.Stopped) || !d.url.startsWith("http")) return
        d.state = Download.Is.Running
        d.attempts.request(connection)?.let { next(d, it) }
    }

    private fun next(d: Download, attempt: DownloadAttempts.Attempt) {
        if (!d.ready) return fetch(d, attempt)
        d.attempts.cancel()
        finish(d)
    }

    /** Publishes a file that was stored completely before an interruption. Nothing is requested again. */
    private fun finish(d: Download) {
        d.stop = false
        d.state = Download.Is.Running
        workers.execute {
            val next = runCatching {
                val uri = d.file ?: return@runCatching Next.NewFile
                val row = row(uri)
                val next = DownloadFile.finish(row, if (row == Row.Pending) stored(uri) else null, d.total)
                when {
                    next != Next.Publish -> next
                    !d.stop && publish(uri) -> Next.Done
                    else -> Next.Wait
                }
            }.getOrDefault(Next.Wait)
            main.post {
                if (d !in list) return@post
                if (next != Next.Wait) d.ready = false
                if (next == Next.NewFile) d.file = null
                if (next == Next.StartOver || next == Next.NewFile) d.done = 0
                if (next == Next.Done) { d.done = d.total; d.state = Download.Is.Done }
                else if (!d.stop) d.state = Download.Is.Stopped
                save()
            }
        }
    }

    private fun fetch(d: Download, attempt: DownloadAttempts.Attempt) {
        if (browser.connection != attempt.connection) {
            d.attempts.cancel()
            d.state = Download.Is.Stopped
            save()
            return
        }
        val validator = DownloadRange.strong(d.mark)
        val offset = DownloadFile.offset(d.done, d.total, validator, d.file != null)
        val request = WebRequest.Builder(d.url).apply {
            if (offset > 0 && validator != null) {
                header("Range", "bytes=$offset-")
                header("If-Range", validator)
            }
        }.build()
        GeckoWebExecutor(browser.runtime).fetch(request, if (d.private) GeckoWebExecutor.FETCH_FLAGS_PRIVATE else GeckoWebExecutor.FETCH_FLAGS_NONE).accept({ r ->
            val body = r?.body
            if (!d.attempts.claim(attempt)) {
                workers.execute { runCatching { body?.close() } }
                return@accept
            }
            val plan = r?.let {
                DownloadRange.response(offset, d.total, validator, it.statusCode, header(it, "content-range"),
                    header(it, "content-length"), header(it, "etag"), header(it, "content-encoding"))
            }
            if (browser.connection != attempt.connection || body == null || plan == null) {
                workers.execute { runCatching { body?.close() } }
                d.state = Download.Is.Stopped
                save()
            } else {
                d.total = plan.total
                d.mark = plan.tag
                run(d, body, fresh = plan.offset == 0L)
            }
        }, { if (d.attempts.claim(attempt)) { d.state = Download.Is.Stopped; save() } })
    }

    // Android 10 leaves pending files out of a query unless it is asked for them.
    @Suppress("DEPRECATION")
    private fun row(uri: Uri): Row {
        val column = MediaStore.Downloads.IS_PENDING
        val asked = if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q) MediaStore.setIncludePending(uri) else uri
        return context.contentResolver.query(asked, arrayOf(column), null, null, null)?.use {
            when {
                it.count == 0 -> Row.Gone
                it.count != 1 || !it.moveToFirst() || it.isNull(0) -> Row.Unknown
                it.getInt(0) == 1 -> Row.Pending
                else -> Row.Published
            }
        } ?: Row.Unknown
    }

    // Below zero when the row is there but its file is not, so it never equals a count.
    private fun stored(uri: Uri): Long? = try {
        context.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize }?.takeIf { it >= 0 }
    } catch (_: FileNotFoundException) { -1L }

    private fun publish(uri: Uri): Boolean =
        context.contentResolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null) == 1

    // Called on a worker. Shelf coalesces writes, so verify the encrypted record on its
    // own queue before writing any bytes. A private transfer never enters Shelf.
    private fun remember(d: Download, uri: Uri, complete: Long? = null): Boolean {
        val saved = CompletableFuture<Boolean>()
        main.post {
            if (d !in list) {
                saved.complete(false)
                return@post
            }
            d.file = uri
            if (complete != null) { d.total = complete; d.ready = true }
            if (d.private) {
                saved.complete(true)
                return@post
            }
            save()
            browser.shelf.run {
                saved.complete(runCatching {
                    JSONArray(browser.shelf.text(NAME) ?: "[]").objects().any {
                        it.optString("id") == d.id && it.optString("file") == uri.toString() && it.optBoolean("ready") == (complete != null)
                    }
                }.getOrDefault(false))
            }
        }
        return saved.get(10, TimeUnit.SECONDS)
    }

    private fun run(d: Download, body: InputStream, fresh: Boolean) {
        d.attempts.startWriter()
        d.stop = false; d.ready = false; d.state = Download.Is.Running
        if (fresh) d.done = 0
        val stream = DownloadStream(body, d.done, d.total)
        d.stream = stream
        save()
        workers.execute {
            // An offset is worth keeping only while the stored file has exactly that many bytes.
            var settled = true
            var gone = false
            val finished = runCatching {
                stream.use {
                    if (d.stop) return@runCatching false
                    val resolver = context.contentResolver
                    gone = d.file?.let(::row) == Row.Gone
                    check(fresh || !gone) { "The partial file is gone" }
                    val uri = d.file.takeUnless { gone } ?: resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, d.name)
                        d.type?.substringBefore(';')?.trim()?.takeIf { '/' in it }?.let { put(MediaStore.Downloads.MIME_TYPE, it) }
                        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                        put(MediaStore.Downloads.IS_PENDING, 1)
                    })!!
                    // Never truncate a file that is already published.
                    check(row(uri) == Row.Pending) { "Download is no longer pending" }
                    check(remember(d, uri)) { "Download destination was not saved" }
                    gone = false
                    if (d.stop) return@runCatching false
                    if (!fresh) {
                        settled = stored(uri) == stream.count
                        check(settled) { "Partial file size changed" }
                    }
                    var synced = false
                    val complete = try {
                        requireNotNull(resolver.openOutputStream(uri, if (fresh) "wt" else "wa")).use { out ->
                            var from = System.nanoTime()
                            var since = stream.count
                            try {
                                stream.copyTo(out) { count ->
                                    val now = System.nanoTime()
                                    if (now - from > 500_000_000) {
                                        val speed = (count - since) * 1_000_000_000 / (now - from)
                                        from = now
                                        since = count
                                        main.post { if (d.stream === stream) { d.done = count; d.perSecond = speed } }
                                    }
                                }
                            } finally {
                                // The record must not reach the disk before the bytes that it describes.
                                (out as? FileOutputStream)?.fd?.sync()
                                synced = true
                            }
                        }
                    } finally {
                        settled = synced && runCatching { stored(uri) == stream.count }.getOrDefault(false)
                    }
                    if (!complete) return@runCatching false
                    check(d.total < 0 || stream.count == d.total) { "Cut short" }
                    check(settled) { "Stored file size differs" }
                    check(remember(d, uri, stream.count)) { "Completed download was not saved" }
                    if (d.stop) return@runCatching false
                    proofPoint("before")
                    check(publish(uri))
                    proofPoint("after")
                    true
                }
            }
            main.post {
                val complete = finished.getOrNull() == true
                val retry = d.attempts.finishWriter(complete)
                if (d !in list) return@post
                d.stream = null
                if (gone) d.file = null
                d.done = if (settled && !gone) stream.count else 0
                if (complete) { d.total = d.done; d.ready = false; d.state = Download.Is.Done }
                else if (!d.stop) d.state = Download.Is.Stopped
                d.perSecond = 0
                save()
                if (retry != null) next(d, retry)
            }
        }
    }

    fun open(d: Download): Boolean = runCatching {
        // Installers are never started from here. The phone's own Files app shows them instead.
        val intent = if (d.risky) Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS)
        else Intent(Intent.ACTION_VIEW).setDataAndType(d.file, d.type?.substringBefore(';') ?: context.contentResolver.getType(d.file!!) ?: "*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess

    /** Takes it off the list. The file itself goes only when [file] is true. */
    fun remove(d: Download, file: Boolean) {
        interrupt(d)
        list.remove(d); save()
        if (file || d.state != Download.Is.Done) d.file?.let { uri -> workers.execute { runCatching { if (file || row(uri) == Row.Pending) context.contentResolver.delete(uri, null, null) } } }
    }

    private fun header(r: WebResponse, name: String) = r.headers.entries.find { it.key.equals(name, true) }?.value

    /** A download from a private tab is never written to the list on disk. */
    private fun save() {
        val rows = list.filterNot { it.private }.take(200).map {
            JSONObject().put("id", it.id).put("name", it.name).put("url", it.url).put("type", it.type).put("at", it.at)
                .put("done", it.attempts.savedOffset(it.done)).put("total", it.total).put("mark", it.mark).put("file", it.file?.toString()).put("state", it.state.name).put("ready", it.ready)
        }
        browser.shelf.write(NAME) { JSONArray(rows).toString().toByteArray() }
    }
    private companion object { const val NAME = "downloads" }
}
