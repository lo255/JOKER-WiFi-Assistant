package com.joker.netgate.settings

import android.content.Context
import android.content.SharedPreferences
import com.joker.netgate.core.contracts.AppSettingsContract
import com.joker.netgate.core.model.AppLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Local-only settings store backed by private SharedPreferences.
 * Cloud backup is explicitly disabled in AndroidManifest and backup rules.
 *
 * Security default: [saveCredentialsConsent] defaults to false so passwords are
 * never saved unless the user explicitly consents.
 */
class AppSettingsStore(context: Context) : AppSettingsContract {

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE,
    )

    private val _language = MutableStateFlow(readLanguage())
    override val language: StateFlow<AppLanguage> = _language.asStateFlow()

    private val _autoNotifyOnPortal = MutableStateFlow(
        prefs.getBoolean(KEY_AUTO_NOTIFY, true),
    )
    override val autoNotifyOnPortal: StateFlow<Boolean> = _autoNotifyOnPortal.asStateFlow()

    private val _saveCredentialsConsent = MutableStateFlow(
        prefs.getBoolean(KEY_SAVE_CREDENTIALS_CONSENT, false),
    )
    override val saveCredentialsConsent: StateFlow<Boolean> = _saveCredentialsConsent.asStateFlow()

    override fun setLanguage(language: AppLanguage) {
        prefs.edit().putString(KEY_LANGUAGE, language.tag).apply()
        _language.value = language
    }

    override fun setAutoNotifyOnPortal(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_NOTIFY, enabled).apply()
        _autoNotifyOnPortal.value = enabled
    }

    override fun setSaveCredentialsConsent(consented: Boolean) {
        prefs.edit().putBoolean(KEY_SAVE_CREDENTIALS_CONSENT, consented).apply()
        _saveCredentialsConsent.value = consented
    }

    private fun readLanguage(): AppLanguage {
        val saved = prefs.getString(KEY_LANGUAGE, AppLanguage.ARABIC.tag)
        return AppLanguage.entries.firstOrNull { it.tag == saved } ?: AppLanguage.ARABIC
    }

    companion object {
        private const val PREFS_NAME = "joker_app_settings"
        private const val KEY_LANGUAGE = "app_language"
        private const val KEY_AUTO_NOTIFY = "auto_notify_portal"
        private const val KEY_SAVE_CREDENTIALS_CONSENT = "save_credentials_consent"
    }
}
