package com.template.webviewapp

import android.Manifest
import android.app.AlertDialog
import android.content.DialogInterface
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Looper
import android.webkit.PermissionRequest
import android.webkit.WebView
import androidx.activity.ComponentActivity
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlertDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class WebPermissionPromptTest {
    private lateinit var activity: ComponentActivity
    private lateinit var handler: WebPermissionHandler
    private lateinit var webView: WebView

    @Before
    fun setUp() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java)
        activity = controller.get()
        handler = WebPermissionHandler(activity)
        controller.setup()
        webView = WebView(activity)
    }

    @Test
    fun insecureAndUnknownRequestsAreDenied() {
        val insecure = FakeRequest("http://example.com", PermissionRequest.RESOURCE_VIDEO_CAPTURE)
        handler.requestMedia(webView, insecure)
        assertTrue(insecure.denied)

        val unknown = FakeRequest("https://example.com", "unknown")
        handler.requestMedia(webView, unknown)
        assertTrue(unknown.denied)
    }

    @Test
    fun originsAreDisplayedWithoutCredentialsOrUnicodeSpoofing() {
        assertNull(secureOrigin(Uri.parse("https://example.com@evil.example")))
        assertEquals(
            "https://xn--bcher-kva.example:8443",
            secureOrigin(Uri.parse("https://bücher.example:8443/path"))
        )
        val ipv6 = Uri.parse("https://[::1]:443")
        assertEquals("https://[::1]", secureOrigin(ipv6))
    }

    @Test
    fun cameraRequiresSiteConsentEvenWhenAndroidPermissionIsGranted() {
        assumeTrue(BuildConfig.ENABLE_CAMERA)
        shadowOf(activity.application).grantPermissions(Manifest.permission.CAMERA)
        val request = FakeRequest("https://example.com", PermissionRequest.RESOURCE_VIDEO_CAPTURE)
        handler.requestMedia(webView, request)
        assertFalse(request.denied)
        assertNull(request.granted)
        val dialog = ShadowAlertDialog.getLatestAlertDialog() as AlertDialog
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertArrayEquals(arrayOf(PermissionRequest.RESOURCE_VIDEO_CAPTURE), request.granted)
    }

    @Suppress("DEPRECATION")
    @Test
    fun androidPermissionDenialIsReturnedToTheSite() {
        assumeTrue(BuildConfig.ENABLE_MICROPHONE)
        shadowOf(activity.application).denyPermissions(Manifest.permission.RECORD_AUDIO)
        val request = FakeRequest("https://example.com", PermissionRequest.RESOURCE_AUDIO_CAPTURE)
        handler.requestMedia(webView, request)
        val dialog = ShadowAlertDialog.getLatestAlertDialog() as AlertDialog
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val systemRequest = shadowOf(activity).lastRequestedPermission
        assertArrayEquals(arrayOf(Manifest.permission.RECORD_AUDIO), systemRequest.requestedPermissions)
        activity.onRequestPermissionsResult(
            systemRequest.requestCode, systemRequest.requestedPermissions,
            intArrayOf(PackageManager.PERMISSION_DENIED)
        )
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(request.denied)
        assertNull(request.granted)
    }

    @Test
    fun cancellationDoesNotGrantAndAllowsAnotherRequest() {
        assumeTrue(BuildConfig.ENABLE_CAMERA && BuildConfig.ENABLE_MICROPHONE)
        val first = FakeRequest("https://example.com", PermissionRequest.RESOURCE_VIDEO_CAPTURE)
        handler.requestMedia(webView, first)
        handler.cancel(first)

        val second = FakeRequest("https://other.example", PermissionRequest.RESOURCE_AUDIO_CAPTURE)
        handler.requestMedia(webView, second)
        val dialog = ShadowAlertDialog.getLatestAlertDialog() as AlertDialog
        dialog.getButton(DialogInterface.BUTTON_NEGATIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertNull(first.granted)
        assertFalse(first.denied)
        assertTrue(second.denied)
    }

    @Test
    fun approximateLocationCanBeGrantedAfterSiteConsent() {
        assumeTrue(BuildConfig.ENABLE_LOCATION)
        shadowOf(activity.application).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        var allowed = false
        handler.requestLocation(webView, "https://example.com") { _, allow, _ -> allowed = allow }
        assertFalse(allowed)
        val dialog = ShadowAlertDialog.getLatestAlertDialog() as AlertDialog
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(allowed)
    }

    @Test
    fun overlappingRequestsAreDeniedRatherThanGrantedToAnotherOrigin() {
        assumeTrue(BuildConfig.ENABLE_CAMERA && BuildConfig.ENABLE_MICROPHONE)
        val first = FakeRequest("https://example.com", PermissionRequest.RESOURCE_VIDEO_CAPTURE)
        val second = FakeRequest("https://other.example", PermissionRequest.RESOURCE_AUDIO_CAPTURE)
        handler.requestMedia(webView, first)
        handler.requestMedia(webView, second)
        assertTrue(second.denied)
        assertNull(first.granted)
        handler.close(webView)
        assertTrue(first.denied)
    }

    private class FakeRequest(private val site: String, private vararg val requested: String) :
        PermissionRequest() {
        var denied = false
        var granted: Array<out String>? = null

        override fun getOrigin(): Uri = Uri.parse(site)
        override fun getResources(): Array<out String> = requested
        override fun grant(resources: Array<out String>) {
            granted = resources
        }
        override fun deny() {
            denied = true
        }
    }
}
