package app.restvolt.camperlog.widget

import android.content.res.Resources
import app.restvolt.camperlog.R
import app.restvolt.camperlog.domain.formatTimeOfDay
import java.util.Locale

/** Textzeilen des Widgets: [primary] sagt, was gerade ist; [secondary] ergänzt sie, wo Platz ist. */
internal data class TrackWidgetLines(val primary: String, val secondary: String?)

/**
 * Formatiert die Textzeilen in der Sprache und Uhrzeitschreibweise des Geräts.
 *
 * @param resources liefert die Texte
 * @param locale Gebietsschema für die Uhrzeit
 * @param state der anzuzeigende Zustand
 * @return die Zeilen; [TrackWidgetLines.secondary] fehlt ohne laufende Tour
 */
internal fun trackWidgetLines(resources: Resources, locale: Locale, state: TrackWidgetState): TrackWidgetLines = when (state) {
    TrackWidgetState.NoTour -> TrackWidgetLines(resources.getString(R.string.widget_track_no_tour), null)
    is TrackWidgetState.Idle -> TrackWidgetLines(state.title, resources.getString(R.string.widget_track_idle))
    is TrackWidgetState.Recording -> TrackWidgetLines(
        primary = state.sinceMillis
            ?.let { resources.getString(R.string.widget_track_recording_since, formatTimeOfDay(it, locale)) }
            ?: resources.getString(R.string.widget_track_recording),
        secondary = state.title,
    )
    is TrackWidgetState.Paused -> TrackWidgetLines(
        primary = state.resumeAtMillis
            ?.let { resources.getString(R.string.widget_track_paused_until, formatTimeOfDay(it, locale)) }
            ?: resources.getString(R.string.widget_track_paused),
        secondary = state.title,
    )
}
