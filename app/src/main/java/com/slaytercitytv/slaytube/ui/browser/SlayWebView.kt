package com.slaytercitytv.slaytube.ui.browser

import android.annotation.SuppressLint
import android.content.Context
import android.view.View
import android.webkit.WebView
import com.slaytercitytv.slaytube.data.Settings

/** WebView, który przy graniu w tle nie zgłasza się jako ukryty (inaczej film staje) */
@SuppressLint("ViewConstructor")
class SlayWebView(context: Context) : WebView(context) {
    private val keepAlive: Boolean
        get() {
            val s = Settings.current
            return (s.browserPip || s.browserAudio) && BrowserMedia.tabVisible.value &&
                (BrowserMedia.playing.value || BrowserMedia.inPip.value)
        }

    override fun onWindowVisibilityChanged(visibility: Int) {
        if (visibility != View.VISIBLE && keepAlive) super.onWindowVisibilityChanged(View.VISIBLE)
        else super.onWindowVisibilityChanged(visibility)
    }
}
