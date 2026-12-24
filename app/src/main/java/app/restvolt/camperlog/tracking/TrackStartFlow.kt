package app.restvolt.camperlog.tracking

import android.content.Context
import android.os.PowerManager

/** Ausgang von [TrackStartFlow.begin]. */
enum class TrackStartResult {
    /** Es fehlt die Standortberechtigung; die Aufzeichnung wurde nicht gestartet. */
    PERMISSION_REQUIRED,

    /** Die Aufzeichnung wurde gestartet. */
    STARTED,

    /** Die Aufzeichnung wurde gestartet; der einmalige Hinweis zur Akkuoptimierung ist fällig. */
    STARTED_WITH_BATTERY_HINT,
}

/**
 * Gemeinsamer Startablauf der Trackaufzeichnung für die Tourdetailseite und den Widget-Start:
 * Standortberechtigung prüfen, den einmaligen Akkuhinweis vormerken, dann starten.
 *
 * @param settings Einstellungen, in denen der Akkuhinweis als gezeigt vermerkt wird
 * @param hasLocationPermission ob die Standortberechtigung erteilt ist
 * @param isIgnoringBatteryOptimizations ob die App von der Akkuoptimierung ausgenommen ist
 * @param start startet die Aufzeichnung für die übergebene Tour
 */
class TrackStartFlow(
    private val settings: TrackRecordingSettings,
    private val hasLocationPermission: () -> Boolean,
    private val isIgnoringBatteryOptimizations: () -> Boolean,
    private val start: (tourId: Long) -> Unit,
) {

    /**
     * Startet die Aufzeichnung für [tourId], sofern die Standortberechtigung erteilt ist.
     *
     * @param tourId die aufzuzeichnende Tour
     * @return [TrackStartResult.PERMISSION_REQUIRED] ohne Berechtigung, sonst ob der Akkuhinweis zu zeigen ist
     */
    fun begin(tourId: Long): TrackStartResult {
        if (!hasLocationPermission()) return TrackStartResult.PERMISSION_REQUIRED
        val showBatteryHint = !settings.batteryHintShown && !isIgnoringBatteryOptimizations()
        if (showBatteryHint) settings.batteryHintShown = true
        start(tourId)
        return if (showBatteryHint) TrackStartResult.STARTED_WITH_BATTERY_HINT else TrackStartResult.STARTED
    }

    companion object {
        /**
         * Der Startablauf mit der echten Berechtigungsprüfung, Akkuabfrage und [TrackRecordingService.startForTour].
         *
         * @param context beliebiger Context der App
         * @param settings die gemeinsamen Einstellungen der Aufzeichnung
         * @return der Startablauf
         */
        fun of(context: Context, settings: TrackRecordingSettings) = TrackStartFlow(
            settings = settings,
            hasLocationPermission = { TrackRecordingService.hasLocationPermission(context) },
            isIgnoringBatteryOptimizations = {
                context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true
            },
            start = { tourId -> TrackRecordingService.startForTour(context, tourId) },
        )
    }
}
