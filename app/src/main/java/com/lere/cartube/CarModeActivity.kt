package com.lere.cartube

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import java.lang.ref.WeakReference

/**
 * Pantalla negra en el móvil mientras Lere se usa en el coche.
 *
 * Android dibuja la pantalla del coche al ritmo de la pantalla del móvil: si el móvil está
 * bloqueado baja a ~30 Hz y en el coche se ven tirones. Esta pantalla (visible incluso con el
 * móvil bloqueado) pide la frecuencia máxima y fuerza un redibujado continuo para mantenerla.
 */
class CarModeActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        current = WeakReference(this)

        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.attributes = window.attributes.apply {
            screenBrightness = 0.01f // brillo al mínimo
            maxRefreshRateMode()?.let { preferredDisplayModeId = it }
        }

        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        root.addView(TextView(this).apply {
            text = "Lere · modo coche\n\nMantiene la imagen fluida en el coche.\nToca para volver al móvil."
            setTextColor(0xFF333333.toInt())
            textSize = 16f
            gravity = Gravity.CENTER
        }, FrameLayout.LayoutParams(-1, -1))
        // Punto casi invisible que se redibuja en cada fotograma: evita que la pantalla
        // adaptativa baje la frecuencia al ver contenido quieto.
        root.addView(Ticker(this), FrameLayout.LayoutParams(4, 4, Gravity.BOTTOM or Gravity.END))
        root.setOnClickListener { finish() }
        setContentView(root)
    }

    private fun maxRefreshRateMode(): Int? {
        if (Build.VERSION.SDK_INT < 30) return null
        val d = display ?: return null
        val cur = d.mode
        return d.supportedModes
            .filter { it.physicalWidth == cur.physicalWidth && it.physicalHeight == cur.physicalHeight }
            .maxByOrNull { it.refreshRate }?.modeId
    }

    override fun onDestroy() {
        if (current?.get() === this) current = null
        super.onDestroy()
    }

    private class Ticker(ctx: Context) : View(ctx) {
        private val paint = Paint()
        private var n = 0
        override fun onDraw(canvas: Canvas) {
            n++
            paint.color = if (n % 2 == 0) 0xFF010101.toInt() else 0xFF000000.toInt()
            canvas.drawPaint(paint)
            postInvalidateOnAnimation()
        }
    }

    companion object {
        private const val TAG = "CarModeActivity"
        private var current: WeakReference<CarModeActivity>? = null

        fun canStartFromBackground(ctx: Context) = Settings.canDrawOverlays(ctx)

        fun start(ctx: Context) {
            if (!Prefs.carMode(ctx)) return
            runCatching {
                ctx.startActivity(
                    Intent(ctx, CarModeActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                )
            }.onFailure { Log.w(TAG, "No se pudo abrir el modo coche", it) }
        }

        fun stop() {
            current?.get()?.finish()
            current = null
        }
    }
}
