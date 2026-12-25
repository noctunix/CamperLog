package app.restvolt.camperlog.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.restvolt.camperlog.R
import app.restvolt.camperlog.data.DiagnosticsLogSettings
import app.restvolt.camperlog.ui.InactiveFeatureButton
import app.restvolt.camperlog.ui.OptionalFeature
import app.restvolt.camperlog.domain.TrackGap
import app.restvolt.camperlog.domain.TrackRepository
import app.restvolt.camperlog.domain.TrackSummary
import app.restvolt.camperlog.domain.formatTimeOfDay
import app.restvolt.camperlog.domain.summarizeTrackGaps
import app.restvolt.camperlog.domain.trackGaps
import app.restvolt.camperlog.domain.trackLengthMeters
import app.restvolt.camperlog.share.openAppDetailsSettings
import app.restvolt.camperlog.tracking.TrackRecordingService
import app.restvolt.camperlog.tracking.TrackRecordingSettings
import app.restvolt.camperlog.tracking.trackIntervalLabel
import app.restvolt.camperlog.ui.PauseDurationDialog
import app.restvolt.camperlog.ui.TrackBatteryHintDialog
import app.restvolt.camperlog.ui.announceChanges
import app.restvolt.camperlog.ui.currentLocale
import app.restvolt.camperlog.ui.rememberTrackStarter
import app.restvolt.camperlog.ui.settings.SwitchSettingRow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale

/**
 * Status der laufenden Trackaufzeichnung für die getönte Kopfkarte der Tourdetailseite: ein Punkt,
 * der Hinweis "GPS-Track läuft" (oder nach einem Geräteneustart "GPS-Track nach Neustart
 * fortgesetzt") und ein Pausieren-Button. Zeigt nichts, solange keine Aufzeichnung für [tourId]
 * läuft; das Pausieren braucht keine Standortberechtigung. Der pausierte Zustand steht stattdessen
 * im Abschnitt "GPS-Track" ([TrackRecordingSection]), zusammen mit dem Fortsetzen-Button.
 */
@Composable
internal fun TrackRecordingStatusRow(tourId: Long, settings: TrackRecordingSettings) {
    val context = LocalContext.current
    val active by settings.active.collectAsStateWithLifecycle()
    if (active?.tourId != tourId) return
    val resumedAfterBoot by settings.resumedAfterBootFlow.collectAsStateWithLifecycle()
    val resumedAfterTimedPause by settings.resumedAfterTimedPauseFlow.collectAsStateWithLifecycle()
    var showPauseDurationDialog by rememberSaveable { mutableStateOf(false) }

    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
            Text(
                stringResource(
                    when {
                        resumedAfterTimedPause -> R.string.tours_track_resumed_after_timed_pause
                        resumedAfterBoot -> R.string.tours_track_resumed_after_boot
                        else -> R.string.tours_track_recording
                    },
                ),
                modifier = Modifier.announceChanges(),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        TextButton(onClick = { showPauseDurationDialog = true }) {
            Text(stringResource(R.string.tour_track_pause))
        }
    }

    if (showPauseDurationDialog) {
        PauseDurationDialog(
            onSelect = { minutes ->
                showPauseDurationDialog = false
                TrackRecordingService.pause(context)
                if (minutes > 0) TrackRecordingService.scheduleAutoResume(context, System.currentTimeMillis() + minutes * 60_000L)
            },
            onDismiss = { showPauseDurationDialog = false },
        )
    }
}

/**
 * Inhalt des aufklappbaren Abschnitts "GPS-Track" im Tourdetail: Zusammenfassung (Länge, Punkte,
 * Segmente), Aufzeichnungsintervall, für offene Touren (kein Enddatum) der Schalter "Für diese Tour
 * aufzeichnen" mit Fortsetzen-Button und Löschen des Tracks. Das knappe Pausieren selbst zeigt die
 * Kopfkarte ([TrackRecordingStatusRow]). Für beendete Touren ohne aufgezeichnete Punkte
 * zeigt dieser Abschnitt nichts. Fehlt die Standortberechtigung, wird sie beim Einschalten oder
 * Fortsetzen angefragt. Vor dem ersten Start erscheint einmalig der Hinweis zur Akkuoptimierung,
 * sofern CamperLog nicht schon ausgenommen ist.
 *
 * @param tourId die Tour dieser Detailseite
 * @param tracks liefert die aufgezeichneten Punkte der Tour
 * @param settings die gemeinsamen Einstellungen der Aufzeichnung
 * @param diagnosticsLogSettings der Schalter des Diagnose-Protokolls, für den Hinweis im Lücken-Dialog
 * @param hasEndDate ob die Tour beendet ist
 * @param startRequested ob der Widget-Knopf die Aufzeichnung für diese Tour anfordert; sie startet dann wie
 *   beim Einschalten des Schalters, aber nur für eine laufende Tour bei eingeschalteter Trackaufzeichnung
 * @param onStartRequestHandled wird einmal aufgerufen, sobald die Anfrage ausgewertet ist
 */
@Composable
internal fun TrackRecordingSection(
    tourId: Long,
    tracks: TrackRepository,
    settings: TrackRecordingSettings,
    diagnosticsLogSettings: DiagnosticsLogSettings,
    hasEndDate: Boolean,
    startRequested: Boolean,
    onStartRequestHandled: () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val summaryFlow = remember(tracks, tourId) { tracks.observeSummary(tourId) }
    val summary by summaryFlow.collectAsStateWithLifecycle(initialValue = TrackSummary.EMPTY)
    val derivedFlow = remember(tracks, tourId) {
        tracks.observeForTour(tourId).map { TrackDerived(trackLengthMeters(it), trackGaps(it)) }
    }
    val derived by derivedFlow.collectAsStateWithLifecycle(initialValue = TrackDerived.EMPTY)
    val lengthMeters = derived.lengthMeters
    val gaps = derived.gaps
    val diagnosticsLogEnabled by diagnosticsLogSettings.enabled.collectAsStateWithLifecycle()
    val locale = currentLocale()
    val active by settings.active.collectAsStateWithLifecycle()
    val trackedTourId by settings.tracked.collectAsStateWithLifecycle()
    val preferences by settings.values.collectAsStateWithLifecycle()
    val startFailed by settings.startFailed.collectAsStateWithLifecycle()
    val pausedByReboot by settings.pausedByRebootFlow.collectAsStateWithLifecycle()
    val resumedAfterBoot by settings.resumedAfterBootFlow.collectAsStateWithLifecycle()
    val scheduledResumeAtMillis by settings.scheduledResumeAtMillisFlow.collectAsStateWithLifecycle()
    val resumedAfterTimedPause by settings.resumedAfterTimedPauseFlow.collectAsStateWithLifecycle()
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var showGapsDialog by rememberSaveable { mutableStateOf(false) }
    var showStartFailedHint by rememberSaveable { mutableStateOf(false) }
    var showResumedAfterBootHint by rememberSaveable { mutableStateOf(false) }
    var showResumedAfterTimedPauseHint by rememberSaveable { mutableStateOf(false) }
    val isTrackedHere = trackedTourId == tourId
    val isRunning = isTrackedHere && active?.tourId == tourId
    val isPaused = isTrackedHere && !isRunning
    val recordingElsewhere = trackedTourId != null && !isTrackedHere

    if (hasEndDate && summary.points == 0) return

    LaunchedEffect(startFailed) {
        if (startFailed) {
            showStartFailedHint = true
            settings.clearStartFailed()
        }
    }

    // Einmaliger Hinweis: nach dem Anzeigen hier gilt der automatische Neustart als gesehen.
    LaunchedEffect(resumedAfterBoot) {
        if (resumedAfterBoot) {
            showResumedAfterBootHint = true
            settings.resumedAfterBoot = false
        }
    }

    // Einmaliger Hinweis: nach dem Anzeigen hier gilt das automatische Fortsetzen nach der Pause als gesehen.
    LaunchedEffect(resumedAfterTimedPause) {
        if (resumedAfterTimedPause) {
            showResumedAfterTimedPauseHint = true
            settings.resumedAfterTimedPause = false
        }
    }

    val starter = rememberTrackStarter(settings)

    fun requestStart() = starter.start(tourId)

    LaunchedEffect(startRequested) {
        if (!startRequested) return@LaunchedEffect
        onStartRequestHandled()
        if (!hasEndDate && (preferences.enabled || isTrackedHere)) requestStart()
    }

    Text(
        if (summary.points == 0) {
            stringResource(R.string.tour_track_empty)
        } else {
            stringResource(R.string.tour_track_length, formatTrackKm(lengthMeters, locale)) + " · " +
                pluralStringResource(R.plurals.tour_track_points, summary.points, summary.points) + " · " +
                pluralStringResource(R.plurals.tour_track_segments, summary.segments, summary.segments)
        },
        style = MaterialTheme.typography.bodyMedium,
    )
    if (gaps.isNotEmpty()) {
        val gapSummary = remember(gaps) { summarizeTrackGaps(gaps) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                pluralStringResource(
                    R.plurals.tour_track_gaps_line,
                    gapSummary.count,
                    gapSummary.count,
                    formatTrackGapDuration(resources, gapSummary.longest),
                    formatTrackKm(gapSummary.totalDistanceMeters, locale),
                ),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
            )
            IconButton(onClick = { showGapsDialog = true }) {
                Icon(painterResource(R.drawable.ic_info), contentDescription = stringResource(R.string.tour_track_gaps_info))
            }
        }
    }
    if (!hasEndDate) {
        when {
            // Dieselbe Information steht knapper auch in der Kopfkarte, siehe TrackRecordingStatusRow.
            isRunning -> Text(
                stringResource(R.string.tour_track_recording, trackIntervalLabel(resources, preferences.interval)),
                modifier = Modifier.announceChanges(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            isPaused -> Text(
                stringResource(if (pausedByReboot) R.string.tour_track_paused_by_reboot else R.string.tour_track_paused),
                modifier = Modifier.announceChanges(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            recordingElsewhere -> Text(
                stringResource(R.string.tour_track_other_tour),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val scheduledResumeAt = scheduledResumeAtMillis
        if (isPaused && scheduledResumeAt != null) {
            Text(
                stringResource(R.string.tour_track_pause_scheduled, formatTimeOfDay(scheduledResumeAt, locale)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (showResumedAfterBootHint) {
            Text(
                stringResource(R.string.tour_track_resumed_after_boot),
                modifier = Modifier.announceChanges(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (showResumedAfterTimedPauseHint) {
            Text(
                stringResource(R.string.tour_track_resumed_after_timed_pause),
                modifier = Modifier.announceChanges(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (starter.permissionDenied) {
            Text(
                stringResource(R.string.settings_track_denied_hint),
                modifier = Modifier.announceChanges(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
            TextButton(onClick = { context.openAppDetailsSettings() }) {
                Text(stringResource(R.string.settings_track_open_app_settings))
            }
        }
        if (showStartFailedHint) {
            Text(
                stringResource(R.string.tour_track_start_failed),
                modifier = Modifier.announceChanges(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (!preferences.enabled && !isTrackedHere) {
            InactiveFeatureButton(stringResource(R.string.tour_track_switch_title), OptionalFeature.TRACK, { settings.enabled = true })
        }
        if (!isPaused && (preferences.enabled || isTrackedHere)) {
            SwitchSettingRow(
                title = stringResource(R.string.tour_track_switch_title),
                supportingText = stringResource(R.string.tour_track_switch_support),
                checked = isTrackedHere,
                onCheckedChange = { wantsOn ->
                    showStartFailedHint = false
                    showResumedAfterBootHint = false
                    showResumedAfterTimedPauseHint = false
                    if (wantsOn) {
                        requestStart()
                    } else {
                        TrackRecordingService.stop(context)
                    }
                },
            )
        }
        if (isPaused) {
            Button(onClick = {
                showStartFailedHint = false
                showResumedAfterBootHint = false
                showResumedAfterTimedPauseHint = false
                requestStart()
            }) { Text(stringResource(R.string.tour_track_resume)) }
            OutlinedButton(onClick = { TrackRecordingService.stop(context) }) {
                Text(stringResource(R.string.tour_track_stop))
            }
        }
    }
    if (summary.points > 0) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { confirmDelete = true }, enabled = !isRunning) {
                Text(stringResource(R.string.tour_track_delete))
            }
        }
    }

    TrackBatteryHintDialog(starter)

    if (showGapsDialog && gaps.isNotEmpty()) {
        TrackGapsDialog(gaps, diagnosticsLogEnabled, onDismiss = { showGapsDialog = false })
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.tour_track_delete_title)) },
            text = { Text(pluralStringResource(R.plurals.tour_track_delete_message, summary.points, summary.points)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch { tracks.deleteForTour(tourId) }
                }) { Text(stringResource(R.string.tour_track_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

/** Aus den Punkten einer Tour abgeleitet: Länge des Tracks und seine Lücken. */
private data class TrackDerived(val lengthMeters: Double, val gaps: List<TrackGap>) {
    companion object {
        val EMPTY = TrackDerived(0.0, emptyList())
    }
}

/** Tracklänge in Kilometern mit einer Nachkommastelle im Format der [locale]. */
internal fun formatTrackKm(meters: Double, locale: Locale): String =
    NumberFormat.getNumberInstance(locale).apply {
        minimumFractionDigits = 1
        maximumFractionDigits = 1
    }.format(meters / 1000)
