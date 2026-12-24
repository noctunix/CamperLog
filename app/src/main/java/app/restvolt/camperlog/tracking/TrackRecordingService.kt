package app.restvolt.camperlog.tracking

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationManager
import android.os.BatteryManager
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.location.LocationListenerCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.location.LocationRequestCompat
import app.restvolt.camperlog.CamperLogApp
import app.restvolt.camperlog.MainActivity
import app.restvolt.camperlog.R
import app.restvolt.camperlog.data.AndroidMotionDetector
import app.restvolt.camperlog.data.DiagnosticsLogSettings
import app.restvolt.camperlog.data.LOCATION_PERMISSIONS
import app.restvolt.camperlog.domain.DiagnosticsLogEntry
import app.restvolt.camperlog.domain.DiagnosticsLogRepository
import app.restvolt.camperlog.domain.DiagnosticsLogSource
import app.restvolt.camperlog.domain.MotionDetector
import app.restvolt.camperlog.domain.TourRepository
import app.restvolt.camperlog.domain.TrackInterval
import app.restvolt.camperlog.domain.TrackPoint
import app.restvolt.camperlog.domain.TrackRepository
import app.restvolt.camperlog.domain.TrackSamplingConfig
import app.restvolt.camperlog.domain.distanceMeters
import app.restvolt.camperlog.domain.effectiveTrackInterval
import app.restvolt.camperlog.domain.isUsableTrackFix
import app.restvolt.camperlog.domain.withMotionAwareness
import app.restvolt.camperlog.ui.detail.formatTrackKm
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import kotlin.math.roundToInt

/**
 * Vordergrunddienst der Trackaufzeichnung (Typ `location`). Wird nur aus der Oberfläche gestartet,
 * daher reicht die Standortberechtigung "bei Nutzung der App"; ACCESS_BACKGROUND_LOCATION ist nicht nötig.
 *
 * Fixes kommen über `LocationManagerCompat` strikt im angeforderten Zeitintervall und ohne
 * betriebssystemseitige Mindestdistanz ([TrackSamplingConfig]). Der Stillstandsfilter
 * ([MotionDetector], [withMotionAwareness]) arbeitet clientseitig in [onFix] anhand des letzten
 * übernommenen Punkts, damit ein Bewegungswechsel keine Neuanmeldung der Standortanfrage mehr
 * auslöst. Unbrauchbare Fixes ([isUsableTrackFix]) werden verworfen, akzeptierte Punkte sofort
 * geschrieben.
 */
class TrackRecordingService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var settings: TrackRecordingSettings
    private lateinit var tours: TourRepository
    private lateinit var tracks: TrackRepository
    private lateinit var motionDetector: MotionDetector
    private lateinit var diagnosticsLogSettings: DiagnosticsLogSettings
    private lateinit var diagnosticsLog: DiagnosticsLogRepository
    private val locationManager get() = getSystemService(Context.LOCATION_SERVICE) as LocationManager

    private var recording: ActiveRecording? = null
    private var startingTourId: Long? = null
    private var requestedInterval: TrackInterval? = null
    private var requestedConfig: TrackSamplingConfig? = null
    private var charging = false
    private var isMoving = true
    private var receiverRegistered = false
    private var lastAcceptedLocation: Location? = null
    private var segmentPointCount = 0
    private var segmentLengthMeters = 0.0
    private var segmentStartedAtMillis = 0L

    private val listener = LocationListenerCompat { location -> onFix(location) }

    private val powerReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            charging = intent.action == Intent.ACTION_POWER_CONNECTED
            Log.d(TAG, "Stromanschluss-Ereignis: action=${intent.action}, charging=$charging")
            logDiagnostics("Stromanschluss-Ereignis: action=${intent.action}, charging=$charging")
            updateRequest()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        settings = TrackRecordingSettings.get(this)
        tours = (application as CamperLogApp).repository
        tracks = (application as CamperLogApp).tracks
        motionDetector = AndroidMotionDetector(this)
        diagnosticsLogSettings = (application as CamperLogApp).diagnosticsLogSettings
        diagnosticsLog = (application as CamperLogApp).diagnosticsLog
    }

    /** Schreibt [message] zusätzlich ins Diagnoseprotokoll, aber nur solange der Schalter dafür an ist. */
    private fun logDiagnostics(message: String) {
        if (!diagnosticsLogSettings.enabled.value) return
        scope.launch {
            diagnosticsLog.append(DiagnosticsLogEntry.capture(Instant.now(), DiagnosticsLogSource.TRACK_RECORDING, fatal = false, TAG, message))
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(TAG, "onStartCommand: action=${intent?.action}, tourId=${intent?.getLongExtra(EXTRA_TOUR_ID, -1L)?.takeIf { it > 0 } ?: "keine"}")
        logDiagnostics("onStartCommand: action=${intent?.action}, tourId=${intent?.getLongExtra(EXTRA_TOUR_ID, -1L)?.takeIf { it > 0 } ?: "keine"}")
        if (intent?.action == ACTION_STOP) {
            settings.activeRecording = null
            settings.trackedTourId = null
            shutDown()
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_PAUSE) {
            settings.activeRecording = null
            shutDown()
            return START_NOT_STICKY
        }
        if (!settings.enabled || !hasLocationPermission(this)) {
            settings.activeRecording = null
            abortStart(intent)
            return START_NOT_STICKY
        }
        val requestedTour = intent?.getLongExtra(EXTRA_TOUR_ID, -1L)?.takeIf { it > 0 }
        val tourId = requestedTour ?: settings.activeRecording?.tourId
        if (tourId == null) {
            abortStart(intent)
            return START_NOT_STICKY
        }
        if (recording?.tourId == tourId || startingTourId == tourId) {
            Log.d(TAG, "Start übersprungen: Segment für Tour $tourId läuft bereits oder startet gerade")
            logDiagnostics("Start übersprungen: Segment für Tour $tourId läuft bereits oder startet gerade")
            return START_STICKY
        }
        if (!enterForeground()) {
            // Android lässt einen Standortdienst nicht aus dem Hintergrund starten; die Oberfläche setzt fort.
            settings.reportStartFailed()
            stopSelf()
            return START_NOT_STICKY
        }
        startingTourId = tourId
        scope.launch {
            // Die Tour kann inzwischen gelöscht sein (z. B. Sicherung im Ersetzen-Modus eingespielt);
            // ohne diese Prüfung würde nextSegment() trotzdem ein Segment liefern und der Dienst liefe
            // als Geisteraufzeichnung weiter, bis ein Schreibzugriff am Fremdschlüssel scheitert.
            if (tours.allTours().none { it.id == tourId }) {
                val other = recording
                if (other != null) {
                    // Eine andere Tour wird bereits aufgezeichnet; die bleibt unangetastet.
                    settings.activeRecording = other
                    startingTourId = null
                    if (settings.trackedTourId == tourId) settings.trackedTourId = other.tourId
                } else {
                    settings.forgetTour(tourId)
                    shutDown()
                }
                return@launch
            }
            // Jeder Start (auch die Fortsetzung nach einem Neustart) beginnt ein neues Segment.
            val segment = tracks.nextSegment(tourId)
            if (startingTourId != tourId) return@launch // Inzwischen gestoppt.
            val active = ActiveRecording(tourId, segment)
            segmentStartedAtMillis = System.currentTimeMillis()
            settings.recordingStartedAtMillis = segmentStartedAtMillis
            settings.activeRecording = active
            recording = active
            Log.d(TAG, "Neues Segment angelegt: tourId=$tourId, segment=$segment")
            logDiagnostics("Neues Segment angelegt: tourId=$tourId, segment=$segment")
            startingTourId = null
            lastAcceptedLocation = null
            segmentPointCount = 0
            segmentLengthMeters = 0.0
            startUpdates()
        }
        return START_STICKY
    }

    /**
     * Bricht einen Start ab. Kam er über [start] (also `startForegroundService`), muss der Dienst trotzdem
     * kurz in den Vordergrund, sonst beendet Android die App mit "did not then call startForeground".
     */
    private fun abortStart(intent: Intent?) {
        if (intent?.action == ACTION_START && recording == null && startingTourId == null) enterForeground()
        shutDown()
    }

    @SuppressLint("InlinedApi") // ServiceCompat ignoriert den Diensttyp unter API 29.
    private fun enterForeground(): Boolean = try {
        ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        settings.lastActiveElapsedRealtime = SystemClock.elapsedRealtime()
        Log.d(TAG, "In den Vordergrund gewechselt")
        logDiagnostics("In den Vordergrund gewechselt")
        true
    } catch (e: RuntimeException) {
        // ForegroundServiceStartNotAllowedException oder SecurityException ohne Berechtigung.
        Log.w(TAG, "Trackaufzeichnung konnte nicht in den Vordergrund", e)
        false
    }

    private fun startUpdates() {
        if (!receiverRegistered) {
            charging = isCharging()
            Log.d(TAG, "Erstanmeldung: Receiver und Collector werden registriert, charging=$charging")
            logDiagnostics("Erstanmeldung: Receiver und Collector werden registriert, charging=$charging")
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_POWER_CONNECTED)
                addAction(Intent.ACTION_POWER_DISCONNECTED)
            }
            ContextCompat.registerReceiver(this, powerReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            receiverRegistered = true
            scope.launch { settings.values.collect { prefs -> if (prefs.enabled) updateRequest() else stopRecording() } }
            scope.launch {
                motionDetector.observeIsMoving().collect { moving ->
                    isMoving = moving
                    Log.d(TAG, "Bewegungszustand: isMoving=$moving")
                    logDiagnostics("Bewegungszustand: isMoving=$moving")
                }
            }
            scope.launch {
                // Aktualisiert nur die angezeigte Dauer zwischen Fixes; kein Datenzugriff, daher unkritisch.
                while (isActive) {
                    delay(60_000)
                    updateNotification()
                }
            }
        }
        updateRequest()
    }

    /** Fordert Updates mit dem aktuell wirksamen Intervall an, falls es sich geändert hat. */
    @SuppressLint("MissingPermission") // hasLocationPermission wird direkt davor geprüft.
    private fun updateRequest() {
        if (recording == null) return
        val prefs = settings.values.value
        val interval = effectiveTrackInterval(prefs.interval, prefs.fasterWhileCharging, charging)
        val config = TrackSamplingConfig.forInterval(interval)
        if (config != requestedConfig) {
            Log.d(
                TAG,
                "Standort-Update neu angefordert: altes Intervall $requestedInterval -> neues $interval " +
                    "(Grund: charging=$charging, isMoving=$isMoving), config=$config",
            )
            logDiagnostics(
                "Standort-Update neu angefordert: altes Intervall $requestedInterval -> neues $interval " +
                    "(Grund: charging=$charging, isMoving=$isMoving), config=$config",
            )
        }
        if (config == requestedConfig) return
        if (!hasLocationPermission(this)) {
            stopRecording()
            return
        }
        val request = LocationRequestCompat.Builder(config.intervalMillis)
            .setMinUpdateDistanceMeters(0f)
            .setMaxUpdateDelayMillis(config.maxUpdateDelayMillis)
            .setQuality(
                if (interval.seconds <= TrackInterval.MINUTES_2.seconds) LocationRequestCompat.QUALITY_HIGH_ACCURACY
                else LocationRequestCompat.QUALITY_BALANCED_POWER_ACCURACY,
            )
            .build()
        removeUpdates()
        LocationManagerCompat.requestLocationUpdates(locationManager, provider(), request, ContextCompat.getMainExecutor(this), listener)
        requestedInterval = interval
        requestedConfig = config
        updateNotification()
    }

    /** Abmelden braucht keine gültige Berechtigung; eine entzogene wird nur abgefangen. */
    @SuppressLint("MissingPermission")
    private fun removeUpdates() {
        try {
            LocationManagerCompat.removeUpdates(locationManager, listener)
        } catch (e: SecurityException) {
            Log.w(TAG, "Standort-Updates nicht abgemeldet", e)
        }
    }

    private fun provider(): String {
        val manager = locationManager
        return when {
            manager.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            else -> LocationManager.GPS_PROVIDER
        }
    }

    private fun onFix(location: Location) {
        val active = recording ?: return
        val accuracy = if (location.hasAccuracy()) location.accuracy.roundToInt() else null
        val accuracyLabel = accuracy?.toString() ?: "unbekannt"
        if (!isUsableTrackFix(accuracy)) {
            Log.d(TAG, "Fix verworfen (Genauigkeit): time=${location.time}, accuracy=$accuracyLabel")
            logDiagnostics("Fix verworfen (Genauigkeit): time=${location.time}, accuracy=$accuracyLabel")
            return
        }
        val last = lastAcceptedLocation
        val moved = last?.let { distanceMeters(it.latitude, it.longitude, location.latitude, location.longitude) }
        val minDistance = requestedConfig?.withMotionAwareness(isMoving)?.minDistanceMeters
        if (!isMoving && moved != null && minDistance != null && moved < minDistance) {
            Log.d(TAG, "Fix verworfen (Stillstand): time=${location.time}, accuracy=$accuracyLabel, moved=${moved}m < ${minDistance}m")
            logDiagnostics("Fix verworfen (Stillstand): time=${location.time}, accuracy=$accuracyLabel, moved=${moved}m < ${minDistance}m")
            return
        }
        lastAcceptedLocation = location
        segmentPointCount++
        if (moved != null) segmentLengthMeters += moved
        Log.d(TAG, "Fix akzeptiert: time=${location.time}, accuracy=$accuracyLabel, segmentPointCount=$segmentPointCount")
        logDiagnostics("Fix akzeptiert: time=${location.time}, accuracy=$accuracyLabel, segmentPointCount=$segmentPointCount")
        updateNotification()
        val point = TrackPoint(
            tourId = active.tourId,
            segment = active.segment,
            recordedAt = Instant.ofEpochMilli(location.time),
            latitude = location.latitude,
            longitude = location.longitude,
            accuracyM = accuracy,
            altitudeM = if (location.hasAltitude()) location.altitude.roundToInt() else null,
        )
        scope.launch { persist(listOf(point)) }
    }

    /** Schreibt [points]. Scheitert das (z. B. Tour gelöscht), endet die Aufzeichnung. */
    private suspend fun persist(points: List<TrackPoint>) {
        try {
            withContext(NonCancellable) { tracks.addAll(points) }
            Log.d(TAG, "Trackpunkte gespeichert: ${points.size}")
            logDiagnostics("Trackpunkte gespeichert: ${points.size}")
        } catch (e: android.database.SQLException) {
            Log.w(TAG, "Trackpunkte konnten nicht gespeichert werden", e)
            settings.activeRecording = null
            shutDown()
        }
    }

    private fun stopRecording() {
        settings.activeRecording = null
        shutDown()
    }

    private fun shutDown() {
        removeUpdates()
        recording = null
        startingTourId = null
        requestedInterval = null
        requestedConfig = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        Log.d(TAG, "Dienst wird beendet")
        logDiagnostics("Dienst wird beendet")
        removeUpdates()
        if (receiverRegistered) unregisterReceiver(powerReceiver)
        receiverRegistered = false
        scope.cancel()
        super.onDestroy()
    }

    private fun isCharging(): Boolean {
        val battery = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return false
        val status = battery.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        return status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
    }

    private fun updateNotification() {
        getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION_ID, buildNotification())
    }

    /** Vergangene Zeit seit Beginn des aktuellen Aufzeichnungssegments, als "X min" oder "X h Y min". */
    private fun formatSegmentDuration(): String {
        val totalMinutes = ((System.currentTimeMillis() - segmentStartedAtMillis) / 60_000L).toInt().coerceAtLeast(0)
        return if (totalMinutes < 60) {
            getString(R.string.track_interval_minutes, totalMinutes)
        } else {
            getString(R.string.track_duration_hours_minutes, totalMinutes / 60, totalMinutes % 60)
        }
    }

    private fun buildNotification(): Notification {
        ensureChannel(this)
        val points = resources.getQuantityString(R.plurals.tour_track_points, segmentPointCount, segmentPointCount)
        val length = getString(R.string.tour_track_length, formatTrackKm(segmentLengthMeters, resources.configuration.locales[0]))
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val pause = PendingIntent.getService(
            this,
            1,
            Intent(this, TrackRecordingService::class.java).setAction(ACTION_PAUSE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this,
            2,
            Intent(this, TrackRecordingService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_route)
            .setContentTitle(getString(R.string.track_notification_title, getString(R.string.app_name)))
            .setContentText("$points · $length · ${formatSegmentDuration()}")
            .setWhen(segmentStartedAtMillis)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(open)
            .addAction(0, getString(R.string.track_notification_pause), pause)
            .addAction(0, getString(R.string.track_notification_stop), stop)
            .build()
    }

    companion object {
        private const val TAG = "TrackRecording"
        private const val CHANNEL_ID = "track_recording"
        private const val NOTIFICATION_ID = 4711
        private const val ACTION_START = "app.restvolt.camperlog.tracking.START"
        private const val ACTION_PAUSE = "app.restvolt.camperlog.tracking.PAUSE"
        private const val ACTION_STOP = "app.restvolt.camperlog.tracking.STOP"
        private const val EXTRA_TOUR_ID = "tour_id"
        private const val AUTO_RESUME_REQUEST_CODE = 3

        fun hasLocationPermission(context: Context): Boolean = LOCATION_PERMISSIONS.any {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }

        /**
         * Startet die Aufzeichnung für [tourId]; nur aus der sichtbaren Oberfläche aufrufen. Ein noch
         * geplantes automatisches Fortsetzen ([scheduleAutoResume]) wird hinfällig und daher verworfen.
         */
        fun start(context: Context, tourId: Long) {
            TrackRecordingSettings.get(context).pausedByReboot = false
            cancelScheduledAutoResume(context)
            val intent = Intent(context, TrackRecordingService::class.java).setAction(ACTION_START).putExtra(EXTRA_TOUR_ID, tourId)
            ContextCompat.startForegroundService(context, intent)
        }

        /**
         * Schaltet die Aufzeichnung ein, markiert [tourId] als zugeordnete Tour und startet sie.
         * Einziger Einstiegspunkt aus Tourformular und Tourdetail, damit beide denselben Zustand setzen.
         */
        fun startForTour(context: Context, tourId: Long) {
            TrackRecordingSettings.get(context).apply {
                enabled = true
                trackedTourId = tourId
                resumedAfterBoot = false
                resumedAfterTimedPause = false
            }
            start(context, tourId)
        }

        /**
         * Setzt eine gespeicherte, durch Prozessende unterbrochene Aufzeichnung fort. Wurde seit dem
         * letzten aktiven Zeitstempel ein Geräteneustart erkannt, lief der Dienst nachweislich nicht
         * mehr weiter: Das Öffnen der App ist hier schon die bewusste Nutzeraktion, daher startet dies
         * genau wie [resumeAfterBoot] automatisch neu und markiert [TrackRecordingSettings.resumedAfterBoot],
         * statt einen weiteren manuellen Tap zu verlangen. Nur wenn dafür die Standortberechtigung
         * inzwischen entzogen wurde, bleibt es beim bisherigen [TrackRecordingSettings.pausedByReboot]
         * mit manuellem Fortsetzen durch den Nutzer.
         *
         * Dient außerdem als Rückfallebene für [resumeAfterBoot]: Lief dessen Empfänger aus irgendeinem
         * Grund nicht, trifft diese Methode beim nächsten Öffnen der App auf dieselbe Situation.
         */
        fun resumeIfNeeded(context: Context) {
            val settings = TrackRecordingSettings.get(context)
            val active = settings.activeRecording ?: return
            if (!settings.enabled) {
                settings.activeRecording = null
                return
            }
            val rebootDetected = settings.rebootDetectedSinceLastActive()
            if (!hasLocationPermission(context)) {
                settings.activeRecording = null
                if (rebootDetected) settings.pausedByReboot = true
                return
            }
            if (rebootDetected) settings.resumedAfterBoot = true
            start(context, active.tourId)
        }

        /**
         * Setzt eine beim Neustart aktive Aufzeichnung direkt wieder in Gang, aufgerufen vom
         * Boot-Empfänger. Anders als [resumeIfNeeded] prüft dies nicht auf einen Neustart seit dem
         * letzten aktiven Zeitstempel – der Neustart ist hier per Definition gerade erst passiert –
         * sondern startet unconditional neu und setzt [TrackRecordingSettings.resumedAfterBoot], damit
         * die Oberfläche das beim nächsten Anzeigen kurz meldet statt es lautlos zu tun.
         *
         * Läuft stattdessen gerade eine geplante Pause ([TrackRecordingSettings.scheduledResumeAtMillis]),
         * überlebt deren Alarm den Neustart nicht: [resumeScheduledPauseAfterBoot] holt das nach.
         */
        fun resumeAfterBoot(context: Context) {
            val settings = TrackRecordingSettings.get(context)
            val active = settings.activeRecording
            if (active == null) {
                resumeScheduledPauseAfterBoot(context, settings)
                return
            }
            if (!settings.enabled || !hasLocationPermission(context)) return
            settings.resumedAfterBoot = true
            start(context, active.tourId)
        }

        /**
         * Holt beim Neustart nach, was der verlorene Alarm einer geplanten Pause sonst verpasst hätte:
         * Ist die geplante Zeit schon verstrichen, wird direkt fortgesetzt ([resumeFromTimedPause]
         * übernimmt dafür die üblichen Sicherheitsprüfungen); liegt sie noch in der Zukunft, wird der
         * Alarm für die Restzeit neu geplant ([scheduleAutoResume]).
         */
        private fun resumeScheduledPauseAfterBoot(context: Context, settings: TrackRecordingSettings) {
            val scheduledAt = settings.scheduledResumeAtMillis ?: return
            val tourId = settings.trackedTourId ?: return
            if (scheduledAt <= System.currentTimeMillis()) {
                resumeFromTimedPause(context, tourId)
            } else {
                scheduleAutoResume(context, scheduledAt)
            }
        }

        /**
         * Pausiert die Aufzeichnung: Dienst stoppt, die zugeordnete Tour bleibt markiert ([TrackRecordingSettings.trackedTourId]).
         *
         * @param context beliebiger Context der App
         * @return `false`, wenn Android die Aktion nicht an den Dienst zustellte; der gespeicherte Zustand ist dann trotzdem pausiert
         */
        fun pause(context: Context): Boolean {
            TrackRecordingSettings.get(context).apply {
                activeRecording = null
                resumedAfterBoot = false
                resumedAfterTimedPause = false
            }
            return sendAction(context, ACTION_PAUSE)
        }

        /**
         * Plant einen Alarm, der eine pausierte Aufzeichnung um [atMillis] automatisch fortsetzt, sofern
         * bis dahin nichts anderes passiert ist ([resumeFromTimedPause]). `setAndAllowWhileIdle` statt
         * eines exakten Alarms, damit keine `SCHEDULE_EXACT_ALARM`-Sonderberechtigung nötig ist; eine
         * kleine Verspätung ist für diesen Zweck unproblematisch. Nur sinnvoll, solange eine Tour
         * markiert ist ([TrackRecordingSettings.trackedTourId]).
         */
        fun scheduleAutoResume(context: Context, atMillis: Long) {
            val settings = TrackRecordingSettings.get(context)
            val tourId = settings.trackedTourId ?: return
            settings.scheduledResumeAtMillis = atMillis
            context.getSystemService(AlarmManager::class.java)
                ?.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, autoResumePendingIntent(context, tourId))
        }

        /**
         * Setzt eine pausierte Aufzeichnung fort, nachdem die beim Pausieren gewählte Dauer abgelaufen
         * ist, ausgelöst vom Alarm aus [PauseResumeReceiver]. No-op, wenn [tourId] inzwischen nicht mehr
         * die markierte Tour ist, die Aufzeichnung schon wieder läuft, oder die geplante Fortsetzung
         * bereits verworfen wurde (z. B. durch manuelles Fortsetzen oder Beenden).
         */
        fun resumeFromTimedPause(context: Context, tourId: Long) {
            val settings = TrackRecordingSettings.get(context)
            if (settings.trackedTourId != tourId || settings.activeRecording != null || settings.scheduledResumeAtMillis == null) return
            settings.scheduledResumeAtMillis = null
            if (!settings.enabled || !hasLocationPermission(context)) return
            settings.resumedAfterTimedPause = true
            start(context, tourId)
        }

        /**
         * Beendet die Aufzeichnung endgültig: Dienst stoppt, die zugeordnete Tour wird entmarkiert.
         *
         * @param context beliebiger Context der App
         * @return `false`, wenn Android die Aktion nicht an den Dienst zustellte; der gespeicherte Zustand ist dann trotzdem beendet
         */
        fun stop(context: Context): Boolean {
            TrackRecordingSettings.get(context).apply {
                activeRecording = null
                trackedTourId = null
                pausedByReboot = false
                resumedAfterBoot = false
                resumedAfterTimedPause = false
            }
            cancelScheduledAutoResume(context)
            return sendAction(context, ACTION_STOP)
        }

        /** Stoppt die Aufzeichnung, falls sie gerade [tourId] zugeordnet oder zuordnet ist. */
        fun stopIfTracking(context: Context, tourId: Long) {
            val settings = TrackRecordingSettings.get(context)
            if (settings.trackedTourId == tourId || settings.activeRecording?.tourId == tourId) stop(context)
        }

        /** `PendingIntent` für den Auto-Fortsetzen-Alarm; Abgleich beim Abmelden ignoriert die Extras. */
        private fun autoResumePendingIntent(context: Context, tourId: Long): PendingIntent =
            PendingIntent.getBroadcast(
                context,
                AUTO_RESUME_REQUEST_CODE,
                Intent(context, PauseResumeReceiver::class.java)
                    .setAction(PauseResumeReceiver.ACTION_AUTO_RESUME)
                    .putExtra(PauseResumeReceiver.EXTRA_TOUR_ID, tourId),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        private fun cancelScheduledAutoResume(context: Context) {
            TrackRecordingSettings.get(context).scheduledResumeAtMillis = null
            context.getSystemService(AlarmManager::class.java)?.cancel(autoResumePendingIntent(context, 0L))
        }

        private fun sendAction(context: Context, action: String): Boolean = try {
            context.startService(Intent(context, TrackRecordingService::class.java).setAction(action))
            true
        } catch (e: IllegalStateException) {
            // Aus dem Hintergrund verboten; dann läuft auch kein Vordergrunddienst, der zu stoppen wäre.
            Log.w(TAG, "Aktion der Trackaufzeichnung nicht zugestellt: $action", e)
            false
        }

        private fun ensureChannel(context: Context) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.track_notification_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply { description = context.getString(R.string.track_notification_channel_description) }
            context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
    }
}
