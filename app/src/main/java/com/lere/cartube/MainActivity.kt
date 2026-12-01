package com.lere.cartube

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebView
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

/**
 * App del móvil: instrucciones, permisos y acceso a YouTube para iniciar sesión
 * (las cookies se comparten con la pantalla del coche).
 */
class MainActivity : AppCompatActivity() {

    private lateinit var container: FrameLayout
    private lateinit var permissionButton: Button
    private lateinit var overlayButton: Button
    private var webView: WebView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        container = FrameLayout(this)
        container.addView(buildHome())
        setContentView(container)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val wv = webView
                when {
                    wv != null && wv.canGoBack() -> wv.goBack()
                    wv != null -> closeWeb()
                    else -> finish()
                }
            }
        })
    }

    override fun onResume() {
        super.onResume()
        refreshPermissionButton()
    }

    private fun buildHome(): View {
        val pad = dp(20)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 2, pad, pad)
        }
        col.addView(text("Lere", 32f, bold = true))
        col.addView(text("YouTube en Android Auto", 18f).apply { setTextColor(Color.LTGRAY) })

        permissionButton = button("") { requestLocation() }
        col.addView(permissionButton)

        col.addView(button("Abrir YouTube / iniciar sesión") { openWeb() })

        col.addView(button(qualityLabel()) {}.apply {
            setOnClickListener {
                val q = Prefs.QUALITIES
                val next = q[(q.indexOf(Prefs.videoQuality(this@MainActivity)) + 1) % q.size]
                Prefs.setVideoQuality(this@MainActivity, next)
                text = qualityLabel()
            }
        })

        col.addView(text("Bloqueo con el coche en marcha", 18f, bold = true).apply { setPadding(0, dp(16), 0, 0) })
        col.addView(cycleButton(Prefs.SPEED_LIMITS, { Prefs.speedLimitKmh(this) }, { Prefs.setSpeedLimitKmh(this, it) }) {
            "Tapar a partir de: $it km/h"
        })
        col.addView(cycleButton(Prefs.BLOCK_DELAYS, { Prefs.blockDelaySec(this) }, { Prefs.setBlockDelaySec(this, it) }) {
            "Tras: $it s seguidos en movimiento"
        })
        col.addView(cycleButton(Prefs.RESUME_DELAYS, { Prefs.resumeDelaySec(this) }, { Prefs.setResumeDelaySec(this, it) }) {
            "Mostrar de nuevo tras: $it s parado"
        })

        col.addView(button(refreshLabel()) {}.apply {
            setOnClickListener {
                val r = Prefs.CAR_REFRESH_RATES
                val next = r[(r.indexOf(Prefs.carRefresh(this@MainActivity)) + 1).mod(r.size)]
                Prefs.setCarRefresh(this@MainActivity, next)
                text = refreshLabel()
            }
        })

        col.addView(Switch(this).apply {
            text = "Pantalla negra en el móvil mientras se usa en el coche (evita tirones con el móvil bloqueado)"
            setTextColor(Color.WHITE)
            isChecked = Prefs.carMode(this@MainActivity)
            setOnCheckedChangeListener { _, checked -> Prefs.setCarMode(this@MainActivity, checked) }
            setPadding(0, dp(16), 0, dp(8))
        })
        overlayButton = button("") { askOverlay() }
        col.addView(overlayButton)

        col.addView(button("Quitar ahorro de batería (evita tirones)") { askIgnoreBattery() })

        col.addView(button("Reinstalar para Android Auto") { SelfInstaller.reinstall(this) })
        col.addView(text("Instalada por: " + SelfInstaller.installerName(this), 14f).apply {
            setTextColor(if (SelfInstaller.looksLikePlayStore(this@MainActivity)) Color.GREEN else Color.YELLOW)
        })

        col.addView(Switch(this).apply {
            text = "Seguir oyendo el audio con el coche en marcha (la pantalla se tapa)"
            setTextColor(Color.WHITE)
            isChecked = Prefs.audioWhileDriving(this@MainActivity)
            setOnCheckedChangeListener { _, checked -> Prefs.setAudioWhileDriving(this@MainActivity, checked) }
            setPadding(0, dp(16), 0, dp(16))
        })

        col.addView(Switch(this).apply {
            text = "Mostrar diagnóstico de fluidez en el coche"
            setTextColor(Color.WHITE)
            isChecked = Prefs.showStats(this@MainActivity)
            setOnCheckedChangeListener { _, checked -> Prefs.setShowStats(this@MainActivity, checked) }
            setPadding(0, dp(8), 0, dp(16))
        })

        col.addView(text(SETUP_TEXT, 15f).apply { setTextColor(Color.LTGRAY) })

        return ScrollView(this).apply { addView(col) }
    }

    private fun cycleButton(values: IntArray, get: () -> Int, set: (Int) -> Unit, label: (Int) -> String) =
        button(label(get()) + "  ↻") {}.apply {
            setOnClickListener {
                val next = values[(values.indexOf(get()) + 1).mod(values.size)]
                set(next)
                text = label(next) + "  ↻"
            }
        }

    private fun refreshLabel() =
        "Frecuencia pantalla del coche: ${Prefs.carRefresh(this)} Hz (toca para cambiar; se aplica al reabrir Lere en el coche)"

    private fun qualityLabel(): String {
        val q = Prefs.videoQuality(this)
        val name = if (q == 0) "automática (menú de YouTube)" else "${q}p fija"
        return "Calidad en el coche: $name (toca para cambiar)"
    }

    private fun refreshPermissionButton() {
        val granted = PERMISSIONS.all {
            ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
        }
        permissionButton.text = if (granted) "✓ Permisos de ubicación y micrófono concedidos"
            else "Conceder permisos (ubicación y micrófono)"
        permissionButton.isEnabled = !granted
        val overlay = CarModeActivity.canStartFromBackground(this)
        overlayButton.text = if (overlay) "✓ Permiso \"Mostrar sobre otras apps\" concedido"
            else "Permitir \"Mostrar sobre otras apps\" (para el modo coche)"
        overlayButton.isEnabled = !overlay
    }

    private fun askOverlay() {
        startActivity(
            android.content.Intent(
                android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                android.net.Uri.parse("package:$packageName")
            )
        )
    }

    @android.annotation.SuppressLint("BatteryLife")
    private fun askIgnoreBattery() {
        val pm = getSystemService(android.os.PowerManager::class.java)
        if (pm.isIgnoringBatteryOptimizations(packageName)) {
            android.widget.Toast.makeText(this, "Ya está sin ahorro de batería ✓", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        startActivity(
            android.content.Intent(
                android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                android.net.Uri.parse("package:$packageName")
            )
        )
    }

    private fun requestLocation() {
        ActivityCompat.requestPermissions(
            this,
            PERMISSIONS,
            1
        )
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refreshPermissionButton()
    }

    private fun openWeb() {
        val wv = WebView(this)
        WebSetup.configure(wv)
        wv.loadUrl(WebSetup.HOME_URL)
        webView = wv
        container.removeAllViews()
        container.addView(wv, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    private fun closeWeb() {
        CookieManager.getInstance().flush()
        webView?.destroy()
        webView = null
        container.removeAllViews()
        container.addView(buildHome())
        refreshPermissionButton()
    }

    private fun text(s: String, size: Float, bold: Boolean = false) = TextView(this).apply {
        text = s
        textSize = size
        setTextColor(Color.WHITE)
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        setPadding(0, dp(6), 0, dp(6))
    }

    private fun button(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        gravity = Gravity.CENTER
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { topMargin = dp(12) }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    companion object {
        private val PERMISSIONS = arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.RECORD_AUDIO,
        ) + if (android.os.Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.POST_NOTIFICATIONS) else emptyArray()

        private val SETUP_TEXT = """
            Cómo activarla en Android Auto (solo la primera vez):

            1. En el móvil abre Ajustes → Dispositivos conectados → Preferencias de conexión → Android Auto.
            2. Baja hasta "Versión" y tócala 10 veces. Acepta para activar los ajustes de desarrollador.
            3. Menú ⋮ (arriba a la derecha) → Ajustes para desarrolladores → activa "Fuentes desconocidas".
            4. En Android Auto → Personalizar launcher, asegúrate de que "Lere" está marcada.
            5. Conecta el móvil al coche y abre Lere desde la pantalla del coche.

            Seguridad: el vídeo se tapa con el coche en marcha (según el GPS del móvil); el umbral se ajusta arriba.
        """.trimIndent()
    }
}
