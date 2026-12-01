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
    fun configure(webView: WebView, onPageFinished: ((WebView) -> Unit)? = null) {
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

            override fun onPageFinished(view: WebView, url: String?) {
                onPageFinished?.invoke(view)
            }
        }
    }

    /** Nombre del puente JS que usa la pantalla del coche. */
    const val JS_BRIDGE = "LereCar"

    /**
     * Cuando se toca un campo de texto en la página (p. ej. el buscador de YouTube) le quitamos
     * el foco y avisamos a la app para abrir el teclado de Android Auto en su lugar.
     */
    const val JS_CAPTURE_INPUTS = "(function(){if(window.__lereInputs)return;window.__lereInputs=1;" +
        "document.addEventListener('focusin',function(e){var t=e.target;if(!t)return;" +
        "var tag=t.tagName,type=(t.type||'').toLowerCase();" +
        "if((tag=='INPUT'&&['text','search','url','email',''].indexOf(type)>=0)||tag=='TEXTAREA'){" +
        "t.blur();LereCar.openKeyboard(t.value||'');}},true);})();"

    /**
     * Fija la calidad del vídeo: la guarda como preferencia de YouTube (localStorage) y,
     * si hay un reproductor cargado, se la aplica directamente.
     */
    fun jsSetQuality(height: Int): String {
        val name = when (height) {
            144 -> "tiny"; 240 -> "small"; 360 -> "medium"; 480 -> "large"; 720 -> "hd720"; else -> "hd1080"
        }
        return "(function(){try{var n=Date.now();localStorage.setItem('yt-player-quality'," +
            "JSON.stringify({data:JSON.stringify({quality:$height,previousQuality:$height})," +
            "expiration:n+31536000000,creation:n}));}catch(e){}" +
            "var p=document.getElementById('movie_player');" +
            "if(p&&p.getPlaybackQuality&&p.getPlaybackQuality()!='$name'){" +
            "if(p.setPlaybackQualityRange)p.setPlaybackQualityRange('$name','$name');" +
            "if(p.setPlaybackQuality)p.setPlaybackQuality('$name');}})();"
    }

    /** Mide fps de la página (requestAnimationFrame) y estado del vídeo; devuelve un texto. */
    const val JS_STATS = "(function(){var w=window;if(!w.__lereRaf){w.__lereRaf={n:0,fps:0,t:performance.now()};" +
        "(function f(now){var s=w.__lereRaf;s.n++;if(now-s.t>=1000){s.fps=Math.round(s.n*1000/(now-s.t));s.n=0;s.t=now;}" +
        "requestAnimationFrame(f);})(performance.now());}" +
        "var r=w.__lereRaf.fps+' fps';var v=document.querySelector('video');" +
        "if(v){r+=' · vídeo '+v.videoWidth+'x'+v.videoHeight;" +
        "if(v.getVideoPlaybackQuality){var q=v.getVideoPlaybackQuality();" +
        "var d=q.droppedVideoFrames-(w.__lereD||0),t=q.totalVideoFrames-(w.__lereT||0);" +
        "w.__lereD=q.droppedVideoFrames;w.__lereT=q.totalVideoFrames;" +
        "r+=' · '+t+' fps, '+d+' perdidos';}if(v.paused)r+=' (pausa)';}return r;})()"

    const val JS_PAUSE = "document.querySelectorAll('video').forEach(function(v){v.pause();});"
    const val JS_TOGGLE = "(function(){var v=document.querySelector('video');" +
        "if(v){if(v.paused){v.play();}else{v.pause();}}})();"
}
