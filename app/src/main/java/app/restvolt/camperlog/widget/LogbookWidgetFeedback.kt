package app.restvolt.camperlog.widget

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import app.restvolt.camperlog.domain.LogType
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** Wie lange eine Zeile nach dem Eintragen den Rückgängig-Knopf bzw. eine Fehlermeldung zeigt. */
internal val LOG_ROW_FEEDBACK_WINDOW: Duration = Duration.ofMinutes(10)

/** Rückmeldung zur letzten Aktion einer Widget-Zeile; sie gilt nur kurz und nur bis zum Ende des Tages. */
internal sealed interface LogRowFeedback {
    val at: Instant

    /** Der Eintrag [entryId] wurde angelegt und lässt sich noch rückgängig machen. */
    data class Recorded(val entryId: Long, override val at: Instant) : LogRowFeedback

    /** Das Anlegen ist fehlgeschlagen. */
    data class RecordFailed(override val at: Instant) : LogRowFeedback

    /** Das Rückgängigmachen des Eintrags [entryId] ist fehlgeschlagen. */
    data class UndoFailed(val entryId: Long, override val at: Instant) : LogRowFeedback
}

/**
 * Ob die Rückmeldung noch angezeigt wird: höchstens [LOG_ROW_FEEDBACK_WINDOW] alt und vom selben Kalendertag.
 *
 * @param now der aktuelle Zeitpunkt
 * @param zone die Zeitzone des Geräts für den Tageswechsel
 * @return `true`, solange die Rückmeldung gilt
 */
internal fun LogRowFeedback.isActive(now: Instant, zone: ZoneId): Boolean {
    val age = Duration.between(at, now)
    return !age.isNegative && age < LOG_ROW_FEEDBACK_WINDOW &&
        at.atZone(zone).toLocalDate() == now.atZone(zone).toLocalDate()
}

/** Merkt sich die [LogRowFeedback]s je Fahrzeug und Bordbuch-Art, damit alle Widget-Instanzen und Neustarts dasselbe zeigen. */
internal class LogbookWidgetFeedbackStore(private val preferences: SharedPreferences) {

    /**
     * Liefert die noch geltenden Rückmeldungen eines Fahrzeugs.
     *
     * @param vehicleId das Fahrzeug der Zeilen
     * @param now der aktuelle Zeitpunkt
     * @param zone die Zeitzone des Geräts
     * @return je [LogType] die geltende Rückmeldung; abgelaufene und unlesbare fehlen
     */
    fun active(vehicleId: Long, now: Instant, zone: ZoneId): Map<LogType, LogRowFeedback> =
        LogType.entries.mapNotNull { type ->
            readFeedback(vehicleId, type)?.takeIf { it.isActive(now, zone) }?.let { type to it }
        }.toMap()

    /**
     * Merkt sich [feedback] für die Zeile und räumt dabei abgelaufene Rückmeldungen aller Fahrzeuge auf.
     *
     * @param vehicleId das Fahrzeug der Zeile
     * @param type die Bordbuch-Art der Zeile
     * @param feedback die zu merkende Rückmeldung
     * @param zone die Zeitzone des Geräts
     */
    fun put(vehicleId: Long, type: LogType, feedback: LogRowFeedback, zone: ZoneId) {
        val expired = preferences.all.filter { (_, value) ->
            val stored = (value as? String)?.let(::decode)
            stored == null || !stored.isActive(feedback.at, zone)
        }.keys
        preferences.edit {
            expired.forEach(::remove)
            putString(key(vehicleId, type), encode(feedback))
        }
    }

    /**
     * Entfernt die Rückmeldung einer Zeile.
     *
     * @param vehicleId das Fahrzeug der Zeile
     * @param type die Bordbuch-Art der Zeile
     */
    fun clear(vehicleId: Long, type: LogType) {
        preferences.edit { remove(key(vehicleId, type)) }
    }

    private fun readFeedback(vehicleId: Long, type: LogType): LogRowFeedback? =
        preferences.getString(key(vehicleId, type), null)?.let(::decode)

    companion object {
        private const val FILE = "logbook_widget_feedback"

        /** Der Speicher in den Einstellungen der App. */
        fun of(context: Context) = LogbookWidgetFeedbackStore(context.getSharedPreferences(FILE, Context.MODE_PRIVATE))

        private fun key(vehicleId: Long, type: LogType) = "$vehicleId:${type.name}"

        private fun encode(feedback: LogRowFeedback): String = when (feedback) {
            is LogRowFeedback.Recorded -> "R|${feedback.entryId}|${feedback.at.toEpochMilli()}"
            is LogRowFeedback.RecordFailed -> "F|0|${feedback.at.toEpochMilli()}"
            is LogRowFeedback.UndoFailed -> "U|${feedback.entryId}|${feedback.at.toEpochMilli()}"
        }

        private fun decode(text: String): LogRowFeedback? {
            val parts = text.split('|')
            if (parts.size != 3) return null
            val entryId = parts[1].toLongOrNull() ?: return null
            val at = parts[2].toLongOrNull()?.let(Instant::ofEpochMilli) ?: return null
            return when (parts[0]) {
                "R" -> LogRowFeedback.Recorded(entryId, at)
                "F" -> LogRowFeedback.RecordFailed(at)
                "U" -> LogRowFeedback.UndoFailed(entryId, at)
                else -> null
            }
        }
    }
}
