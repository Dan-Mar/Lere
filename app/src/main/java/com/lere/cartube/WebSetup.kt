package com.lere.cartube

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebResourceRequest
import java.net.URLEncoder

object WebSetup {
    const val HOME_URL = "https://m.youtube.com/"

    fun searchUrl(query: String): String =
        "https://m.youtube.com/results?search_query=" + URLEncoder.encode(query, "UTF-8")

    @SuppressLint("SetJavaScriptEnabled")
    fun configure(webView: WebView) {
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            loadWithOverviewMode = true
            useWideViewPort = true
            // Quitamos la marca "wv" para que YouTube/Google nos traten como un navegador normal
            userAgentString = userAgentString.replace("; wv", "").replace(" Version/4.0", "")
        }
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                // Evita que se abran apps externas (intent://, vnd.youtube://...)
                val scheme = request.url.scheme ?: return true
                return scheme != "http" && scheme != "https"
            }
        }
    }

    const val JS_PAUSE = "document.querySelectorAll('video').forEach(function(v){v.pause();});"
    const val JS_TOGGLE = "(function(){var v=document.querySelector('video');" +
        "if(v){if(v.paused){v.play();}else{v.pause();}}})();"
}
