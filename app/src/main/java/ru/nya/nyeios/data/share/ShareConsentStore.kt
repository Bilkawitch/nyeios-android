package ru.nya.nyeios.data.share

import android.content.Context

/** Локальный opt-in для экрана «Обмен по QR»; на сервер ничего не передаётся. */
class ShareConsentStore private constructor(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isAccepted(): Boolean = prefs.getBoolean(KEY_CONSENT_V1, false)

    fun setAccepted(accepted: Boolean) {
        prefs.edit().putBoolean(KEY_CONSENT_V1, accepted).apply()
    }

    companion object {
        private const val PREFS_NAME = "nyeios_share_prefs"
        private const val KEY_CONSENT_V1 = "consent_v1"

        @Volatile
        private var instance: ShareConsentStore? = null

        fun getInstance(context: Context): ShareConsentStore =
            instance ?: synchronized(this) {
                instance ?: ShareConsentStore(context).also { instance = it }
            }
    }
}
