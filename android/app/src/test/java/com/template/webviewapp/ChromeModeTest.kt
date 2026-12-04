package com.template.webviewapp

import android.content.Context
import android.content.Intent
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.FrameLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class ChromeModeTest {
    @Test
    fun enabledModeOpensChromeWithoutLoadingTheSiteInWebView() {
        val controller = Robolectric.buildActivity(MainActivity::class.java)
        val activity = controller.get()
        activity.getPreferences(Context.MODE_PRIVATE).edit().putBoolean("chrome_default", true).commit()
        controller.setup()

        val intent = shadowOf(activity).nextStartedActivity
        assertNotNull(intent)
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("com.android.chrome", intent.`package`)
        assertEquals(BuildConfig.TARGET_URL, intent.data.toString())
        val root = activity.findViewById<ViewGroup>(android.R.id.content)
        val container = root.getChildAt(0) as FrameLayout
        val webView = container.getChildAt(0) as WebView
        assertNull(shadowOf(webView).lastLoadedUrl)
        controller.pause().resume()
        assertEquals(BuildConfig.TARGET_URL, shadowOf(webView).lastLoadedUrl)
    }

    @Test
    fun defaultModeKeepsTheExistingWebViewBehavior() {
        val controller = Robolectric.buildActivity(MainActivity::class.java)
        val activity = controller.get()
        activity.getPreferences(Context.MODE_PRIVATE).edit().clear().commit()
        controller.setup()
        assertNull(shadowOf(activity).nextStartedActivity)
        val root = activity.findViewById<ViewGroup>(android.R.id.content)
        val container = root.getChildAt(0) as FrameLayout
        val webView = container.getChildAt(0) as WebView
        assertEquals(BuildConfig.TARGET_URL, shadowOf(webView).lastLoadedUrl)
    }
}
