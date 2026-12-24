package app.restvolt.camperlog.widget

import android.content.res.Resources
import app.restvolt.camperlog.R
import app.restvolt.camperlog.domain.formatAmounts
import app.restvolt.camperlog.domain.formatPeriod
import java.util.Locale

/** Textzeilen unter dem Titel: [status] (Reisetag oder Zeitraum) und optional die Kennzahlen [figures]. */
internal data class TourWidgetLines(val status: String, val figures: String?)

/**
 * Formatiert die Textzeilen einer gezeigten Tour in der Sprache und Zahlenschreibweise des Geräts.
 *
 * @param resources liefert Texte und Pluralformen
 * @param locale Gebietsschema für Datum und Beträge
 * @param state die gezeigte Tour
 * @param withNights ob die Übernachtungen an die Statuszeile angehängt werden
 * @return Statuszeile und Kennzahlenzeile; Letztere fehlt ohne Kosten und Strecke
 */
internal fun tourWidgetLines(resources: Resources, locale: Locale, state: TourWidgetState.Shown, withNights: Boolean): TourWidgetLines {
    val base = when (state) {
        is TourWidgetState.Running -> resources.getString(R.string.tour_running_day, state.day)
        is TourWidgetState.Finished -> formatPeriod(state.startDate, state.endDate, locale)
    }
    val nights = state.nights.takeIf { withNights && it > 0 }
        ?.let { resources.getQuantityString(R.plurals.share_overnight_stays, it, it) }
    val costs = state.costs.takeIf { it.isNotEmpty() }
        ?.let { resources.getString(R.string.tours_card_total_cost, formatAmounts(it, locale)) }
    val distance = state.distanceKm?.let { resources.getString(R.string.distance_km, it) }
    return TourWidgetLines(
        status = listOfNotNull(base, nights).joinToString(" · "),
        figures = listOfNotNull(costs, distance).joinToString(" · ").ifEmpty { null },
    )
}
