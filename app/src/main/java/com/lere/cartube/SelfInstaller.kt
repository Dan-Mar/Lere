package com.lere.cartube

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File

/**
 * Reinstala la propia app pidiendo al instalador del sistema que la registre como
 * instalada desde Play Store. Android Auto oculta las apps que no vienen de Play Store,
 * y así evitamos necesitar un PC con adb. (Mismo truco que usa Fermata Auto.)
 */
object SelfInstaller {
    private const val PLAY_STORE = "com.android.vending"

    fun installerName(ctx: Context): String = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            ctx.packageManager.getInstallSourceInfo(ctx.packageName).installingPackageName
        } else {
            @Suppress("DEPRECATION")
            ctx.packageManager.getInstallerPackageName(ctx.packageName)
        }
    }.getOrNull() ?: "desconocido"

    fun looksLikePlayStore(ctx: Context) = installerName(ctx) == PLAY_STORE

    fun reinstall(activity: Activity) {
        val pm = activity.packageManager
        if (!pm.canRequestPackageInstalls()) {
            Toast.makeText(activity, "Permite a Lere instalar apps y vuelve a pulsar el botón", Toast.LENGTH_LONG).show()
            activity.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + activity.packageName))
            )
            return
        }
        // Copiamos nuestro propio APK a la caché para poder pasárselo al instalador
        val dir = File(activity.cacheDir, "apk").apply { mkdirs() }
        val apk = File(dir, "lere.apk")
        File(activity.applicationInfo.sourceDir).copyTo(apk, overwrite = true)
        val uri = FileProvider.getUriForFile(activity, activity.packageName + ".files", apk)

        @Suppress("DEPRECATION")
        val intent = Intent(Intent.ACTION_INSTALL_PACKAGE).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
            putExtra(Intent.EXTRA_INSTALLER_PACKAGE_NAME, PLAY_STORE)
        }
        activity.startActivity(intent)
    }
}
