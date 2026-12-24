package app.restvolt.camperlog.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import app.restvolt.camperlog.R
import app.restvolt.camperlog.domain.DiagnosticsLogRepository
import app.restvolt.camperlog.domain.StationRepository
import app.restvolt.camperlog.domain.TourRepository
import app.restvolt.camperlog.domain.VehicleRepository
import app.restvolt.camperlog.ui.theme.AccentColor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import java.time.LocalDate
import kotlin.time.Duration.Companion.milliseconds

private val UPDATE_DEBOUNCE = 500.milliseconds

/**
 * Ob mindestens ein Widget "Aktuelle Tour" platziert ist.
 *
 * @param context beliebiger Context der App
 * @return `true`, wenn mindestens eine Instanz existiert
 */
suspend fun hasTourWidgets(context: Context): Boolean =
    GlanceAppWidgetManager(context).getGlanceIds(TourWidget::class.java).isNotEmpty()

/**
 * Zeichnet alle platzierten Widgets "Aktuelle Tour" neu; ohne Instanz geschieht nichts.
 *
 * @param context beliebiger Context der App
 * @return `true`, wenn mindestens eine Instanz neu gezeichnet wurde
 */
suspend fun updateTourWidgets(context: Context): Boolean {
    if (!hasTourWidgets(context)) return false
    TourWidget().updateAll(context)
    return true
}

/**
 * Hält die Widgets aktuell, solange diese Funktion läuft: nach Änderungen an Fahrzeug, Touren, den
 * Stationen der gezeigten Tour oder der Akzentfarbe wird, gebündelt, neu gezeichnet. Fehler beim
 * Lesen oder Zeichnen landen im Diagnoseprotokoll und beenden die Beobachtung nicht.
 *
 * @param context beliebiger Context der App
 * @param vehicles liefert das aktuelle Fahrzeug
 * @param tours liefert die Touren
 * @param stations liefert die Stationen der gezeigten Tour
 * @param accentColors liefert die gewählte Akzentfarbe
 * @param diagnosticsLog nimmt aufgetretene Fehler auf
 */
@OptIn(FlowPreview::class)
suspend fun keepTourWidgetsUpToDate(
    context: Context,
    vehicles: VehicleRepository,
    tours: TourRepository,
    stations: StationRepository,
    accentColors: Flow<AccentColor>,
    diagnosticsLog: DiagnosticsLogRepository,
) {
    val fallbackTitle = context.getString(R.string.detail_fallback_title)
    combine(observeTourWidgetState(vehicles, tours, stations, LocalDate::now, fallbackTitle), accentColors) { _, _ -> }
        .debounce(UPDATE_DEBOUNCE)
        .catch { diagnosticsLog.appendWidgetFailure(it) }
        .collect {
            try {
                if (updateTourWidgets(context)) TourWidgetMidnightScheduler(context).ensureScheduled()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                diagnosticsLog.appendWidgetFailure(error)
            }
        }
}
