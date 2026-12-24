package app.restvolt.camperlog.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.updateAll
import app.restvolt.camperlog.CamperLogApp
import app.restvolt.camperlog.domain.DiagnosticsLogRepository
import app.restvolt.camperlog.tracking.TrackRecordingService
import kotlinx.coroutines.CancellationException
import java.time.Instant

/**
 * Pausiert bzw. beendet die Aufzeichnung aus dem Widget. Beides startet keinen Dienst und ist deshalb auch
 * aus dem Hintergrund erlaubt; erreicht die Aktion den Dienst nicht, landet das im Diagnoseprotokoll und
 * das Widget zeigt kurz eine Fehlermeldung ([TrackWidgetFeedbackStore]).
 *
 * @param pause pausiert die Aufzeichnung; liefert, ob die Aktion beim Dienst ankam
 * @param stop beendet die Aufzeichnung; liefert, ob die Aktion beim Dienst ankam
 * @param feedbackStore merkt sich einen Fehlschlag für die Anzeige
 * @param diagnosticsLog nimmt aufgetretene Fehler auf
 * @param now liefert den aktuellen Zeitpunkt
 */
internal class TrackWidgetActions(
    private val pause: () -> Boolean,
    private val stop: () -> Boolean,
    private val feedbackStore: TrackWidgetFeedbackStore,
    private val diagnosticsLog: DiagnosticsLogRepository,
    private val now: () -> Instant = Instant::now,
) {

    /**
     * Pausiert die Aufzeichnung.
     *
     * @return `true`, wenn die Aktion beim Dienst ankam
     */
    suspend fun pause(): Boolean = run(pause)

    /**
     * Beendet die Aufzeichnung.
     *
     * @return `true`, wenn die Aktion beim Dienst ankam
     */
    suspend fun stop(): Boolean = run(stop)

    private suspend fun run(action: () -> Boolean): Boolean {
        val failure = try {
            if (action()) null else IllegalStateException("Track recording action not delivered to the service")
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            error
        }
        if (failure == null) {
            feedbackStore.clear()
            return true
        }
        diagnosticsLog.appendWidgetFailure(failure)
        feedbackStore.markFailed(now())
        return false
    }
}

/** Aktion des Knopfes "Pause" im Widget. */
class PauseTrackRecordingCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) =
        runTrackWidgetAction(context) { it.pause() }
}

/** Aktion des Knopfes "Stop" im Widget. */
class StopTrackRecordingCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) =
        runTrackWidgetAction(context) { it.stop() }
}

private suspend fun runTrackWidgetAction(context: Context, action: suspend (TrackWidgetActions) -> Boolean) {
    val app = context.applicationContext as CamperLogApp
    val actions = TrackWidgetActions(
        pause = { TrackRecordingService.pause(context) },
        stop = { TrackRecordingService.stop(context) },
        feedbackStore = TrackWidgetFeedbackStore.of(context),
        diagnosticsLog = app.diagnosticsLog,
    )
    val delivered = action(actions)
    try {
        TrackWidget().updateAll(context)
        if (!delivered) scheduleWidgetRefresh(context, TRACK_WIDGET_FAILURE_WINDOW)
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        app.diagnosticsLog.appendWidgetFailure(error)
    }
}
