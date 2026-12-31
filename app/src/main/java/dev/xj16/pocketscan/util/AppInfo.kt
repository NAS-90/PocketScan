package dev.xj16.pocketscan.util

import android.content.Context
import android.os.Build

/** Versionsangaben für den Info-Bereich in den Einstellungen. */
object AppInfo {
    /** Datum des Builds (wird bei jedem neuen Release hier angepasst). */
    const val RELEASE_DATE = "31.12.2026"
    const val AUTHOR = "NAS-90"
    const val REPO_URL = "https://github.com/NAS-90/PocketScan"
    const val RELEASES_URL = "$REPO_URL/releases/latest"

    data class Version(val name: String, val code: Long)

    fun version(context: Context): Version = try {
        @Suppress("DEPRECATION")
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else info.versionCode.toLong()
        Version(info.versionName ?: "?", code)
    } catch (_: Throwable) {
        Version("?", 0)
    }
}
