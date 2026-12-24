package app.restvolt.camperlog.widget

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** Merkt, dass das Checklisten-Widget zuletzt eine Aktion nicht speichern konnte, damit alle Instanzen und Neustarts den Hinweis zeigen. */
internal class ChecklistWidgetFeedbackStore(private val preferences: SharedPreferences) {

    /**
     * Ob ein Fehler noch angezeigt wird: höchstens [LOG_ROW_FEEDBACK_WINDOW] alt und vom selben Kalendertag.
     *
     * @param now der aktuelle Zeitpunkt
     * @param zone die Zeitzone des Geräts für den Tageswechsel
     * @return `true`, solange der Hinweis gilt
     */
    fun hasActiveFailure(now: Instant, zone: ZoneId): Boolean {
        val failedAt = preferences.getLong(KEY_FAILED_AT, NONE).takeIf { it != NONE }?.let(Instant::ofEpochMilli) ?: return false
        val age = Duration.between(failedAt, now)
        return !age.isNegative && age < LOG_ROW_FEEDBACK_WINDOW && failedAt.atZone(zone).toLocalDate() == now.atZone(zone).toLocalDate()
    }

    /**
     * Merkt einen Fehler.
     *
     * @param at Zeitpunkt des Fehlers
     */
    fun markFailed(at: Instant) {
        preferences.edit { putLong(KEY_FAILED_AT, at.toEpochMilli()) }
    }

    /** Verwirft den Hinweis, etwa nach einer gelungenen Aktion. */
    fun clear() {
        preferences.edit { remove(KEY_FAILED_AT) }
    }

    companion object {
        private const val FILE = "checklist_widget_feedback"
        private const val KEY_FAILED_AT = "failed_at"
        private const val NONE = -1L

        /** Der Speicher in den Einstellungen der App. */
        fun of(context: Context) = ChecklistWidgetFeedbackStore(context.getSharedPreferences(FILE, Context.MODE_PRIVATE))
    }
}
