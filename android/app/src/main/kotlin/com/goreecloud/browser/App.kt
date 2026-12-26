package com.goreecloud.browser

import android.app.Application
import com.goreecloud.browser.engine.Browser
import com.goreecloud.browser.ui.Way
import com.goreecloud.browser.widget.Widgets
import com.goreecloud.ui.material3.GoreeScreenshots

class App : Application() {
    private var shots: GoreeScreenshots? = null

    /** Opened with the first screen, because it starts the engine. */
    val way by lazy {
        val browser = Browser.get(this)
        browser.onChange = { Widgets.refresh(this, browser.shelf) }
        Way(browser, requireNotNull(shots))
    }

    override fun onCreate() {
        super.onCreate()
        // The engine runs each site in its own process, and every one of them starts here too.
        if (getProcessName() == packageName) shots = GoreeScreenshots.install(this, startsBlocked = false)
    }
}
