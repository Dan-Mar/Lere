package com.lere.cartube

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat

/**
 * Detecta si el coche está en movimiento usando la velocidad del GPS del móvil.
 * Mientras se circula, el vídeo queda bloqueado.
 */
class DrivingMonitor(private val context: Context, private val onChange: (State) -> Unit) {

    enum class State { PARKED, DRIVING, NO_PERMISSION }

    private val locationManager = context.getSystemService(LocationManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var state: State? = null
    private var lastMovingAt = 0L
    private var movingSince = 0L

    private fun resumeDelayMs() = Prefs.resumeDelaySec(context) * 1000L

    private val listener = LocationListener { loc -> onLocation(loc) }

    private val stopCheck = object : Runnable {
        override fun run() {
            // Si dejamos de recibir posiciones con velocidad, volvemos a "aparcado" tras un tiempo
            if (System.currentTimeMillis() - lastMovingAt > resumeDelayMs()) {
                movingSince = 0L
                if (state == State.DRIVING) update(State.PARKED)
            }
            handler.postDelayed(this, 1000)
        }
    }

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun start() {
        if (!hasPermission()) {
            update(State.NO_PERMISSION)
            return
        }
        update(State.PARKED)
        runCatching {
            locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, listener, Looper.getMainLooper())
        }
        runCatching {
            locationManager.requestLocationUpdates(LocationManager.FUSED_PROVIDER, 1000L, 0f, listener, Looper.getMainLooper())
        }
        handler.post(stopCheck)
    }

    fun stop() {
        runCatching { locationManager.removeUpdates(listener) }
        handler.removeCallbacks(stopCheck)
    }

    /** Vuelve a comprobar el permiso (por si se concedió con la app del coche ya abierta). */
    fun retryIfNeeded() {
        if (state == State.NO_PERMISSION && hasPermission()) retry()
    }

    private fun retry() {
        stop()
        state = null
        start()
    }

    private fun onLocation(loc: Location) {
        if (!loc.hasSpeed()) return
        val kmh = loc.speed * 3.6f
        val now = System.currentTimeMillis()
        if (kmh >= Prefs.speedLimitKmh(context)) {
            if (movingSince == 0L) movingSince = now
            lastMovingAt = now
            if (now - movingSince >= Prefs.blockDelaySec(context) * 1000L) update(State.DRIVING)
        } else if (now - lastMovingAt > resumeDelayMs()) {
            movingSince = 0L
            update(State.PARKED)
        }
    }

    private fun update(newState: State) {
        if (newState != state) {
            state = newState
            onChange(newState)
        }
    }
}
