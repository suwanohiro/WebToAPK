package com.template.webviewapp

import android.content.Context
import android.net.Uri
import android.view.ViewGroup
import android.webkit.PermissionRequest
import android.webkit.WebView
import android.widget.FrameLayout
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class FeatureOptionsTest {
    private fun webView(): WebView {
        val controller = Robolectric.buildActivity(MainActivity::class.java)
        val activity = controller.get()
        activity.getPreferences(Context.MODE_PRIVATE).edit().clear()
            .putBoolean("chrome_mode_startup", false).commit()
        controller.setup()
        val root = activity.findViewById<ViewGroup>(android.R.id.content)
        return (root.getChildAt(0) as FrameLayout).getChildAt(0) as WebView
    }

    @Test
    fun disabledCameraRequestIsDenied() {
        assumeTrue(!BuildConfig.ENABLE_CAMERA)
        val webView = webView()
        val request = object : PermissionRequest() {
            var denied = false
            override fun getOrigin(): Uri = Uri.parse("https://example.com")
            override fun getResources(): Array<String> = arrayOf(RESOURCE_VIDEO_CAPTURE)
            override fun grant(resources: Array<out String>) = error("Disabled camera was granted")
            override fun deny() { denied = true }
        }
        checkNotNull(webView.webChromeClient).onPermissionRequest(request)
        assertTrue(request.denied)
    }

    @Test
    fun disabledLocationRequestIsDenied() {
        assumeTrue(!BuildConfig.ENABLE_LOCATION)
        val webView = webView()
        var allowed: Boolean? = null
        checkNotNull(webView.webChromeClient).onGeolocationPermissionsShowPrompt("https://example.com") { _, allow, _ ->
            allowed = allow
        }
        assertFalse(checkNotNull(allowed))
    }
}
