package app.restvolt.camperlog.widget

import app.restvolt.camperlog.domain.Money
import app.restvolt.camperlog.domain.Station
import app.restvolt.camperlog.domain.StationRepository
import app.restvolt.camperlog.domain.Tour
import app.restvolt.camperlog.domain.TourRepository
import app.restvolt.camperlog.domain.Vehicle
import app.restvolt.camperlog.domain.VehicleRepository
import app.restvolt.camperlog.domain.displayTitle
import app.restvolt.camperlog.domain.overnightCount
import app.restvolt.camperlog.domain.runningTourOf
import app.restvolt.camperlog.domain.totalCosts
import app.restvolt.camperlog.domain.travelDaysBetween
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.time.LocalDate

/** Inhalt des Widgets "Aktuelle Tour". */
sealed interface TourWidgetState {

    /** Eine gezeigte Tour; [distanceKm] ist `null`, solange keine Strecke gespeichert ist. */
    sealed interface Shown : TourWidgetState {
        val tourId: Long
        val title: String
        val nights: Int
        val costs: List<Money>
        val distanceKm: Int?
    }

    /** Die laufende Tour am Reisetag [day] (ab 1). */
    data class Running(
        override val tourId: Long,
        override val title: String,
        override val nights: Int,
        override val costs: List<Money>,
        override val distanceKm: Int?,
        val day: Int,
    ) : Shown

    /** Die zuletzt beendete Tour, solange keine läuft. */
    data class Finished(
        override val tourId: Long,
        override val title: String,
        override val nights: Int,
        override val costs: List<Money>,
        override val distanceKm: Int?,
        val startDate: LocalDate,
        val endDate: LocalDate,
    ) : Shown

    /** Das aktuelle Fahrzeug hat noch keine Tour. */
    data object Empty : TourWidgetState
}

/**
 * Die Tour, die das Widget zeigt: die laufende Tour des Fahrzeugs, sonst seine zuletzt beendete.
 * Demo-Touren und das Demo-Fahrzeug zählen nie.
 *
 * @param vehicle das aktuelle Fahrzeug
 * @param tours alle Touren
 * @return die zu zeigende Tour, oder `null`, wenn das Fahrzeug keine hat
 */
fun widgetTour(vehicle: Vehicle, tours: List<Tour>): Tour? {
    if (vehicle.isDemo) return null
    val ofVehicle = tours.filter { it.vehicleId == vehicle.id && !it.isDemo }
    return ofVehicle.runningTourOf(vehicle.id)
        ?: ofVehicle.filter { it.endDate != null }.maxWithOrNull(compareBy<Tour>({ it.endDate }, { it.startDate }, { it.id }))
}

/**
 * Berechnet den Widget-Inhalt für [tour] ohne Zugriff auf den GPS-Track.
 *
 * @param tour die von [widgetTour] gewählte Tour, oder `null` für [TourWidgetState.Empty]
 * @param stations die Stationen genau dieser Tour
 * @param today heutiges Datum für den Reisetag einer laufenden Tour
 * @param fallbackTitle Titel, wenn die Tour weder Namen noch Ziel hat
 * @return der Zustand zum Rendern
 */
fun tourWidgetState(tour: Tour?, stations: List<Station>, today: LocalDate, fallbackTitle: String): TourWidgetState {
    if (tour == null) return TourWidgetState.Empty
    val title = tour.displayTitle(fallbackTitle)
    val costs = tour.totalCosts(stations)
    val distanceKm = tour.distanceKm.takeIf { it > 0 }
    val endDate = tour.endDate
    return if (endDate == null) {
        TourWidgetState.Running(
            tourId = tour.id,
            title = title,
            nights = stations.overnightCount(),
            costs = costs,
            distanceKm = distanceKm,
            day = travelDaysBetween(tour.startDate, today).toInt().coerceAtLeast(1),
        )
    } else {
        TourWidgetState.Finished(
            tourId = tour.id,
            title = title,
            nights = tour.overnightStays,
            costs = costs,
            distanceKm = distanceKm,
            startDate = tour.startDate,
            endDate = endDate,
        )
    }
}

/**
 * Beobachtet den Widget-Inhalt des aktuellen Fahrzeugs; ein neuer Wert entsteht, wenn sich Fahrzeug,
 * Touren oder die Stationen der gezeigten Tour ändern.
 *
 * @param vehicles liefert das aktuelle Fahrzeug
 * @param tours liefert die Touren
 * @param stations liefert die Stationen der gezeigten Tour
 * @param today liefert das heutige Datum bei jeder Berechnung
 * @param fallbackTitle Titel für Touren ohne Namen und Ziel
 * @return der jeweils aktuelle Zustand
 */
@OptIn(ExperimentalCoroutinesApi::class)
fun observeTourWidgetState(
    vehicles: VehicleRepository,
    tours: TourRepository,
    stations: StationRepository,
    today: () -> LocalDate,
    fallbackTitle: String,
): Flow<TourWidgetState> = combine(vehicles.observeCurrentVehicle(), tours.observeTours(), ::widgetTour)
    .distinctUntilChanged()
    .flatMapLatest { tour ->
        if (tour == null) {
            flowOf(TourWidgetState.Empty)
        } else {
            stations.observeForTour(tour.id).map { tourWidgetState(tour, it, today(), fallbackTitle) }
        }
    }
