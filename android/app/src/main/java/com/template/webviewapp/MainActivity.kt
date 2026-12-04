package com.template.webviewapp

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Message
import android.util.Log
import android.view.Gravity
import android.view.ViewGroup
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.PopupMenu
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature

class MainActivity : androidx.activity.ComponentActivity() {
    private lateinit var container: FrameLayout
    private lateinit var webView: WebView
    private val popups = mutableListOf<WebView>()
    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private var signInDialog: AlertDialog? = null
    private val webPermissions = if (
        BuildConfig.ENABLE_CAMERA || BuildConfig.ENABLE_MICROPHONE || BuildConfig.ENABLE_LOCATION
    ) WebPermissionHandler(this) else null
    private var chromeLaunchPending = false
    private var pausedForChrome = false

    private val fileChooser = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uris = if (result.resultCode == Activity.RESULT_OK) {
            result.data?.clipData?.let { clip ->
                Array(clip.itemCount) { index -> clip.getItemAt(index).uri }
            } ?: result.data?.data?.let { arrayOf(it) }
        } else {
            null
        }
        filePathCallback?.onReceiveValue(uris)
        filePathCallback = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (BuildConfig.IS_FULLSCREEN) {
            WindowCompat.setDecorFitsSystemWindows(window, false)
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.hide(WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.navigationBars())
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        container = FrameLayout(this)
        webView = createWebView()
        container.addView(webView, matchParent())
        val menuButton = ImageButton(this).apply {
            setImageResource(android.R.drawable.ic_menu_more)
            contentDescription = getString(R.string.browser_menu)
            setOnClickListener { showMenu(this) }
        }
        val buttonSize = (48 * resources.displayMetrics.density).toInt()
        container.addView(menuButton, FrameLayout.LayoutParams(
            buttonSize, buttonSize, Gravity.TOP or Gravity.END
        ))
        if (!BuildConfig.IS_FULLSCREEN) {
            ViewCompat.setOnApplyWindowInsetsListener(menuButton) { button, insets ->
                val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
                val params = button.layoutParams as FrameLayout.LayoutParams
                params.topMargin = bars.top
                params.rightMargin = bars.right
                button.layoutParams = params
                insets
            }
        }
        setContentView(container)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val current = currentWebView()
                when {
                    current.canGoBack() -> current.goBack()
                    popups.isNotEmpty() -> closePopup(current)
                    else -> finish()
                }
            }
        })

        val restored = savedInstanceState != null && webView.restoreState(savedInstanceState) != null
        val openedChrome = savedInstanceState == null &&
            BuildConfig.INCLUDE_CHROME &&
            getPreferences(MODE_PRIVATE).getBoolean("chrome_mode_startup", true) &&
            openInChrome(BuildConfig.TARGET_URL)
        if (!restored && !openedChrome) {
            webView.loadUrl(BuildConfig.TARGET_URL)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWebView(): WebView = WebView(this).apply {
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            allowFileAccess = false
            allowContentAccess = true
            setSupportMultipleWindows(true)
            javaScriptCanOpenWindowsAutomatically = true
            setGeolocationEnabled(BuildConfig.ENABLE_LOCATION)
        }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_AUTHENTICATION)) {
            WebSettingsCompat.setWebAuthenticationSupport(
                settings, WebSettingsCompat.WEB_AUTHENTICATION_SUPPORT_FOR_APP
            )
            if (WebSettingsCompat.getWebAuthenticationSupport(settings) !=
                WebSettingsCompat.WEB_AUTHENTICATION_SUPPORT_FOR_APP
            ) {
                Log.w("WebViewApp", "Passkey support was disabled by WebView.")
            }
        } else {
            Log.w("WebViewApp", "This WebView does not support passkeys.")
        }

        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (!request.isForMainFrame) return false
                return handleNavigation(view, request.url)
            }

            @Deprecated("Deprecated in API")
            override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean =
                handleNavigation(view, Uri.parse(url))
        }

        val owner = this
        webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest) {
                if (BuildConfig.ENABLE_CAMERA || BuildConfig.ENABLE_MICROPHONE) {
                    checkNotNull(webPermissions).requestMedia(owner, request)
                } else {
                    request.deny()
                    Toast.makeText(this@MainActivity, R.string.permission_unavailable, Toast.LENGTH_LONG).show()
                }
            }

            override fun onPermissionRequestCanceled(request: PermissionRequest) {
                webPermissions?.cancel(request)
            }

            override fun onGeolocationPermissionsShowPrompt(
                origin: String, callback: GeolocationPermissions.Callback
            ) {
                if (BuildConfig.ENABLE_LOCATION) {
                    checkNotNull(webPermissions).requestLocation(owner, origin, callback)
                } else {
                    callback.invoke(origin, false, false)
                    Toast.makeText(this@MainActivity, R.string.permission_unavailable, Toast.LENGTH_LONG).show()
                }
            }

            override fun onGeolocationPermissionsHidePrompt() {
                webPermissions?.cancelLocation(owner)
            }

            override fun onCreateWindow(
                view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message
            ): Boolean {
                val popup = createWebView()
                popups.add(popup)
                container.addView(popup, container.childCount - 1, matchParent())
                val transport = resultMsg.obj as WebView.WebViewTransport
                transport.webView = popup
                resultMsg.sendToTarget()
                return true
            }

            override fun onCloseWindow(window: WebView) {
                closePopup(window)
            }

            override fun onShowFileChooser(
                webView: WebView,
                filePathCallback: ValueCallback<Array<Uri>>,
                fileChooserParams: FileChooserParams
            ): Boolean {
                this@MainActivity.filePathCallback?.onReceiveValue(null)
                this@MainActivity.filePathCallback = filePathCallback
                val intent = fileChooserParams.createIntent()
                intent.addCategory(Intent.CATEGORY_OPENABLE)
                return try {
                    fileChooser.launch(intent)
                    true
                } catch (e: ActivityNotFoundException) {
                    Log.w("WebViewApp", "No file picker available", e)
                    this@MainActivity.filePathCallback?.onReceiveValue(null)
                    this@MainActivity.filePathCallback = null
                    Toast.makeText(this@MainActivity, R.string.no_app_for_link, Toast.LENGTH_LONG).show()
                    true
                }
            }
        }
    }

    private fun handleNavigation(view: WebView, uri: Uri): Boolean {
        if (isGoogleSignIn(uri.scheme, uri.host)) {
            if (view != webView) view.post { closePopup(view) }
            showGoogleSignInDialog()
            return true
        }
        if (uri.scheme.equals("http", true) || uri.scheme.equals("https", true)) return false
        return try {
            startActivity(Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE))
            true
        } catch (e: ActivityNotFoundException) {
            Log.w("WebViewApp", "No app can handle this link", e)
            Toast.makeText(this, R.string.no_app_for_link, Toast.LENGTH_LONG).show()
            true
        }
    }

    private fun showGoogleSignInDialog() {
        if (signInDialog?.isShowing == true) return
        signInDialog = AlertDialog.Builder(this)
            .setTitle(R.string.google_sign_in_title)
            .setMessage(R.string.google_sign_in_message)
            .setPositiveButton(R.string.open_in_browser) { _, _ -> openInBrowser(webView.url) }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showMenu(anchor: ImageButton) {
        PopupMenu(this, anchor).apply {
            menu.add(R.string.reload_page).setOnMenuItemClickListener {
                currentWebView().reload()
                true
            }
            menu.add(R.string.open_in_browser).setOnMenuItemClickListener {
                openInBrowser(currentWebView().url)
                true
            }
            if (BuildConfig.INCLUDE_CHROME) {
                menu.add(R.string.open_in_chrome).setOnMenuItemClickListener {
                    openInChrome(currentWebView().url)
                    true
                }
                val preferences = getPreferences(MODE_PRIVATE)
                menu.add(R.string.chrome_default).apply {
                    isCheckable = true
                    isChecked = preferences.getBoolean("chrome_mode_startup", true)
                    setOnMenuItemClickListener {
                        val enabled = !isChecked
                        if (!enabled || openInChrome(currentWebView().url)) {
                            preferences.edit().putBoolean("chrome_mode_startup", enabled).apply()
                        }
                        true
                    }
                }
            }
            if (popups.isNotEmpty()) {
                menu.add(R.string.close_window).setOnMenuItemClickListener {
                    closePopup(currentWebView())
                    true
                }
            }
            show()
        }
    }

    private fun openInBrowser(url: String?) {
        val uri = Uri.parse(url ?: BuildConfig.TARGET_URL)
        if (!uri.scheme.equals("http", true) && !uri.scheme.equals("https", true)) {
            Toast.makeText(this, R.string.no_browser, Toast.LENGTH_LONG).show()
            return
        }
        try {
            startActivity(Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE))
        } catch (e: ActivityNotFoundException) {
            Log.w("WebViewApp", "No browser available", e)
            Toast.makeText(this, R.string.no_browser, Toast.LENGTH_LONG).show()
        }
    }

    private fun openInChrome(url: String?): Boolean {
        val uri = Uri.parse(url ?: BuildConfig.TARGET_URL)
        if ((!uri.scheme.equals("http", true) && !uri.scheme.equals("https", true)) ||
            uri.host.isNullOrEmpty()
        ) {
            Toast.makeText(this, R.string.no_browser, Toast.LENGTH_LONG).show()
            return false
        }
        return try {
            ChromeLauncher(this).launch(uri)
            chromeLaunchPending = true
            pausedForChrome = false
            true
        } catch (e: ActivityNotFoundException) {
            Log.w("WebViewApp", "Google Chrome is unavailable", e)
            Toast.makeText(this, R.string.chrome_unavailable, Toast.LENGTH_LONG).show()
            false
        }
    }

    private fun currentWebView(): WebView = popups.lastOrNull() ?: webView

    private fun closePopup(popup: WebView) {
        if (popups.remove(popup)) {
            webPermissions?.close(popup)
            container.removeView(popup)
            popup.destroy()
        }
    }

    private fun matchParent() = FrameLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
    )

    override fun onSaveInstanceState(outState: Bundle) {
        webView.saveState(outState)
        super.onSaveInstanceState(outState)
    }

    override fun onPause() {
        super.onPause()
        if (chromeLaunchPending) pausedForChrome = true
    }

    override fun onResume() {
        super.onResume()
        if (chromeLaunchPending && pausedForChrome) {
            chromeLaunchPending = false
            pausedForChrome = false
            if (webView.url == null) webView.loadUrl(BuildConfig.TARGET_URL)
        }
    }

    override fun onDestroy() {
        signInDialog?.dismiss()
        webPermissions?.destroy()
        filePathCallback?.onReceiveValue(null)
        popups.toList().forEach { closePopup(it) }
        container.removeView(webView)
        webView.destroy()
        super.onDestroy()
    }
}

internal fun isGoogleSignIn(scheme: String?, host: String?): Boolean =
    scheme.equals("https", ignoreCase = true) && host.equals("accounts.google.com", ignoreCase = true)
