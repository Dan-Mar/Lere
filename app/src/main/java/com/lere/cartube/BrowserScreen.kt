package com.lere.cartube

import androidx.activity.OnBackPressedCallback
import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarIcon
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner

/** Pantalla principal en el coche: YouTube a pantalla completa + botones. */
class BrowserScreen(carContext: CarContext) : Screen(carContext), DefaultLifecycleObserver {

    private val renderer = CarWebRenderer(carContext) { current -> openSearch(current) }
    private val voice = VoiceSearch(carContext)
    private val drivingMonitor = DrivingMonitor(carContext) { state -> renderer.setDrivingState(state) }

    init {
        lifecycle.addObserver(this)
    }

    override fun onCreate(owner: LifecycleOwner) {
        PlaybackService.start(carContext)
        CarModeActivity.start(carContext)
        carContext.getCarService(AppManager::class.java).setSurfaceCallback(renderer)
        drivingMonitor.start()
        carContext.onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (!renderer.goBack()) carContext.finishCarApp()
            }
        })
    }

    override fun onResume(owner: LifecycleOwner) {
        drivingMonitor.retryIfNeeded()
    }

    override fun onDestroy(owner: LifecycleOwner) {
        voice.destroy()
        drivingMonitor.stop()
        PlaybackService.stop(carContext)
        CarModeActivity.stop()
        carContext.getCarService(AppManager::class.java).setSurfaceCallback(null)
        renderer.release()
    }

    override fun onGetTemplate(): Template {
        val actions = ActionStrip.Builder()
            .addAction(action(R.drawable.ic_search) { openSearch("") })
            .addAction(action(R.drawable.ic_back) {
                if (!renderer.goBack()) CarToast.makeText(carContext, "No hay página anterior", CarToast.LENGTH_SHORT).show()
            })
            .addAction(action(R.drawable.ic_home) { renderer.load(WebSetup.HOME_URL) })
            .addAction(action(R.drawable.ic_mic) { startVoice() })
            .build()

        // El botón PAN habilita los gestos de desplazamiento en coches con pantalla táctil
        val mapActions = ActionStrip.Builder()
            .addAction(action(R.drawable.ic_play_pause) { renderer.togglePlay() })
            .addAction(action(R.drawable.ic_stats) { renderer.toggleStats() })
            .addAction(Action.PAN)
            .build()

        return NavigationTemplate.Builder()
            .setActionStrip(actions)
            .setMapActionStrip(mapActions)
            .build()
    }

    private fun openSearch(current: String) {
        if (screenManager.top !== this) return
        screenManager.push(SearchScreen(carContext, current) { query -> renderer.load(WebSetup.searchUrl(query)) })
    }

    private fun startVoice() {
        renderer.pause()
        voice.listen(
            onReady = { CarToast.makeText(carContext, "🎤 Habla ahora…", CarToast.LENGTH_LONG).show() },
            onResult = { text ->
                CarToast.makeText(carContext, "Buscando \"$text\"", CarToast.LENGTH_SHORT).show()
                renderer.load(WebSetup.searchUrl(text))
            },
            onError = { msg -> CarToast.makeText(carContext, msg, CarToast.LENGTH_LONG).show() },
        )
    }

    private fun action(icon: Int, onClick: () -> Unit): Action =
        Action.Builder()
            .setIcon(CarIcon.Builder(IconCompat.createWithResource(carContext, icon)).build())
            .setOnClickListener(onClick)
            .build()
}
