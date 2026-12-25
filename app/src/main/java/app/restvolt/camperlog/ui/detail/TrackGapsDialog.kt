package app.restvolt.camperlog.ui.detail

import android.content.res.Resources
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.restvolt.camperlog.R
import app.restvolt.camperlog.domain.TRACK_MAX_ACCURACY_M
import app.restvolt.camperlog.domain.TrackGap
import app.restvolt.camperlog.ui.currentLocale
import app.restvolt.camperlog.ui.openBatteryOptimizationSettings
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/**
 * Erklärt die wahrscheinlichen Ursachen von Lücken im Track und listet sie auf; bietet den Sprung zur
 * Akkuoptimierung und, bei eingeschaltetem Diagnose-Protokoll, den Hinweis auf verworfene Positionen.
 *
 * @param gaps die Lücken, aufsteigend nach Beginn
 * @param diagnosticsLogEnabled ob das Diagnose-Protokoll eingeschaltet ist
 * @param onDismiss wird beim Schließen aufgerufen
 */
@Composable
internal fun TrackGapsDialog(gaps: List<TrackGap>, diagnosticsLogEnabled: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val locale = currentLocale()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.tour_track_gaps_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.tour_track_gaps_intro), style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.tour_track_gaps_cause_fix, TRACK_MAX_ACCURACY_M), style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.tour_track_gaps_cause_background), style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.tour_track_gaps_stationary), style = MaterialTheme.typography.bodyMedium)
                if (diagnosticsLogEnabled) {
                    Text(stringResource(R.string.tour_track_gaps_log_hint), style = MaterialTheme.typography.bodyMedium)
                }
                gaps.forEach { gap ->
                    Text(
                        stringResource(
                            R.string.tour_track_gaps_item,
                            formatGapMoment(gap.from, locale),
                            formatGapMoment(gap.to, locale),
                            formatTrackGapDuration(resources, gap.duration),
                            formatTrackKm(gap.distanceMeters, locale),
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                openBatteryOptimizationSettings(context)
            }) { Text(stringResource(R.string.tour_track_gaps_battery)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
        },
    )
}

/**
 * Dauer einer Lücke als "X min" oder "X h Y min", ganzzahlig auf Minuten abgerundet.
 *
 * @param resources liefert die Texte in der Sprache der Oberfläche
 * @param duration die Dauer
 * @return der Text
 */
internal fun formatTrackGapDuration(resources: Resources, duration: Duration): String {
    val totalMinutes = duration.toMinutes().toInt()
    return if (totalMinutes < 60) {
        resources.getString(R.string.track_interval_minutes, totalMinutes)
    } else {
        resources.getString(R.string.track_duration_hours_minutes, totalMinutes / 60, totalMinutes % 60)
    }
}

private fun formatGapMoment(instant: Instant, locale: Locale): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        .withLocale(locale)
        .format(instant.atZone(ZoneId.systemDefault()))
