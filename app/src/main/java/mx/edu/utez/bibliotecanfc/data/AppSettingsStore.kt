package mx.edu.utez.bibliotecanfc.data

import android.content.Context

/** Preferencias del dispositivo: no se sincronizan con el servidor ni se guardan en Room. */
class AppSettingsStore(context: Context) {
    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun isDarkThemeEnabled(): Boolean = preferences.getBoolean(KEY_DARK_THEME, false)

    fun setDarkThemeEnabled(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_DARK_THEME, enabled).apply()
    }

    fun areLoanNotificationsEnabled(): Boolean = preferences.getBoolean(KEY_LOAN_NOTIFICATIONS, false)

    fun setLoanNotificationsEnabled(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_LOAN_NOTIFICATIONS, enabled).apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "libronfc_preferences"
        const val KEY_DARK_THEME = "dark_theme_enabled"
        const val KEY_LOAN_NOTIFICATIONS = "loan_notifications_enabled"
    }
}
