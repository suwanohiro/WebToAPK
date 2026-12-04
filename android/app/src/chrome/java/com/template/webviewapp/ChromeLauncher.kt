package com.template.webviewapp

import android.content.Context
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent

internal class ChromeLauncher(private val context: Context) {
    fun launch(uri: Uri) {
        val tab = CustomTabsIntent.Builder().setShowTitle(true).build()
        tab.intent.setPackage("com.android.chrome")
        tab.launchUrl(context, uri)
    }
}
