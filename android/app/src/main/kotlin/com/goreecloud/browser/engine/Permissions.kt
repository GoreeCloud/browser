package com.goreecloud.browser.engine

import android.Manifest
import android.content.pm.PackageManager
import com.goreecloud.browser.core.Pages
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSession.PermissionDelegate
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission

/** What a site may do. The site asks, the person answers, and only then does Android get asked. */
class Permissions(private val browser: Browser, private val tab: Tab) : PermissionDelegate {
    private fun held(name: String) = browser.context.checkSelfPermission(name) == PackageManager.PERMISSION_GRANTED

    override fun onContentPermissionRequest(session: GeckoSession, p: ContentPermission): GeckoResult<Int> {
        val want = when (p.permission) {
            PermissionDelegate.PERMISSION_GEOLOCATION -> if (browser.settings.askLocation) Want.Location else return no()
            PermissionDelegate.PERMISSION_MEDIA_KEY_SYSTEM_ACCESS -> Want.Protected
            PermissionDelegate.PERMISSION_LOCAL_DEVICE_ACCESS, PermissionDelegate.PERMISSION_LOCAL_NETWORK_ACCESS -> Want.HomeNetwork
            PermissionDelegate.PERMISSION_STORAGE_ACCESS -> Want.Cookies
            PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE -> return GeckoResult.fromValue(ContentPermission.VALUE_ALLOW)
            // Notifications, virtual reality, sound that starts by itself and the rest stay off in 0.1.
            else -> return no()
        }
        val result = GeckoResult<Int>()
        val site = Pages.site(p.thirdPartyOrigin?.takeIf { want == Want.Cookies } ?: p.uri)
        browser.ask(Ask.Permission(tab, want, site, want == Want.Location && !held(Manifest.permission.ACCESS_FINE_LOCATION)) { reply, rough ->
            if (reply == Reply.No) result.complete(ContentPermission.VALUE_DENY)
            else {
                browser.rough(rough)
                if (reply == Reply.Once) browser.once(tab, p)
                result.complete(ContentPermission.VALUE_ALLOW)
            }
        })
        return result
    }
    private fun no() = GeckoResult.fromValue(ContentPermission.VALUE_DENY)

    override fun onAndroidPermissionsRequest(session: GeckoSession, names: Array<out String>?, callback: PermissionDelegate.Callback) {
        val rough = browser.takeRough()
        val wanted = names.orEmpty().filterNot { rough && it == Manifest.permission.ACCESS_FINE_LOCATION }
        val missing = wanted.filterNot(::held)
        val location = wanted.any { it.endsWith("_LOCATION") }
        val host = browser.host
        when {
            missing.isEmpty() || (location && held(Manifest.permission.ACCESS_COARSE_LOCATION)) -> callback.grant()
            host == null -> callback.reject()
            else -> host.permissions(missing) { if (it || (location && held(Manifest.permission.ACCESS_COARSE_LOCATION))) callback.grant() else callback.reject() }
        }
    }

    override fun onMediaPermissionRequest(
        session: GeckoSession, uri: String, video: Array<out PermissionDelegate.MediaSource>?, audio: Array<out PermissionDelegate.MediaSource>?,
        callback: PermissionDelegate.MediaCallback,
    ) {
        val camera = video?.firstOrNull { it.source == PermissionDelegate.MediaSource.SOURCE_CAMERA }
        val microphone = audio?.firstOrNull { it.source == PermissionDelegate.MediaSource.SOURCE_MICROPHONE }
        // Sharing the screen is not offered.
        if (camera == null && microphone == null) return callback.reject()
        val want = if (camera != null && microphone != null) Want.CameraAndMicrophone else if (camera != null) Want.Camera else Want.Microphone
        browser.ask(Ask.Permission(tab, want, Pages.site(uri), false) { reply, _ ->
            if (reply == Reply.No) callback.reject() else callback.grant(camera, microphone)
        })
    }
}
