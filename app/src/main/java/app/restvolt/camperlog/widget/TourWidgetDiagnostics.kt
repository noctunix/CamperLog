package app.restvolt.camperlog.widget

import app.restvolt.camperlog.domain.DiagnosticsLogEntry
import app.restvolt.camperlog.domain.DiagnosticsLogRepository
import app.restvolt.camperlog.domain.DiagnosticsLogSource
import java.time.Instant

private const val TAG = "TourWidget"

/**
 * Schreibt den Fehler [error] eines Widget-Vorgangs als nicht fatalen Eintrag ins Diagnoseprotokoll.
 *
 * @param error der aufgetretene Fehler
 */
internal suspend fun DiagnosticsLogRepository.appendWidgetFailure(error: Throwable) {
    append(
        DiagnosticsLogEntry.capture(
            timestamp = Instant.now(),
            source = DiagnosticsLogSource.WIDGET,
            fatal = false,
            tag = TAG,
            rawMessage = error.message ?: error.toString(),
            rawStack = error.stackTraceToString(),
        ),
    )
}
