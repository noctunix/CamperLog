package app.restvolt.camperlog.widget

import app.restvolt.camperlog.domain.Tour
import app.restvolt.camperlog.domain.TourRepository
import app.restvolt.camperlog.domain.Vehicle
import app.restvolt.camperlog.domain.VehicleRepository
import app.restvolt.camperlog.domain.displayTitle
import app.restvolt.camperlog.domain.runningTourOf
import app.restvolt.camperlog.tracking.ActiveRecording
import app.restvolt.camperlog.tracking.TrackRecordingSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/** Inhalt des Widgets "Track-Aufnahme". */
sealed interface TrackWidgetState {

    /** Das aktuelle Fahrzeug hat keine laufende Tour. */
    data object NoTour : TrackWidgetState

    /** Eine laufende Tour des aktuellen Fahrzeugs. */
    sealed interface OfTour : TrackWidgetState {
        val tourId: Long
        val title: String
    }

    /** Die laufende Tour [tourId] wird nicht aufgezeichnet. */
    data class Idle(override val tourId: Long, override val title: String) : OfTour

    /** Die Tour wird seit [sinceMillis] aufgezeichnet; `null`, wenn der Beginn nicht bekannt ist. */
    data class Recording(override val tourId: Long, override val title: String, val sinceMillis: Long?) : OfTour

    /** Die Aufzeichnung ist pausiert und setzt sich um [resumeAtMillis] fort; `null` ohne geplantes Fortsetzen. */
    data class Paused(override val tourId: Long, override val title: String, val resumeAtMillis: Long?) : OfTour
}

/**
 * Der gespeicherte Zustand der Trackaufzeichnung, soweit das Widget ihn braucht.
 *
 * @property active die laufende Aufzeichnung oder `null`
 * @property trackedTourId die aufgezeichnete oder pausierte Tour oder `null`
 * @property startedAtMillis Beginn des laufenden Segments oder `null`
 * @property scheduledResumeAtMillis Zeitpunkt des geplanten Fortsetzens oder `null`
 */
data class TrackingSnapshot(
    val active: ActiveRecording?,
    val trackedTourId: Long?,
    val startedAtMillis: Long?,
    val scheduledResumeAtMillis: Long?,
)

/**
 * Berechnet den Widget-Inhalt aus der laufenden Tour des aktuellen Fahrzeugs und dem gespeicherten Zustand
 * der Aufzeichnung. Das Demo-Fahrzeug, Demo-Touren und Touren anderer Fahrzeuge zählen nie.
 *
 * @param vehicle das aktuelle Fahrzeug
 * @param tours alle Touren
 * @param tracking der gespeicherte Zustand der Aufzeichnung
 * @param nowMillis jetzt in [System.currentTimeMillis]; ein bereits verstrichenes geplantes Fortsetzen entfällt
 * @param fallbackTitle Titel, wenn die Tour weder Namen noch Ziel hat
 * @return der Zustand zum Rendern
 */
fun trackWidgetState(vehicle: Vehicle, tours: List<Tour>, tracking: TrackingSnapshot, nowMillis: Long, fallbackTitle: String): TrackWidgetState {
    if (vehicle.isDemo) return TrackWidgetState.NoTour
    val tour = tours.runningTourOf(vehicle.id) ?: return TrackWidgetState.NoTour
    val title = tour.displayTitle(fallbackTitle)
    return when {
        tracking.active?.tourId == tour.id -> TrackWidgetState.Recording(tour.id, title, tracking.startedAtMillis)
        tracking.trackedTourId == tour.id ->
            TrackWidgetState.Paused(tour.id, title, tracking.scheduledResumeAtMillis?.takeIf { it > nowMillis })
        else -> TrackWidgetState.Idle(tour.id, title)
    }
}

/**
 * Beobachtet den Widget-Inhalt; ein neuer Wert entsteht, wenn sich Fahrzeug, Touren oder der gespeicherte
 * Zustand der Aufzeichnung ändern.
 *
 * @param vehicles liefert das aktuelle Fahrzeug
 * @param tours liefert die Touren
 * @param settings die gemeinsamen Einstellungen der Aufzeichnung, die den Zustand halten
 * @param now liefert die aktuelle Zeit in [System.currentTimeMillis] bei jeder Berechnung
 * @param fallbackTitle Titel für Touren ohne Namen und Ziel
 * @return der jeweils aktuelle Zustand
 */
fun observeTrackWidgetState(
    vehicles: VehicleRepository,
    tours: TourRepository,
    settings: TrackRecordingSettings,
    now: () -> Long,
    fallbackTitle: String,
): Flow<TrackWidgetState> {
    val tracking = combine(
        settings.active,
        settings.tracked,
        settings.recordingStartedAtMillisFlow,
        settings.scheduledResumeAtMillisFlow,
        ::TrackingSnapshot,
    )
    return combine(vehicles.observeCurrentVehicle(), tours.observeTours(), tracking) { vehicle, allTours, snapshot ->
        trackWidgetState(vehicle, allTours, snapshot, now(), fallbackTitle)
    }.distinctUntilChanged()
}
