package app.restvolt.camperlog.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import app.restvolt.camperlog.R
import app.restvolt.camperlog.domain.ChecklistRepository
import app.restvolt.camperlog.domain.ChecklistTemplateRepository
import app.restvolt.camperlog.domain.DiagnosticsLogRepository
import app.restvolt.camperlog.domain.LogRepository
import app.restvolt.camperlog.domain.StationRepository
import app.restvolt.camperlog.domain.TourRepository
import app.restvolt.camperlog.domain.VehicleRepository
import app.restvolt.camperlog.tracking.TrackRecordingSettings
import app.restvolt.camperlog.ui.checklists.ChecklistShortcutSettings
import app.restvolt.camperlog.ui.theme.AccentColor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.time.Duration.Companion.milliseconds

private val UPDATE_DEBOUNCE = 500.milliseconds

private val widgets: List<GlanceAppWidget> = listOf(TourWidget(), LogbookWidget(), ChecklistWidget(), TrackWidget())

private suspend fun placedWidgets(context: Context): List<GlanceAppWidget> {
    val manager = GlanceAppWidgetManager(context)
    return widgets.filter { manager.getGlanceIds(it.javaClass).isNotEmpty() }
}

/**
 * Ob mindestens ein Widget der App platziert ist.
 *
 * @param context beliebiger Context der App
 * @return `true`, wenn mindestens eine Instanz irgendeines Widget-Typs existiert
 */
suspend fun hasWidgets(context: Context): Boolean = placedWidgets(context).isNotEmpty()

/**
 * Zeichnet alle platzierten Widgets der App neu; ohne Instanz geschieht nichts.
 *
 * @param context beliebiger Context der App
 * @return `true`, wenn mindestens eine Instanz neu gezeichnet wurde
 */
suspend fun updateWidgets(context: Context): Boolean {
    val placed = placedWidgets(context)
    placed.forEach { it.updateAll(context) }
    return placed.isNotEmpty()
}

/**
 * Hält die Widgets aktuell, solange diese Funktion läuft: nach Änderungen an Fahrzeug, Touren, den
 * Stationen der gezeigten Tour, dem Bordbuch, den Checklisten samt Vorlagen und Shortcut-Wahl, dem Stand der
 * Trackaufzeichnung oder der Akzentfarbe wird, gebündelt, neu gezeichnet. Fehler beim Lesen oder Zeichnen landen im Diagnoseprotokoll
 * und beenden die Beobachtung nicht.
 *
 * @param context beliebiger Context der App
 * @param vehicles liefert das aktuelle Fahrzeug
 * @param tours liefert die Touren
 * @param stations liefert die Stationen der gezeigten Tour
 * @param logs liefert die Bordbuch-Daten
 * @param checklists liefert die Checklisten
 * @param checklistTemplates liefert die Checklisten-Vorlagen
 * @param shortcutSettings liefert die Wahl der Shortcut-Vorlage
 * @param trackSettings liefert den gespeicherten Stand der Trackaufzeichnung
 * @param accentColors liefert die gewählte Akzentfarbe
 * @param diagnosticsLog nimmt aufgetretene Fehler auf
 */
@OptIn(FlowPreview::class)
suspend fun keepWidgetsUpToDate(
    context: Context,
    vehicles: VehicleRepository,
    tours: TourRepository,
    stations: StationRepository,
    logs: LogRepository,
    checklists: ChecklistRepository,
    checklistTemplates: ChecklistTemplateRepository,
    shortcutSettings: ChecklistShortcutSettings,
    trackSettings: TrackRecordingSettings,
    accentColors: Flow<AccentColor>,
    diagnosticsLog: DiagnosticsLogRepository,
) {
    val fallbackTitle = context.getString(R.string.detail_fallback_title)
    combine(
        observeTourWidgetState(vehicles, tours, stations, LocalDate::now, fallbackTitle),
        observeLogbookWidgetInputs(vehicles, logs),
        observeChecklistWidgetState(vehicles, tours, checklistTemplates, checklists, shortcutSettings, Instant::now, ZoneId::systemDefault),
        observeTrackWidgetState(vehicles, tours, trackSettings, System::currentTimeMillis, fallbackTitle),
        accentColors,
    ) { _, _, _, _, _ -> }
        .debounce(UPDATE_DEBOUNCE)
        .catch { diagnosticsLog.appendWidgetFailure(it) }
        .collect {
            try {
                if (updateWidgets(context)) WidgetMidnightScheduler(context).ensureScheduled()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                diagnosticsLog.appendWidgetFailure(error)
            }
        }
}
