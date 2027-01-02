package com.goreecloud.browser

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.goreecloud.browser.core.Pages
import com.goreecloud.browser.core.Trail
import com.goreecloud.browser.engine.Host
import com.goreecloud.browser.ui.BrowserApp
import com.goreecloud.browser.ui.Screen

class MainActivity : ComponentActivity(), Host {
    private val way by lazy { (application as App).way }
    private val browser get() = way.browser
    private var permitted: ((Boolean) -> Unit)? = null
    private var picked: ((List<Uri>) -> Unit)? = null

    private val askPermissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { answers ->
        permitted?.invoke(answers.isNotEmpty() && answers.values.all { it }); permitted = null
    }
    private val pickOne = registerForActivityResult(ActivityResultContracts.OpenDocument()) { picked?.invoke(listOfNotNull(it)); picked = null }
    private val pickSeveral = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { picked?.invoke(it); picked = null }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.isNavigationBarContrastEnforced = false
        browser.host = this
        setContent { BrowserApp(way) }
        if (savedInstanceState == null) {
            // Back after a long break: Home, with "Pick up here" on the last page. Sooner than that, the page itself.
            val last = maxOf(browser.settings.used, browser.visits.firstOrNull()?.at ?: 0L)
            if (intent.action == Intent.ACTION_MAIN && browser.settings.ready && System.currentTimeMillis() - last > 4 * 3_600_000L) way.goHome()
            arrived(intent)
        }
    }

    override fun onUserInteraction() { super.onUserInteraction(); browser.warm() }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); arrived(intent) }

    /** Another app, or a widget, sent someone here. Only web addresses and plain words are read from it. */
    private fun arrived(intent: Intent) {
        val text = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty().take(4096)
        when (intent.action) {
            Intent.ACTION_VIEW -> intent.dataString?.takeIf(Pages::isWeb)?.let(way::open)
            Intent.ACTION_WEB_SEARCH -> intent.getStringExtra(android.app.SearchManager.QUERY)?.take(2000)?.let { way.newTab(); browser.typed(it) }
            Intent.ACTION_SEND -> Regex("https?://\\S+").find(text)?.value?.let(way::open) ?: text.takeIf { it.isNotBlank() }?.let { way.newTab(); browser.typed(it) }
            SEARCH -> { way.newTab(); way.typing = browser.settings.ready; browser.warm() }
            PRIVATE -> { way.newTab(private = true); way.typing = browser.settings.ready; browser.warm() }
            REWIND -> way.to(Screen.Rewind)
            CONTINUE -> Trail.today(browser.visits, System.currentTimeMillis()).firstOrNull()?.let { stop ->
                browser.tabs.find { it.url == stop.url && !it.private }?.let { browser.select(it); way.page() } ?: way.open(stop.url)
            }
        }
    }

    override fun onStart() { super.onStart(); browser.current?.session?.setActive(true); browser.protection.refresh() }
    override fun onStop() {
        browser.settings.used = System.currentTimeMillis()
        browser.flush()
        // A picture-in-picture or background player is not offered in 0.1, so a hidden page rests.
        browser.current?.session?.setActive(false)
        super.onStop()
    }
    override fun onDestroy() { if (browser.host === this) browser.host = null; super.onDestroy() }

    override fun permissions(names: List<String>, done: (Boolean) -> Unit) { permitted?.invoke(false); permitted = done; askPermissions.launch(names.toTypedArray()) }
    override fun files(types: Array<String>, several: Boolean, done: (List<Uri>) -> Unit) {
        picked?.invoke(emptyList()); picked = done
        runCatching { if (several) pickSeveral.launch(types) else pickOne.launch(types) }.onFailure { picked = null; done(emptyList()) }
    }
    override fun snap() { if (way.screen == Screen.Page) way.snap() }
    override fun fullscreen(on: Boolean) {
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (on) { bars.hide(WindowInsetsCompat.Type.systemBars()); window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
        else { bars.show(WindowInsetsCompat.Type.systemBars()); window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    companion object {
        const val SEARCH = "com.goreecloud.browser.SEARCH"
        const val PRIVATE = "com.goreecloud.browser.PRIVATE"
        const val REWIND = "com.goreecloud.browser.REWIND"
        const val CONTINUE = "com.goreecloud.browser.CONTINUE"
    }
}
