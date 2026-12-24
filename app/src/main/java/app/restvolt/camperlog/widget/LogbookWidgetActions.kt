package app.restvolt.camperlog.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.updateAll
import app.restvolt.camperlog.CamperLogApp
import app.restvolt.camperlog.domain.DiagnosticsLogRepository
import app.restvolt.camperlog.domain.LogRepository
import app.restvolt.camperlog.domain.LogType
import app.restvolt.camperlog.domain.StationRepository
import app.restvolt.camperlog.domain.recordQuickLogEntry
import app.restvolt.camperlog.domain.undoQuickLogEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Trägt aus einer Widget-Zeile ein bzw. macht es rückgängig und merkt sich das Ergebnis als
 * [LogRowFeedback]; Fehler landen im Diagnoseprotokoll statt die Aktion abstürzen zu lassen.
 */
internal class LogbookWidgetActions(
    private val logs: LogRepository,
    private val stations: StationRepository,
    private val feedbackStore: LogbookWidgetFeedbackStore,
    private val diagnosticsLog: DiagnosticsLogRepository,
    private val now: () -> Instant = Instant::now,
    private val today: () -> LocalDate = LocalDate::now,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) {

    /**
     * Legt für [type] einen Eintrag von heute an und merkt ihn zum Rückgängigmachen vor.
     *
     * @param vehicleId das Fahrzeug der Zeile
     * @param type die Bordbuch-Art der Zeile
     */
    suspend fun record(vehicleId: Long, type: LogType) {
        val feedback = try {
            LogRowFeedback.Recorded(recordQuickLogEntry(logs, stations, vehicleId, type, today()).id, now())
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            diagnosticsLog.appendWidgetFailure(error)
            LogRowFeedback.RecordFailed(now())
        }
        feedbackStore.put(vehicleId, type, feedback, zone())
    }

    /**
     * Macht den zuletzt über die Zeile angelegten Eintrag rückgängig; ohne geltende Rückmeldung geschieht nichts.
     *
     * @param vehicleId das Fahrzeug der Zeile
     * @param type die Bordbuch-Art der Zeile
     */
    suspend fun undo(vehicleId: Long, type: LogType) {
        val current = feedbackStore.active(vehicleId, now(), zone())[type] ?: return
        val entryId = when (current) {
            is LogRowFeedback.Recorded -> current.entryId
            is LogRowFeedback.UndoFailed -> current.entryId
            is LogRowFeedback.RecordFailed -> {
                feedbackStore.clear(vehicleId, type)
                return
            }
        }
        try {
            logs.observeEntries(vehicleId, type).first().firstOrNull { it.id == entryId }
                ?.let { undoQuickLogEntry(logs, stations, it) }
            feedbackStore.clear(vehicleId, type)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            diagnosticsLog.appendWidgetFailure(error)
            feedbackStore.put(vehicleId, type, LogRowFeedback.UndoFailed(entryId, now()), zone())
        }
    }
}

internal val VehicleIdKey = ActionParameters.Key<Long>("vehicleId")
internal val LogTypeKey = ActionParameters.Key<String>("logType")

/** Aktion des Knopfes "Heute" einer Widget-Zeile. */
class RecordLogEntryCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) =
        runLogbookWidgetAction(context, parameters) { actions, vehicleId, type -> actions.record(vehicleId, type) }
}

/** Aktion des Knopfes "Rückgängig" einer Widget-Zeile. */
class UndoLogEntryCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) =
        runLogbookWidgetAction(context, parameters) { actions, vehicleId, type -> actions.undo(vehicleId, type) }
}

private suspend fun runLogbookWidgetAction(
    context: Context,
    parameters: ActionParameters,
    action: suspend (LogbookWidgetActions, Long, LogType) -> Unit,
) {
    val vehicleId = parameters[VehicleIdKey] ?: return
    val type = parameters[LogTypeKey]?.let { name -> LogType.entries.firstOrNull { it.name == name } } ?: return
    val app = context.applicationContext as CamperLogApp
    action(LogbookWidgetActions(app.logbook, app.stations, LogbookWidgetFeedbackStore.of(context), app.diagnosticsLog), vehicleId, type)
    try {
        LogbookWidget().updateAll(context)
        scheduleWidgetRefresh(context, LOG_ROW_FEEDBACK_WINDOW)
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        app.diagnosticsLog.appendWidgetFailure(error)
    }
}
