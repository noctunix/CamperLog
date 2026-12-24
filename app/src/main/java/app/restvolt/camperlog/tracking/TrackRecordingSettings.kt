package app.restvolt.camperlog.tracking

import android.content.Context
import android.os.SystemClock
import androidx.annotation.VisibleForTesting
import androidx.core.content.edit
import app.restvolt.camperlog.data.AndroidLocationPermissionRevoker
import app.restvolt.camperlog.data.LocationPermissionRevoker
import app.restvolt.camperlog.domain.TrackInterval
import app.restvolt.camperlog.widget.setTrackWidgetEnabled
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Einstellungen der Trackaufzeichnung. */
data class TrackRecordingPreferences(
    val enabled: Boolean = false,
    val interval: TrackInterval = TrackInterval.DEFAULT,
    val fasterWhileCharging: Boolean = false,
)

/** Laufende Aufzeichnung: Tour und Segment, in das neue Punkte geschrieben werden. */
data class ActiveRecording(val tourId: Long, val segment: Int)

/**
 * Schalter "Trackaufzeichnung" (aus bis der Nutzer ihn einschaltet), Intervall, Ladeoption und die
 * gerade laufende Aufzeichnung. Die laufende Aufzeichnung wird gespeichert, damit der Dienst nach
 * einem Neustart der App weiß, wohin er schreibt.
 *
 * Jede Änderung des Schalters meldet [onEnabledChanged]; standardmäßig schaltet sie den Empfänger des
 * Widgets "Track-Aufnahme" mit.
 *
 * Beim Ausschalten entzieht [revoker] die Standortberechtigung, aber nur wenn auch der Schalter
 * "Standort" aus ist ([locationEnabled]).
 */
class TrackRecordingSettings(
    context: Context,
    private val revoker: LocationPermissionRevoker = AndroidLocationPermissionRevoker(context),
    private val elapsedRealtime: () -> Long = { SystemClock.elapsedRealtime() },
    private val onEnabledChanged: (Boolean) -> Unit = { setTrackWidgetEnabled(context, it) },
    private val locationEnabled: () -> Boolean = { isLocationSwitchOn(context) },
) {
    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    private val state = MutableStateFlow(read())
    private val activeState = MutableStateFlow(readActive())
    private val trackedState = MutableStateFlow(readTracked())
    private val startFailedState = MutableStateFlow(false)
    private val pausedByRebootState = MutableStateFlow(readPausedByReboot())
    private val resumedAfterBootState = MutableStateFlow(readResumedAfterBoot())
    private val scheduledResumeAtMillisState = MutableStateFlow(readScheduledResumeAtMillis())
    private val recordingStartedAtMillisState = MutableStateFlow(readRecordingStartedAtMillis())
    private val resumedAfterTimedPauseState = MutableStateFlow(readResumedAfterTimedPause())

    val values: StateFlow<TrackRecordingPreferences> = state.asStateFlow()

    /** Gerade laufende Aufzeichnung oder `null`. */
    val active: StateFlow<ActiveRecording?> = activeState.asStateFlow()

    /**
     * Die Tour, die gerade aufgezeichnet oder pausiert ist, oder `null`. Anders als [active] bleibt
     * dieser Wert auch gesetzt, während die Aufzeichnung pausiert ist ([active] dann `null`), damit
     * Oberfläche und Benachrichtigung zwischen "pausiert" und "nichts markiert" unterscheiden können.
     */
    val tracked: StateFlow<Long?> = trackedState.asStateFlow()

    /** Einmaliges Signal, dass der letzte Start nicht in den Vordergrund kam (z. B. keine Standortquelle). */
    val startFailed: StateFlow<Boolean> = startFailedState.asStateFlow()

    /**
     * Ob die pausierte Aufzeichnung durch einen erkannten Geräteneustart unterbrochen wurde statt
     * durch den Nutzer, damit die Oberfläche einen eigenen Hinweis statt "pausiert" zeigen kann.
     */
    val pausedByRebootFlow: StateFlow<Boolean> = pausedByRebootState.asStateFlow()

    /**
     * Einmaliges Signal, dass [TrackRecordingService.resumeAfterBoot] die Aufzeichnung automatisch
     * nach einem Geräteneustart fortgesetzt hat, damit die Oberfläche das einmal anzeigen kann statt
     * lautlos weiterzulaufen.
     */
    val resumedAfterBootFlow: StateFlow<Boolean> = resumedAfterBootState.asStateFlow()

    /** Zeitpunkt ([System.currentTimeMillis]), zu dem eine pausierte Aufzeichnung automatisch fortgesetzt wird, oder `null` ohne geplantes Fortsetzen. */
    val scheduledResumeAtMillisFlow: StateFlow<Long?> = scheduledResumeAtMillisState.asStateFlow()

    /** Beginn ([System.currentTimeMillis]) des laufenden Aufzeichnungssegments, oder `null`, solange keines läuft oder der Beginn unbekannt ist. */
    val recordingStartedAtMillisFlow: StateFlow<Long?> = recordingStartedAtMillisState.asStateFlow()

    /**
     * Einmaliges Signal, dass [TrackRecordingService.resumeFromTimedPause] die Aufzeichnung automatisch
     * nach der beim Pausieren gewählten Dauer fortgesetzt hat, damit die Oberfläche das einmal anzeigen
     * kann statt lautlos weiterzulaufen.
     */
    val resumedAfterTimedPauseFlow: StateFlow<Boolean> = resumedAfterTimedPauseState.asStateFlow()

    var enabled: Boolean
        get() = state.value.enabled
        set(value) {
            preferences.edit { putBoolean(KEY_ENABLED, value) }
            state.value = state.value.copy(enabled = value)
            onEnabledChanged(value)
            if (!value) {
                activeRecording = null
                if (!locationEnabled()) revoker.revokeOnKill()
            }
        }

    var interval: TrackInterval
        get() = state.value.interval
        set(value) {
            preferences.edit { putString(KEY_INTERVAL, value.storageValue) }
            state.value = state.value.copy(interval = value)
        }

    var fasterWhileCharging: Boolean
        get() = state.value.fasterWhileCharging
        set(value) {
            preferences.edit { putBoolean(KEY_FASTER_WHILE_CHARGING, value) }
            state.value = state.value.copy(fasterWhileCharging = value)
        }

    /** Ob der einmalige Hinweis zur Akkuoptimierung schon gezeigt wurde. */
    var batteryHintShown: Boolean
        get() = preferences.getBoolean(KEY_BATTERY_HINT_SHOWN, false)
        set(value) {
            preferences.edit { putBoolean(KEY_BATTERY_HINT_SHOWN, value) }
        }

    var activeRecording: ActiveRecording?
        get() = activeState.value
        set(value) {
            preferences.edit {
                if (value == null) {
                    remove(KEY_ACTIVE_TOUR)
                    remove(KEY_ACTIVE_SEGMENT)
                } else {
                    putLong(KEY_ACTIVE_TOUR, value.tourId)
                    putInt(KEY_ACTIVE_SEGMENT, value.segment)
                }
            }
            activeState.value = value
            if (value == null) recordingStartedAtMillis = null
        }

    /** Beginn des laufenden Segments in [System.currentTimeMillis]; endet die Aufzeichnung ([activeRecording] `null`), wird er verworfen. */
    var recordingStartedAtMillis: Long?
        get() = recordingStartedAtMillisState.value
        set(value) {
            preferences.edit {
                if (value == null) remove(KEY_RECORDING_STARTED_AT) else putLong(KEY_RECORDING_STARTED_AT, value)
            }
            recordingStartedAtMillisState.value = value
        }

    var trackedTourId: Long?
        get() = trackedState.value
        set(value) {
            preferences.edit {
                if (value == null) remove(KEY_TRACKED_TOUR) else putLong(KEY_TRACKED_TOUR, value)
            }
            trackedState.value = value
        }

    /** Zeitstempel ([SystemClock.elapsedRealtime]) des letzten erfolgreichen Starts im Vordergrund, oder `null`. */
    var lastActiveElapsedRealtime: Long?
        get() = if (!preferences.contains(KEY_LAST_ACTIVE_ELAPSED_REALTIME)) null else preferences.getLong(KEY_LAST_ACTIVE_ELAPSED_REALTIME, 0)
        set(value) {
            preferences.edit {
                if (value == null) remove(KEY_LAST_ACTIVE_ELAPSED_REALTIME) else putLong(KEY_LAST_ACTIVE_ELAPSED_REALTIME, value)
            }
        }

    /** Ob die pausierte Aufzeichnung durch einen erkannten Geräteneustart unterbrochen wurde statt durch den Nutzer. */
    var pausedByReboot: Boolean
        get() = pausedByRebootState.value
        set(value) {
            preferences.edit { putBoolean(KEY_PAUSED_BY_REBOOT, value) }
            pausedByRebootState.value = value
        }

    /** Ob die Aufzeichnung gerade automatisch nach einem Geräteneustart fortgesetzt wurde (noch nicht angezeigt). */
    var resumedAfterBoot: Boolean
        get() = resumedAfterBootState.value
        set(value) {
            preferences.edit { putBoolean(KEY_RESUMED_AFTER_BOOT, value) }
            resumedAfterBootState.value = value
        }

    /** Zeitpunkt des geplanten automatischen Fortsetzens, oder `null` ohne geplante Pausendauer. */
    var scheduledResumeAtMillis: Long?
        get() = scheduledResumeAtMillisState.value
        set(value) {
            preferences.edit {
                if (value == null) remove(KEY_SCHEDULED_RESUME_AT) else putLong(KEY_SCHEDULED_RESUME_AT, value)
            }
            scheduledResumeAtMillisState.value = value
        }

    /** Ob die Aufzeichnung gerade automatisch nach der gewählten Pausendauer fortgesetzt wurde (noch nicht angezeigt). */
    var resumedAfterTimedPause: Boolean
        get() = resumedAfterTimedPauseState.value
        set(value) {
            preferences.edit { putBoolean(KEY_RESUMED_AFTER_TIMED_PAUSE, value) }
            resumedAfterTimedPauseState.value = value
        }

    /**
     * Ob zwischen [lastActiveElapsedRealtime] und jetzt ein Neustart des Geräts stattgefunden hat.
     * `elapsedRealtime()` läuft nur innerhalb eines Boot-Zyklus und fällt nach einem Neustart auf
     * nahe 0 zurück; ein gespeicherter Wert größer als der aktuelle beweist also einen Reboot dazwischen.
     */
    fun rebootDetectedSinceLastActive(): Boolean {
        val last = lastActiveElapsedRealtime ?: return false
        return last > elapsedRealtime()
    }

    /**
     * Vergisst [tourId], falls sie gerade als laufend oder zugeordnet markiert ist – etwa weil sie
     * inzwischen gelöscht wurde. Zeigen [activeRecording] oder [trackedTourId] auf eine andere Tour,
     * bleiben sie unangetastet.
     */
    fun forgetTour(tourId: Long) {
        if (activeRecording?.tourId != tourId && trackedTourId != tourId) return
        activeRecording = null
        trackedTourId = null
        pausedByReboot = false
        resumedAfterBoot = false
        scheduledResumeAtMillis = null
        resumedAfterTimedPause = false
    }

    /** Von [TrackRecordingService] gesetzt, wenn der Start scheiterte. */
    fun reportStartFailed() {
        startFailedState.value = true
    }

    /** Die Oberfläche hat den Fehlschlag angezeigt. */
    fun clearStartFailed() {
        startFailedState.value = false
    }

    /** Liest die gespeicherten Werte neu, z. B. wenn eine andere Instanz sie geändert hat. */
    fun reload() {
        state.value = read()
        activeState.value = readActive()
        trackedState.value = readTracked()
        pausedByRebootState.value = readPausedByReboot()
        resumedAfterBootState.value = readResumedAfterBoot()
        scheduledResumeAtMillisState.value = readScheduledResumeAtMillis()
        recordingStartedAtMillisState.value = readRecordingStartedAtMillis()
        resumedAfterTimedPauseState.value = readResumedAfterTimedPause()
    }

    private fun read() = TrackRecordingPreferences(
        enabled = preferences.getBoolean(KEY_ENABLED, false),
        interval = TrackInterval.parse(preferences.getString(KEY_INTERVAL, null)),
        fasterWhileCharging = preferences.getBoolean(KEY_FASTER_WHILE_CHARGING, false),
    )

    private fun readActive(): ActiveRecording? {
        if (!preferences.contains(KEY_ACTIVE_TOUR)) return null
        return ActiveRecording(preferences.getLong(KEY_ACTIVE_TOUR, 0), preferences.getInt(KEY_ACTIVE_SEGMENT, 1))
    }

    private fun readTracked(): Long? =
        if (!preferences.contains(KEY_TRACKED_TOUR)) null else preferences.getLong(KEY_TRACKED_TOUR, 0)

    private fun readPausedByReboot(): Boolean = preferences.getBoolean(KEY_PAUSED_BY_REBOOT, false)

    private fun readResumedAfterBoot(): Boolean = preferences.getBoolean(KEY_RESUMED_AFTER_BOOT, false)

    private fun readScheduledResumeAtMillis(): Long? =
        if (!preferences.contains(KEY_SCHEDULED_RESUME_AT)) null else preferences.getLong(KEY_SCHEDULED_RESUME_AT, 0)

    private fun readRecordingStartedAtMillis(): Long? =
        if (!preferences.contains(KEY_RECORDING_STARTED_AT)) null else preferences.getLong(KEY_RECORDING_STARTED_AT, 0)

    private fun readResumedAfterTimedPause(): Boolean = preferences.getBoolean(KEY_RESUMED_AFTER_TIMED_PAUSE, false)

    companion object {
        const val PREFERENCES_NAME = "track_recording"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_INTERVAL = "interval"
        private const val KEY_FASTER_WHILE_CHARGING = "faster_while_charging"
        private const val KEY_BATTERY_HINT_SHOWN = "battery_hint_shown"
        private const val KEY_ACTIVE_TOUR = "active_tour_id"
        private const val KEY_ACTIVE_SEGMENT = "active_segment"
        private const val KEY_TRACKED_TOUR = "tracked_tour_id"
        private const val KEY_LAST_ACTIVE_ELAPSED_REALTIME = "last_active_elapsed_realtime"
        private const val KEY_PAUSED_BY_REBOOT = "paused_by_reboot"
        private const val KEY_RESUMED_AFTER_BOOT = "resumed_after_boot"
        private const val KEY_SCHEDULED_RESUME_AT = "scheduled_resume_at"
        private const val KEY_RECORDING_STARTED_AT = "recording_started_at"
        private const val KEY_RESUMED_AFTER_TIMED_PAUSE = "resumed_after_timed_pause"

        @Volatile
        private var shared: TrackRecordingSettings? = null

        /** Gemeinsame Instanz für Oberfläche und Aufzeichnungsdienst, damit beide denselben Zustand sehen. */
        fun get(context: Context): TrackRecordingSettings =
            shared ?: synchronized(this) { shared ?: TrackRecordingSettings(context.applicationContext).also { shared = it } }

        /** Verwirft die gemeinsame Instanz; Robolectric legt pro Test eine neue Application an. */
        @VisibleForTesting
        fun resetShared() {
            shared = null
        }

        /** Ob der Schalter "Trackaufzeichnung" an ist, ohne eine Instanz anzulegen. */
        fun isSwitchOn(context: Context): Boolean =
            context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, false)

        private fun isLocationSwitchOn(context: Context): Boolean =
            context.getSharedPreferences("location", Context.MODE_PRIVATE).getBoolean("enabled", false)
    }
}
