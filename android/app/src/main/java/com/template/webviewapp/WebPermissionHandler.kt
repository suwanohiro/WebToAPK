package com.template.webviewapp

import android.Manifest
import android.app.AlertDialog
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.WebView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import java.net.IDN
import java.net.URI
import java.net.URISyntaxException
import java.util.Locale

internal class WebPermissionHandler(private val activity: ComponentActivity) {
    private data class Pending(
        val owner: WebView,
        val request: PermissionRequest?,
        val locationOrigin: String?,
        val permissions: List<String>,
        val complete: (Boolean) -> Unit
    )

    private var pending: Pending? = null
    private var dialog: AlertDialog? = null
    private var systemRequestInFlight = false
    private val requestPermissions = activity.registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        systemRequestInFlight = false
        val current = pending ?: return@registerForActivityResult
        finish(current, true)
    }

    fun requestMedia(owner: WebView, request: PermissionRequest) {
        val mapping = mediaPermissions(request.resources.toList())
        val origin = secureOrigin(request.origin)
        if (mapping == null || origin == null || pending != null || systemRequestInFlight) {
            reject(request)
            return
        }
        val current = Pending(owner, request, null, mapping.values.toList()) { accepted ->
            val granted = if (accepted) {
                mapping.filterValues { isGranted(it) }.keys.toTypedArray()
            } else {
                emptyArray()
            }
            if (granted.isEmpty()) request.deny() else request.grant(granted)
        }
        val labels = mapping.keys.map {
            activity.getString(
                if (it == PermissionRequest.RESOURCE_VIDEO_CAPTURE) R.string.permission_camera
                else R.string.permission_microphone
            )
        }
        ask(current, origin, labels)
    }

    fun requestLocation(owner: WebView, origin: String, callback: GeolocationPermissions.Callback) {
        val displayOrigin = secureOrigin(Uri.parse(origin))
        if (displayOrigin == null || pending != null || systemRequestInFlight) {
            callback.invoke(origin, false, false)
            unavailable()
            return
        }
        val permissions = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        val current = Pending(owner, null, origin, permissions) { accepted ->
            callback.invoke(origin, accepted && permissions.any { isGranted(it) }, false)
        }
        ask(current, displayOrigin, listOf(activity.getString(R.string.permission_location)))
    }

    fun cancel(request: PermissionRequest) {
        if (pending?.request === request) abandon()
    }

    fun cancelLocation(owner: WebView) {
        if (pending?.owner === owner && pending?.locationOrigin != null) abandon()
    }

    fun close(owner: WebView) {
        pending?.takeIf { it.owner === owner }?.let { finish(it, false) }
    }

    fun destroy() {
        pending?.let { finish(it, false) }
    }

    private fun ask(current: Pending, origin: String, labels: List<String>) {
        pending = current
        dialog = AlertDialog.Builder(activity)
            .setTitle(R.string.permission_title)
            .setMessage(activity.getString(R.string.permission_message, origin, labels.joinToString("、")))
            .setPositiveButton(R.string.permission_allow) { _, _ ->
                if (pending !== current) return@setPositiveButton
                val missing = current.permissions.filterNot { isGranted(it) }
                val locationAlreadyGranted = current.locationOrigin != null &&
                    current.permissions.any { isGranted(it) }
                if (missing.isEmpty() || locationAlreadyGranted) {
                    finish(current, true)
                } else {
                    systemRequestInFlight = true
                    val toRequest = if (current.locationOrigin != null) current.permissions else missing
                    requestPermissions.launch(toRequest.toTypedArray())
                }
            }
            .setNegativeButton(R.string.permission_deny) { _, _ -> finish(current, false) }
            .setOnCancelListener { finish(current, false) }
            .show()
    }

    private fun finish(current: Pending, accepted: Boolean) {
        if (pending !== current) return
        pending = null
        dialog?.dismiss()
        dialog = null
        current.complete(accepted)
    }

    private fun abandon() {
        pending = null
        dialog?.dismiss()
        dialog = null
    }

    private fun isGranted(permission: String) =
        ContextCompat.checkSelfPermission(activity, permission) == PackageManager.PERMISSION_GRANTED

    private fun reject(request: PermissionRequest) {
        request.deny()
        unavailable()
    }

    private fun unavailable() {
        Log.w("WebViewApp", "Web permission request rejected or unsupported")
        Toast.makeText(activity, R.string.permission_unavailable, Toast.LENGTH_LONG).show()
    }
}

internal fun mediaPermissions(resources: List<String>): Map<String, String>? {
    if (resources.isEmpty()) return null
    val permissions = mutableMapOf<String, String>()
    for (resource in resources) {
        permissions[resource] = when (resource) {
            PermissionRequest.RESOURCE_VIDEO_CAPTURE ->
                if (BuildConfig.ENABLE_CAMERA) Manifest.permission.CAMERA else return null
            PermissionRequest.RESOURCE_AUDIO_CAPTURE ->
                if (BuildConfig.ENABLE_MICROPHONE) Manifest.permission.RECORD_AUDIO else return null
            else -> return null
        }
    }
    return permissions
}

internal fun secureOrigin(uri: Uri): String? {
    val ipv6 = if (uri.authority?.startsWith("[") == true) {
        try {
            URI(uri.toString())
        } catch (e: URISyntaxException) {
            Log.w("WebViewApp", "Invalid origin", e)
            return null
        }
    } else {
        null
    }
    val host = if (ipv6 != null) ipv6.host else uri.host
    val port = if (ipv6 != null) ipv6.port else uri.port
    if (!uri.scheme.equals("https", true) || host.isNullOrEmpty() || uri.userInfo != null || port > 65535) {
        return null
    }
    val safeHost = try {
        if (host.contains(':')) {
            if (host.startsWith("[") && host.endsWith("]")) host else "[$host]"
        } else {
            IDN.toASCII(host, IDN.USE_STD3_ASCII_RULES).lowercase(Locale.ROOT)
        }
    } catch (e: IllegalArgumentException) {
        Log.w("WebViewApp", "Invalid origin host", e)
        return null
    }
    val portSuffix = if (port == -1 || port == 443) "" else ":$port"
    return "https://$safeHost$portSuffix"
}
