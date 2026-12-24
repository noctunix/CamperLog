package app.restvolt.camperlog.ui.tours

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Anzeigbares Feld der Kennzahlenzeile einer Tourkarte; die Reihenfolge der Konstanten ist die Anzeigereihenfolge. */
enum class TourCardMetric { TRAVEL_DAYS, STATIONS, VEHICLE, NIGHTS, DISTANCE, TOTAL_COST, COST_PER_NIGHT, COUNTRIES, TOUR_TYPE }

/** Felder der Kennzahlenzeile, solange der Nutzer nichts anderes wählt; das Fahrzeug erscheint nur in der Ansicht aller Fahrzeuge. */
val DEFAULT_TOUR_CARD_METRICS: List<TourCardMetric> =
    listOf(TourCardMetric.TRAVEL_DAYS, TourCardMetric.STATIONS, TourCardMetric.VEHICLE)

/** Höchstzahl gleichzeitig angezeigter Felder der Kennzahlenzeile. */
const val MAX_TOUR_CARD_METRICS = 4

/** Merkt, welche Felder die Kennzahlenzeile einer Tourkarte zeigt. */
class TourCardSettings(context: Context) {
    private val preferences = context.getSharedPreferences("tour_card", Context.MODE_PRIVATE)

    private val state = MutableStateFlow(read())

    /** Aktive Felder in Anzeigereihenfolge (1 bis [MAX_TOUR_CARD_METRICS]); Änderungen über [setEnabled] werden sofort sichtbar. */
    val values: StateFlow<List<TourCardMetric>> = state.asStateFlow()

    /**
     * Schaltet [metric] ein oder aus. Ein fünftes Feld und das Abschalten des letzten Felds werden ignoriert.
     *
     * @param metric das Feld
     * @param enabled ob es in der Kennzahlenzeile erscheinen soll
     */
    fun setEnabled(metric: TourCardMetric, enabled: Boolean) {
        val current = state.value
        val next = if (enabled) current + metric else current - metric
        if (next.size !in 1..MAX_TOUR_CARD_METRICS) return
        val ordered = next.distinct().sortedBy(TourCardMetric::ordinal)
        preferences.edit { putString(KEY_METRICS, ordered.joinToString(SEPARATOR, transform = TourCardMetric::name)) }
        state.value = ordered
    }

    private fun read(): List<TourCardMetric> {
        val stored = preferences.getString(KEY_METRICS, null).orEmpty()
        val metrics = stored.split(SEPARATOR)
            .mapNotNull { name -> TourCardMetric.entries.firstOrNull { it.name == name } }
            .distinct()
            .sortedBy(TourCardMetric::ordinal)
            .take(MAX_TOUR_CARD_METRICS)
        return metrics.ifEmpty { DEFAULT_TOUR_CARD_METRICS }
    }

    private companion object {
        const val KEY_METRICS = "metrics"
        const val SEPARATOR = ","
    }
}
