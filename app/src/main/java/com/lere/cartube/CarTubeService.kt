package com.lere.cartube

import android.content.Intent
import androidx.car.app.CarAppService
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.validation.HostValidator

/**
 * Punto de entrada de Android Auto. Al ser una app instalada fuera de Play Store
 * aceptamos cualquier host (Android Auto debe tener activadas las "fuentes desconocidas").
 */
class CarTubeService : CarAppService() {
    override fun createHostValidator(): HostValidator = HostValidator.ALLOW_ALL_HOSTS_VALIDATOR

    override fun onCreateSession(): Session = object : Session() {
        override fun onCreateScreen(intent: Intent): Screen = BrowserScreen(carContext)
    }
}
