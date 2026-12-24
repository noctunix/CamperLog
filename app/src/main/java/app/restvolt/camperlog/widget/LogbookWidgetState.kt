package app.restvolt.camperlog.widget

import android.content.res.Resources
import app.restvolt.camperlog.R
import app.restvolt.camperlog.domain.LogRecency
import app.restvolt.camperlog.domain.LogRepository
import app.restvolt.camperlog.domain.LogType
import app.restvolt.camperlog.domain.Vehicle
import app.restvolt.camperlog.domain.VehicleRepository
import app.restvolt.camperlog.domain.logRecency
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Eine Zeile des Bordbuch-Widgets: die Art, ihr jüngstes Datum und die Rückmeldung zur letzten Aktion. */
internal data class LogWidgetRow(val type: LogType, val lastDate: LocalDate?, val feedback: LogRowFeedback?)

/** Inhalt des Bordbuch-Widgets. */
internal sealed interface LogbookWidgetState {

    /** Die Zeilen des aktuellen Fahrzeugs [vehicleName]; [vehicleId] bestimmt, wohin "Heute" einträgt. */
    data class Shown(val vehicleId: Long, val vehicleName: String, val rows: List<LogWidgetRow>) : LogbookWidgetState

    /** Es gibt nichts zu zeigen, z. B. beim Demo-Fahrzeug. */
    data object Empty : LogbookWidgetState
}

/**
 * Berechnet den Widget-Inhalt: eine Zeile je Bordbuch-Art in der Reihenfolge des Bordbuch-Reiters.
 * Das Demo-Fahrzeug zeigt nie Zeilen.
 *
 * @param vehicle das aktuelle Fahrzeug
 * @param latest je Art das jüngste Datum des Fahrzeugs
 * @param feedback je Art die geltende Rückmeldung zur letzten Aktion
 * @param fallbackName Name für ein Fahrzeug ohne Namen
 * @return der Zustand zum Rendern
 */
internal fun logbookWidgetState(
    vehicle: Vehicle,
    latest: Map<LogType, LocalDate>,
    feedback: Map<LogType, LogRowFeedback>,
    fallbackName: String,
): LogbookWidgetState {
    if (vehicle.isDemo) return LogbookWidgetState.Empty
    val rows = LogType.entries.map { LogWidgetRow(it, latest[it], feedback[it]) }
    return LogbookWidgetState.Shown(vehicle.id, vehicle.name.ifBlank { fallbackName }, rows)
}

/**
 * Liest den Widget-Inhalt des aktuellen Fahrzeugs einmalig.
 *
 * @param vehicles liefert das aktuelle Fahrzeug
 * @param logs liefert die jüngsten Bordbuch-Daten
 * @param feedbackStore liefert die geltenden Rückmeldungen
 * @param now der aktuelle Zeitpunkt
 * @param zone die Zeitzone des Geräts
 * @param fallbackName Name für ein Fahrzeug ohne Namen
 * @return der Zustand zum Rendern
 */
internal suspend fun loadLogbookWidgetState(
    vehicles: VehicleRepository,
    logs: LogRepository,
    feedbackStore: LogbookWidgetFeedbackStore,
    now: Instant,
    zone: ZoneId,
    fallbackName: String,
): LogbookWidgetState {
    val vehicle = vehicles.observeCurrentVehicle().first()
    if (vehicle.isDemo) return LogbookWidgetState.Empty
    val latest = logs.observeLatest(vehicle.id).first()
    return logbookWidgetState(vehicle, latest, feedbackStore.active(vehicle.id, now, zone), fallbackName)
}

/**
 * Beobachtet, was das Bordbuch-Widget zeigt: ein neuer Wert entsteht, wenn sich das aktuelle Fahrzeug
 * oder dessen jüngste Bordbuch-Daten ändern, auch durch die App.
 *
 * @param vehicles liefert das aktuelle Fahrzeug
 * @param logs liefert die jüngsten Bordbuch-Daten
 * @return Fahrzeug und je Art das jüngste Datum
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun observeLogbookWidgetInputs(vehicles: VehicleRepository, logs: LogRepository): Flow<Pair<Vehicle, Map<LogType, LocalDate>>> =
    vehicles.observeCurrentVehicle().flatMapLatest { vehicle -> logs.observeLatest(vehicle.id).map { vehicle to it } }

/**
 * Text der "zuletzt"-Zeile einer Bordbuch-Art.
 *
 * @param resources liefert Texte und Pluralformen
 * @param lastDate das jüngste Datum der Art, oder `null`, wenn sie noch nie erfasst wurde
 * @param today das heutige Datum
 * @return z. B. "Zuletzt: gestern"
 */
internal fun lastRecordedText(resources: Resources, lastDate: LocalDate?, today: LocalDate): String =
    when (val recency = lastDate?.let { logRecency(it, today) }) {
        null -> resources.getString(R.string.widget_logbook_never)
        LogRecency.Today -> resources.getString(R.string.widget_logbook_last_today)
        LogRecency.Yesterday -> resources.getString(R.string.widget_logbook_last_yesterday)
        is LogRecency.DaysAgo -> resources.getQuantityString(R.plurals.widget_logbook_last_days_ago, recency.days, recency.days)
    }
