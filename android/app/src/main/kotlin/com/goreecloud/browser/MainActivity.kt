package com.goreecloud.browser

import android.app.Activity
import android.os.Bundle
import android.view.ViewGroup.LayoutParams
import org.mozilla.geckoview.GeckoView

/** Shows the page and nothing else. The real interface arrives in 0.1, from approved drawings. */
class MainActivity : Activity() {
    private val browser by lazy { Browser.get(this) }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val page = GeckoView(this)
        page.fitsSystemWindows = true
        setContentView(page, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        browser.onShow = { session ->
            if (page.session !== session) { page.releaseSession(); session?.let(page::setSession) }
            page.requestFocus()
        }
        browser.onShow?.invoke(browser.current?.session)
    }

    override fun onStart() { super.onStart(); browser.current?.session?.setActive(true) }
    override fun onStop() { browser.flush(); browser.current?.session?.setActive(false); super.onStop() }
    override fun onDestroy() { browser.onShow = null; super.onDestroy() }
}
