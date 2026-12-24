package app.restvolt.camperlog.widget

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import java.time.Duration
import java.time.Instant

/** Wie lange das Widget nach einer nicht zugestellten Aktion die Fehlermeldung zeigt. */
internal val TRACK_WIDGET_FAILURE_WINDOW: Duration = Duration.ofMinutes(2)

/** Merkt sich, wann eine Aktion des Widgets zuletzt nicht beim Aufzeichnungsdienst ankam. */
internal class TrackWidgetFeedbackStore(private val preferences: SharedPreferences) {

    /**
     * Ob die letzte Aktion zuletzt höchstens [TRACK_WIDGET_FAILURE_WINDOW] vor [now] fehlschlug.
     *
     * @param now der aktuelle Zeitpunkt
     * @return `true`, solange die Fehlermeldung gilt
     */
    fun isFailed(now: Instant): Boolean {
        if (!preferences.contains(KEY_FAILED_AT)) return false
        val age = Duration.between(Instant.ofEpochMilli(preferences.getLong(KEY_FAILED_AT, 0)), now)
        return !age.isNegative && age < TRACK_WIDGET_FAILURE_WINDOW
    }

    /**
     * Merkt einen Fehlschlag.
     *
     * @param at Zeitpunkt des Fehlschlags
     */
    fun markFailed(at: Instant) {
        preferences.edit { putLong(KEY_FAILED_AT, at.toEpochMilli()) }
    }

    /** Verwirft die Fehlermeldung. */
    fun clear() {
        preferences.edit { remove(KEY_FAILED_AT) }
    }

    companion object {
        private const val FILE = "track_widget_feedback"
        private const val KEY_FAILED_AT = "failed_at"

        /** Der Speicher in den Einstellungen der App. */
        fun of(context: Context) = TrackWidgetFeedbackStore(context.getSharedPreferences(FILE, Context.MODE_PRIVATE))
    }
}
