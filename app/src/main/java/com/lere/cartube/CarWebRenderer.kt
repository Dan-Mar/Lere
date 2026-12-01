package com.lere.cartube

import android.app.Presentation
import android.content.Context
import android.graphics.Color
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.TextView
import androidx.car.app.CarContext
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer

/**
 * Dibuja un WebView con YouTube en la pantalla del coche.
 *
 * Android Auto nos entrega un Surface; creamos un VirtualDisplay sobre él y mostramos
 * una Presentation (ventana normal de Android) con el WebView. Los toques de la pantalla
 * del coche llegan por SurfaceCallback y se reenvían al WebView como MotionEvents.
 */
class CarWebRenderer(
    private val carContext: CarContext,
    /** Se llama cuando el usuario toca un campo de texto de la página. */
    private val onTextInputRequested: (String) -> Unit,
) : SurfaceCallback {

    private val handler = Handler(Looper.getMainLooper())
    private var virtualDisplay: VirtualDisplay? = null
    private var presentation: CarPresentation? = null
    private var width = 0
    private var height = 0
    private var visibleArea: Rect? = null

    private var pendingUrl: String = WebSetup.HOME_URL
    private var savedState: Bundle? = null
    private var drivingState = DrivingMonitor.State.PARKED

    // Arrastre sintético para convertir los "scroll" del coche en gestos táctiles
    private var dragDownTime = 0L
    private var dragX = 0f
    private var dragY = 0f
    private val endDrag = Runnable { finishDrag() }

    // YouTube a veces sube la calidad por su cuenta: la volvemos a fijar cada pocos segundos
    private val qualityLoop = object : Runnable {
        override fun run() {
            val q = Prefs.videoQuality(carContext)
            if (q > 0) presentation?.webView?.evaluateJavascript(WebSetup.jsSetQuality(q), null)
            handler.postDelayed(this, 3000)
        }
    }

    private val pauseLoop = object : Runnable {
        override fun run() {
            if (drivingState != DrivingMonitor.State.PARKED && !Prefs.audioWhileDriving(carContext)) {
                presentation?.webView?.evaluateJavascript(WebSetup.JS_PAUSE, null)
                handler.postDelayed(this, 1500)
            }
        }
    }

    override fun onSurfaceAvailable(container: SurfaceContainer) {
        val surface = container.surface ?: return
        width = container.width
        height = container.height
        val existing = virtualDisplay
        if (existing != null) {
            if (existing.surface !== surface) existing.surface = surface
            val m = existing.display.let { android.util.DisplayMetrics().also { dm -> it.getRealMetrics(dm) } }
            if (m.widthPixels != width || m.heightPixels != height || m.densityDpi != container.dpi) {
                existing.resize(width, height, container.dpi)
            }
            return
        }
        val dm = carContext.getSystemService(DisplayManager::class.java)
        val flags = DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION or
            DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY
        val vd = if (android.os.Build.VERSION.SDK_INT >= 34) {
            // Frecuencia de la pantalla virtual (con el móvil bloqueado Android parece guiarse por ella)
            val config = android.hardware.display.VirtualDisplayConfig.Builder("LereCarDisplay", width, height, container.dpi)
                .setSurface(surface)
                .setFlags(flags)
                .setRequestedRefreshRate(Prefs.carRefresh(carContext).toFloat())
                .build()
            dm.createVirtualDisplay(config, null, null) ?: return
        } else {
            dm.createVirtualDisplay("LereCarDisplay", width, height, container.dpi, surface, flags)
        }
        virtualDisplay = vd
        showPresentation(vd.display)
    }

    // La "zona visible" cambia cada vez que Android Auto muestra algo pasajero (p. ej. una
    // notificación). Recolocar la web en cada cambio hacía que el vídeo fuera a tirones, así que
    // solo usamos la "zona estable", que no cambia con esos avisos.
    override fun onVisibleAreaChanged(visibleArea: Rect) = Unit

    override fun onStableAreaChanged(stableArea: Rect) {
        if (stableArea == visibleArea) return
        this.visibleArea = Rect(stableArea)
        presentation?.applyVisibleArea(stableArea)
    }

    override fun onSurfaceDestroyed(container: SurfaceContainer) {
        release()
    }

    override fun onClick(x: Float, y: Float) {
        val now = SystemClock.uptimeMillis()
        dispatch(MotionEvent.ACTION_DOWN, now, now, x, y)
        dispatch(MotionEvent.ACTION_UP, now, now + 60, x, y)
    }

    override fun onScroll(distanceX: Float, distanceY: Float) {
        val now = SystemClock.uptimeMillis()
        if (dragDownTime == 0L) {
            dragDownTime = now
            dragX = width / 2f
            dragY = height / 2f
            dispatch(MotionEvent.ACTION_DOWN, dragDownTime, now, dragX, dragY)
        }
        dragX = (dragX - distanceX).coerceIn(0f, width.toFloat())
        dragY = (dragY - distanceY).coerceIn(0f, height.toFloat())
        dispatch(MotionEvent.ACTION_MOVE, dragDownTime, now, dragX, dragY)
        handler.removeCallbacks(endDrag)
        handler.postDelayed(endDrag, 120)
    }

    override fun onFling(velocityX: Float, velocityY: Float) {
        handler.removeCallbacks(endDrag)
        finishDrag()
    }

    override fun onScale(focusX: Float, focusY: Float, scaleFactor: Float) = Unit

    private fun finishDrag() {
        if (dragDownTime == 0L) return
        dispatch(MotionEvent.ACTION_UP, dragDownTime, SystemClock.uptimeMillis(), dragX, dragY)
        dragDownTime = 0L
    }

    private fun dispatch(action: Int, downTime: Long, eventTime: Long, x: Float, y: Float) {
        val root = presentation?.root ?: return
        val ev = MotionEvent.obtain(downTime, eventTime, action, x, y, 0)
        ev.source = android.view.InputDevice.SOURCE_TOUCHSCREEN
        root.dispatchTouchEvent(ev)
        ev.recycle()
    }

    // ---- Acciones que vienen de los botones de Android Auto ----

    fun load(url: String) {
        pendingUrl = url
        presentation?.webView?.loadUrl(url) ?: run { savedState = null }
    }

    fun goBack(): Boolean {
        val p = presentation ?: return false
        if (p.exitFullscreen()) return true
        val wv = p.webView ?: return false
        if (wv.canGoBack()) {
            wv.goBack()
            return true
        }
        return false
    }

    fun toggleStats() {
        Prefs.setShowStats(carContext, !Prefs.showStats(carContext))
        presentation?.refreshStats()
    }

    fun pause() {
        presentation?.webView?.evaluateJavascript(WebSetup.JS_PAUSE, null)
    }

    fun togglePlay() {
        presentation?.webView?.evaluateJavascript(WebSetup.JS_TOGGLE, null)
    }

    fun setDrivingState(state: DrivingMonitor.State) {
        drivingState = state
        presentation?.updateBlocker(state)
        handler.removeCallbacks(pauseLoop)
        if (state != DrivingMonitor.State.PARKED) handler.post(pauseLoop)
    }

    fun release() {
        handler.removeCallbacksAndMessages(null)
        dragDownTime = 0L
        presentation?.let { p ->
            p.webView?.let { wv ->
                savedState = Bundle().also { wv.saveState(it) }
                pendingUrl = wv.url ?: pendingUrl
            }
            p.destroyWebView()
            runCatching { p.dismiss() }
        }
        presentation = null
        virtualDisplay?.release()
        virtualDisplay = null
    }

    private fun showPresentation(display: Display) {
        val p = CarPresentation(carContext, display)
        presentation = p
        try {
            p.show()
        } catch (e: WindowManager.InvalidDisplayException) {
            Log.e(TAG, "No se pudo mostrar en la pantalla del coche", e)
            presentation = null
            return
        }
        visibleArea?.let { p.applyVisibleArea(it) }
        p.updateBlocker(drivingState)
        if (drivingState != DrivingMonitor.State.PARKED) handler.post(pauseLoop)
        handler.removeCallbacks(qualityLoop)
        handler.post(qualityLoop)
    }

    private inner class CarPresentation(context: Context, display: Display) :
        Presentation(context, display, androidx.appcompat.R.style.Theme_AppCompat_NoActionBar) {

        lateinit var root: FrameLayout
        var webView: WebView? = null
        private lateinit var content: FrameLayout
        private lateinit var blocker: TextView
        private var stats: TextView? = null
        private var drawCount = 0
        private var dpiInfo = ""
        private var customView: View? = null
        private var customViewCallback: WebChromeClient.CustomViewCallback? = null

        override fun onCreate(savedInstanceState: Bundle?) {
            super.onCreate(savedInstanceState)
            // Las ventanas tipo Presentation no siempre usan la GPU por defecto: sin esto
            // el WebView y el vídeo se dibujan por software y van a tirones.
            window?.setFlags(
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
            )
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            root = FrameLayout(context).apply { setBackgroundColor(Color.BLACK) }
            content = FrameLayout(context)
            root.addView(content, match())

            val wv = WebView(context)
            WebSetup.configure(wv) { view ->
                view.evaluateJavascript(WebSetup.JS_CAPTURE_INPUTS, null)
                val q = Prefs.videoQuality(context)
                if (q > 0) view.evaluateJavascript(WebSetup.jsSetQuality(q), null)
            }
            wv.addJavascriptInterface(object {
                @android.webkit.JavascriptInterface
                fun openKeyboard(current: String) {
                    handler.post { onTextInputRequested(current) }
                }
            }, WebSetup.JS_BRIDGE)
            wv.webChromeClient = object : WebChromeClient() {
                override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                    exitFullscreen()
                    customView = view
                    customViewCallback = callback
                    content.addView(view, match())
                }

                override fun onHideCustomView() {
                    removeCustomView()
                }
            }
            // Que Android no baje la prioridad del proceso que dibuja la web
            wv.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
            content.addView(wv, match())
            webView = wv
            val state = savedState
            if (state != null && wv.restoreState(state) != null) {
                savedState = null
            } else {
                wv.loadUrl(pendingUrl)
            }

            blocker = TextView(context).apply {
                setBackgroundColor(Color.BLACK)
                setTextColor(Color.WHITE)
                textSize = 26f
                gravity = Gravity.CENTER
                setPadding(64, 64, 64, 64)
                visibility = View.GONE
                isClickable = true // absorbe los toques mientras se conduce
            }
            root.addView(blocker, match())

            // Panel de diagnóstico (se enciende/apaga con el botón del coche o desde el móvil)
            val tv = TextView(context).apply {
                setBackgroundColor(0xCC000000.toInt())
                setTextColor(Color.GREEN)
                textSize = 16f
                setPadding(16, 10, 16, 10)
                text = "Diagnóstico: midiendo…"
                visibility = if (Prefs.showStats(context)) View.VISIBLE else View.GONE
            }
            root.addView(tv, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.START
            ))
            stats = tv
            // Cuenta cuántas veces se redibuja realmente nuestra ventana
            root.viewTreeObserver.addOnDrawListener { drawCount++ }
            handler.post(statsLoop)
            setContentView(root)
        }

        fun applyVisibleArea(area: Rect) {
            if (!::content.isInitialized) return
            // Dejamos el contenido dentro de la zona no tapada por los botones de Android Auto
            content.setPadding(area.left, area.top, (width - area.right).coerceAtLeast(0), (height - area.bottom).coerceAtLeast(0))
            (stats?.layoutParams as? FrameLayout.LayoutParams)?.let {
                it.leftMargin = area.left + 8
                it.topMargin = area.top + 8
                stats?.layoutParams = it
            }
        }

        fun updateBlocker(state: DrivingMonitor.State) {
            if (!::blocker.isInitialized) return
            when (state) {
                DrivingMonitor.State.PARKED -> blocker.visibility = View.GONE
                DrivingMonitor.State.DRIVING -> {
                    blocker.text = if (Prefs.audioWhileDriving(context))
                        "🚗  Vehículo en marcha\n\nEl vídeo se oculta mientras conduces.\nEl audio sigue sonando."
                    else
                        "🚗  Vehículo en marcha\n\nEl vídeo está en pausa mientras conduces."
                    blocker.visibility = View.VISIBLE
                }
                DrivingMonitor.State.NO_PERMISSION -> {
                    blocker.text = "📍  Falta el permiso de ubicación\n\nAbre Lere en el móvil y concede el permiso " +
                        "para que la app sepa cuándo estás aparcado."
                    blocker.visibility = View.VISIBLE
                }
            }
        }

        fun exitFullscreen(): Boolean {
            if (customView == null) return false
            customViewCallback?.onCustomViewHidden()
            removeCustomView()
            return true
        }

        private fun removeCustomView() {
            customView?.let { content.removeView(it) }
            customView = null
            customViewCallback = null
        }

        private val statsLoop = object : Runnable {
            override fun run() {
                val tv = stats ?: return
                val wv = webView ?: return
                handler.postDelayed(this, 1000)
                tv.visibility = if (Prefs.showStats(context)) View.VISIBLE else View.GONE
                if (tv.visibility != View.VISIBLE) { drawCount = 0; return }
                val frames = drawCount
                drawCount = 0
                val gpu = if (root.isHardwareAccelerated) "sí" else "NO"
                val disp = display
                val refresh = disp?.refreshRate?.toInt() ?: 0
                wv.evaluateJavascript(WebSetup.JS_STATS) { json ->
                    tv.text = "Ventana: $frames fps · GPU: $gpu\n" +
                        "Pantalla: ${width}x$height @${refresh}Hz\n" +
                        "Web: " + json.trim('"').replace("\\\"", "\"")
                }
            }
        }

        fun refreshStats() {
            handler.removeCallbacks(statsLoop)
            handler.post(statsLoop)
        }

        fun destroyWebView() {
            handler.removeCallbacks(statsLoop)
            webView?.let {
                content.removeView(it)
                it.destroy()
            }
            webView = null
        }

        private fun match() = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        )
    }

    companion object {
        private const val TAG = "CarWebRenderer"
    }
}
