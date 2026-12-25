package app.restvolt.camperlog.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.restvolt.camperlog.R
import app.restvolt.camperlog.share.openAppDetailsSettings
import app.restvolt.camperlog.tracking.TrackRecordingSettings
import app.restvolt.camperlog.tracking.TrackStartFlow
import app.restvolt.camperlog.tracking.TrackStartResult
import app.restvolt.camperlog.ui.settings.trackPermissions

/**
 * Zustand des gemeinsamen Startablaufs der Trackaufzeichnung in der Oberfläche: Berechtigungsabfrage,
 * einmaliger Akkuhinweis und abgelehnte Berechtigung. Erzeugt von [rememberTrackStarter]; den Akkuhinweis
 * zeigt [TrackBatteryHintDialog].
 */
@Stable
internal class TrackStarter internal constructor(
    private val flow: TrackStartFlow,
    private val batteryHint: MutableState<Boolean>,
    private val denied: MutableState<Boolean>,
    private val pendingTourId: MutableState<Long?>,
    private val launchPermissions: () -> Unit,
    private val onBeforeSystemDialog: () -> Unit,
    private val onAfterSystemDialog: () -> Unit,
) {
    /** Ob der einmalige Hinweis zur Akkuoptimierung gerade zu zeigen ist. */
    val showBatteryHint: Boolean get() = batteryHint.value

    /** Ob die Standortberechtigung beim letzten Startversuch abgelehnt wurde und der Start nicht erfolgte. */
    val permissionDenied: Boolean get() = denied.value

    /**
     * Startet die Aufzeichnung für [tourId] über [TrackStartFlow]; fehlt die Berechtigung, wird sie angefragt
     * und der Start folgt nach der Zusage.
     *
     * @param tourId die aufzuzeichnende Tour
     */
    fun start(tourId: Long) {
        val result = flow.begin(tourId)
        if (result == TrackStartResult.PERMISSION_REQUIRED) {
            pendingTourId.value = tourId
            onBeforeSystemDialog()
            launchPermissions()
        } else {
            onStarted(result)
        }
    }

    internal fun onPermissionResult() {
        onAfterSystemDialog()
        val tourId = pendingTourId.value ?: return
        pendingTourId.value = null
        val result = flow.begin(tourId)
        if (result == TrackStartResult.PERMISSION_REQUIRED) denied.value = true else onStarted(result)
    }

    /** Schließt den Akkuhinweis. */
    fun dismissBatteryHint() {
        batteryHint.value = false
    }

    private fun onStarted(result: TrackStartResult) {
        denied.value = false
        if (result == TrackStartResult.STARTED_WITH_BATTERY_HINT) batteryHint.value = true
    }
}

/**
 * Hält den Startablauf der Trackaufzeichnung für eine Oberfläche; der Zustand übersteht eine Neuerzeugung der Activity.
 *
 * @param settings die gemeinsamen Einstellungen der Aufzeichnung
 * @param onBeforeSystemDialog wird unmittelbar vor der Berechtigungsabfrage des Systems aufgerufen
 * @param onAfterSystemDialog wird nach dem Ergebnis der Berechtigungsabfrage aufgerufen
 * @return der Startablauf; [TrackBatteryHintDialog] muss zusätzlich komponiert werden
 */
@Composable
internal fun rememberTrackStarter(
    settings: TrackRecordingSettings,
    onBeforeSystemDialog: () -> Unit = {},
    onAfterSystemDialog: () -> Unit = {},
): TrackStarter {
    val context = LocalContext.current
    val flow = remember(context, settings) { TrackStartFlow.of(context, settings) }
    val batteryHint = rememberSaveable { mutableStateOf(false) }
    val denied = rememberSaveable { mutableStateOf(false) }
    val pendingTourId = rememberSaveable { mutableStateOf<Long?>(null) }
    val currentBefore by rememberUpdatedState(onBeforeSystemDialog)
    val currentAfter by rememberUpdatedState(onAfterSystemDialog)
    lateinit var starter: TrackStarter
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        starter.onPermissionResult()
    }
    starter = remember(flow, permissionLauncher) {
        TrackStarter(
            flow = flow,
            batteryHint = batteryHint,
            denied = denied,
            pendingTourId = pendingTourId,
            launchPermissions = { permissionLauncher.launch(trackPermissions()) },
            onBeforeSystemDialog = { currentBefore() },
            onAfterSystemDialog = { currentAfter() },
        )
    }
    return starter
}

/**
 * Einmaliger Hinweis zur Akkuoptimierung nach dem ersten Start einer Aufzeichnung; zeigt nichts, solange
 * [TrackStarter.showBatteryHint] nicht gesetzt ist.
 *
 * @param starter der Startablauf, dessen Hinweis angezeigt wird
 */
@Composable
internal fun TrackBatteryHintDialog(starter: TrackStarter) {
    if (!starter.showBatteryHint) return
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = starter::dismissBatteryHint,
        title = { Text(stringResource(R.string.track_battery_title)) },
        text = { Text(stringResource(R.string.track_battery_message)) },
        confirmButton = {
            TextButton(onClick = {
                starter.dismissBatteryHint()
                openBatteryOptimizationSettings(context)
            }) { Text(stringResource(R.string.track_battery_open)) }
        },
        dismissButton = {
            TextButton(onClick = starter::dismissBatteryHint) { Text(stringResource(R.string.track_battery_later)) }
        },
    )
}

/** Öffnet die Liste der Akkuoptimierung; ohne passende Systemseite die App-Einstellungen. */
internal fun openBatteryOptimizationSettings(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    } catch (_: ActivityNotFoundException) {
        context.openAppDetailsSettings()
    }
}
