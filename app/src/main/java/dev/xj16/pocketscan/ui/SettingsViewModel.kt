package dev.xj16.pocketscan.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import dev.xj16.pocketscan.data.BewirtungsSettings
import dev.xj16.pocketscan.ui.theme.AppTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import dev.xj16.pocketscan.ui.i18n.AppLanguage

data class SettingsUiState(
    val hostName: String = "",
    val signaturePath: String? = null,
    val selectedTheme: AppTheme? = null,
    val language: AppLanguage = AppLanguage.systemDefault(),
)

/**
 * Backs the one-time "Bewirtungsbeleg" master data screen: the host's name
 * and signature image, persisted via [BewirtungsSettings].
 */
class SettingsViewModel(private val appContext: Context) : ViewModel() {

    private val _state = MutableStateFlow(
        SettingsUiState(
            hostName = BewirtungsSettings.getHostName(appContext),
            signaturePath = BewirtungsSettings.getSignaturePath(appContext),
            selectedTheme = BewirtungsSettings.getAppThemeName(appContext)
                ?.let { name -> runCatching { AppTheme.valueOf(name) }.getOrNull() },
            language = AppLanguage.fromCode(BewirtungsSettings.getLanguageCode(appContext))
                ?: AppLanguage.systemDefault(),
        ),
    )
    val state: StateFlow<SettingsUiState> = _state.asStateFlow()

    fun onThemeSelected(theme: AppTheme) {
        BewirtungsSettings.setAppThemeName(appContext, theme.name)
        _state.value = _state.value.copy(selectedTheme = theme)
    }

    fun onLanguageSelected(language: AppLanguage) {
        BewirtungsSettings.setLanguageCode(appContext, language.code)
        _state.value = _state.value.copy(language = language)
    }

    fun onNameChanged(name: String) {
        BewirtungsSettings.setHostName(appContext, name)
        _state.value = _state.value.copy(hostName = name)
    }

    fun onSignaturePicked(bitmap: Bitmap) {
        val path = BewirtungsSettings.saveSignature(appContext, bitmap)
        _state.value = _state.value.copy(signaturePath = path)
    }

    class Factory(private val appContext: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            SettingsViewModel(appContext) as T
    }
}