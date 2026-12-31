package dev.xj16.pocketscan.data

import android.content.Context
import android.graphics.Bitmap
import java.io.File
import java.io.FileOutputStream

/**
 * Stores the one-time "Bewirtungsbeleg" master data: the host's own name and
 * a saved signature image. There's only ever one of each, so this is a thin
 * wrapper over SharedPreferences plus a single signature file in internal
 * storage — no database table needed for a single row.
 */
object BewirtungsSettings {

    private const val PREFS_NAME = "bewirtungsbeleg_settings"
    private const val KEY_HOST_NAME = "host_name"
    private const val SIGNATURE_FILE_NAME = "signature.png"

    fun getHostName(context: Context): String =
        prefs(context).getString(KEY_HOST_NAME, "") ?: ""

    fun setHostName(context: Context, name: String) {
        prefs(context).edit().putString(KEY_HOST_NAME, name).apply()
    }

    private fun signatureFile(context: Context): File =
        File(context.filesDir, SIGNATURE_FILE_NAME)

    /** Path to the saved signature image, or null if none has been set yet. */
    fun getSignaturePath(context: Context): String? {
        val file = signatureFile(context)
        return if (file.exists()) file.absolutePath else null
    }

    /** Persists [bitmap] as the signature, overwriting any previous one. */
    fun saveSignature(context: Context, bitmap: Bitmap): String {
        val file = signatureFile(context)
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        return file.absolutePath
    }

    /** True once both name and signature are set — everything Phase D needs. */
    fun isComplete(context: Context): Boolean =
        getHostName(context).isNotBlank() && getSignaturePath(context) != null

    private const val KEY_APP_THEME = "app_theme"

    /** The chosen [dev.xj16.pocketscan.ui.theme.AppTheme]'s name, or null for the default look. */
    fun getAppThemeName(context: Context): String? =
        prefs(context).getString(KEY_APP_THEME, null)

    fun setAppThemeName(context: Context, name: String?) {
        prefs(context).edit().putString(KEY_APP_THEME, name).apply()
    }

    private const val KEY_LANGUAGE = "app_language"

    /** Gewählte Oberflächensprache ("de" / "en"), oder null = Handysprache. */
    fun getLanguageCode(context: Context): String? =
        prefs(context).getString(KEY_LANGUAGE, null)

    fun setLanguageCode(context: Context, code: String?) {
        prefs(context).edit().putString(KEY_LANGUAGE, code).apply()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}