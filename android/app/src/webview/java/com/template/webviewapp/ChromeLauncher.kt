package com.template.webviewapp

import android.content.Context
import android.net.Uri

internal class ChromeLauncher(context: Context) {
    fun launch(uri: Uri): Nothing = error("Chrome mode is not included in this build")
}
