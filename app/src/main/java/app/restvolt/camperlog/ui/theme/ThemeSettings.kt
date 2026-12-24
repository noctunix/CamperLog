package app.restvolt.camperlog.ui.theme

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

enum class ThemeMode {
    SYSTEM, LIGHT, DARK;

    fun isDark(systemDark: Boolean): Boolean = when (this) {
        SYSTEM -> systemDark
        LIGHT -> false
        DARK -> true
    }
}

/** Persist only appearance; tours and currency settings remain in Room. */
class ThemeSettings(context: Context) {
    private val preferences = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)

    var mode: ThemeMode
        get() = ThemeMode.entries.firstOrNull { it.name == preferences.getString("theme_mode", null) } ?: ThemeMode.SYSTEM
        set(value) {
            preferences.edit { putString("theme_mode", value.name) }
        }

    /** Default [AccentColor.AZURE], damit bestehende Installationen optisch unverändert bleiben. */
    var accentColor: AccentColor
        get() = AccentColor.entries.firstOrNull { it.name == preferences.getString("accent_color", null) } ?: AccentColor.AZURE
        set(value) {
            preferences.edit { putString("accent_color", value.name) }
        }

    /** Die gewählte Akzentfarbe, sofort beim Abonnieren und bei jeder Änderung danach. */
    fun observeAccentColor(): Flow<AccentColor> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> trySend(accentColor) }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        trySend(accentColor)
        awaitClose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()
}
