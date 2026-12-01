package com.lere.cartube

import android.content.Context

object Prefs {
    private const val FILE = "lere"
    private const val KEY_AUDIO_WHILE_DRIVING = "audio_while_driving"
    private const val KEY_SPEED_LIMIT = "speed_limit_kmh"

    /** Si es true, al circular se tapa la pantalla pero el audio sigue sonando. */
    fun audioWhileDriving(ctx: Context): Boolean =
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_AUDIO_WHILE_DRIVING, true)

    fun setAudioWhileDriving(ctx: Context, value: Boolean) {
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_AUDIO_WHILE_DRIVING, value).apply()
    }

    private const val KEY_QUALITY = "video_quality"
    /** 0 = automática (la elige YouTube y se respeta su menú). */
    val QUALITIES = intArrayOf(0, 240, 360, 480, 720, 1080)

    /** Calidad del vídeo en el coche (altura en píxeles, 0 = automática). */
    fun videoQuality(ctx: Context): Int =
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getInt(KEY_QUALITY + "_v2", 0)

    fun setVideoQuality(ctx: Context, value: Int) {
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putInt(KEY_QUALITY + "_v2", value).apply()
    }

    private const val KEY_STATS = "show_stats"

    fun showStats(ctx: Context): Boolean =
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_STATS, false)

    fun setShowStats(ctx: Context, value: Boolean) {
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(KEY_STATS, value).apply()
    }

    private const val KEY_CAR_MODE = "car_mode_screen"

    /** Pantalla negra en el móvil para mantener la fluidez en el coche. */
    fun carMode(ctx: Context): Boolean =
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_CAR_MODE, true)

    fun setCarMode(ctx: Context, value: Boolean) {
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(KEY_CAR_MODE, value).apply()
    }

    /** Velocidad (km/h) a partir de la cual se considera que el coche está en marcha. */
    fun speedLimitKmh(ctx: Context): Int =
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getInt(KEY_SPEED_LIMIT, 5)
}
