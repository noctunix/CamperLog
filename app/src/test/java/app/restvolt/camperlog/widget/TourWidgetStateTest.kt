package app.restvolt.camperlog.widget

import app.restvolt.camperlog.domain.CostCategory
import app.restvolt.camperlog.domain.EUR
import app.restvolt.camperlog.domain.Money
import app.restvolt.camperlog.domain.Station
import app.restvolt.camperlog.domain.StationCost
import app.restvolt.camperlog.domain.StationType
import app.restvolt.camperlog.domain.Tour
import app.restvolt.camperlog.domain.TourType
import app.restvolt.camperlog.domain.Vehicle
import app.restvolt.camperlog.ui.FakeStationRepository
import app.restvolt.camperlog.ui.FakeTourRepository
import app.restvolt.camperlog.ui.FakeVehicleRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.util.Currency

class TourWidgetStateTest {

    private val today = LocalDate.of(2026, 7, 10)
    private val nok = Currency.getInstance("NOK")
    private val vehicle = Vehicle(id = 1, uuid = "v1", name = "Bulli", createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH)

    @Test
    fun runningTourShowsDayNightsCostsAndStoredDistance() {
        val running = tour(id = 5, start = LocalDate.of(2026, 7, 8), end = null, name = "Lofoten", distanceKm = 120, overnightStays = 99, costs = listOf(Money(10_00, EUR)))
        val stations = listOf(
            station(5, nights = 2, costs = listOf(Money(50_00, EUR), Money(300_00, nok))),
            station(5, nights = null),
            station(5, type = StationType.SIGHT, nights = 7),
        )

        val state = tourWidgetState(running, stations, today, "Tour")

        assertEquals(
            TourWidgetState.Running(
                tourId = 5,
                title = "Lofoten",
                nights = 3,
                costs = listOf(Money(60_00, EUR), Money(300_00, nok)),
                distanceKm = 120,
                day = 3,
            ),
            state,
        )
    }

    @Test
    fun runningTourStartingTodayIsDayOneAndAFutureStartNeverGoesBelowOne() {
        val startsToday = tour(id = 1, start = today, end = null)
        val startsLater = tour(id = 2, start = today.plusDays(3), end = null)

        assertEquals(1, (tourWidgetState(startsToday, emptyList(), today, "Tour") as TourWidgetState.Running).day)
        assertEquals(1, (tourWidgetState(startsLater, emptyList(), today, "Tour") as TourWidgetState.Running).day)
    }

    @Test
    fun finishedTourUsesStoredNightsAndOmitsAZeroDistance() {
        val finished = tour(id = 2, start = LocalDate.of(2026, 6, 1), end = LocalDate.of(2026, 6, 9), destination = "Harz", overnightStays = 8, distanceKm = 0)

        val state = tourWidgetState(finished, listOf(station(2, nights = 20)), today, "Tour")

        assertEquals(
            TourWidgetState.Finished(
                tourId = 2,
                title = "Harz",
                nights = 8,
                costs = emptyList(),
                distanceKm = null,
                startDate = LocalDate.of(2026, 6, 1),
                endDate = LocalDate.of(2026, 6, 9),
            ),
            state,
        )
    }

    @Test
    fun tourWithoutNameAndDestinationUsesTheFallbackTitle() {
        val state = tourWidgetState(tour(id = 1, start = today, end = null), emptyList(), today, "Tour") as TourWidgetState.Shown

        assertEquals("Tour", state.title)
    }

    @Test
    fun noTourIsEmpty() {
        assertEquals(TourWidgetState.Empty, tourWidgetState(null, emptyList(), today, "Tour"))
    }

    @Test
    fun runningTourWinsOverNewerFinishedOnes() {
        val tours = listOf(
            tour(id = 1, start = LocalDate.of(2026, 5, 1), end = null),
            tour(id = 2, start = LocalDate.of(2026, 6, 1), end = LocalDate.of(2026, 6, 5)),
        )

        assertEquals(1L, widgetTour(vehicle, tours)?.id)
    }

    @Test
    fun withoutARunningTourTheLatestEndedTourOfTheVehicleIsShown() {
        val tours = listOf(
            tour(id = 1, start = LocalDate.of(2026, 5, 1), end = LocalDate.of(2026, 5, 20)),
            tour(id = 2, start = LocalDate.of(2026, 6, 1), end = LocalDate.of(2026, 6, 5)),
            tour(id = 3, start = LocalDate.of(2026, 3, 1), end = LocalDate.of(2026, 3, 5)),
            tour(id = 4, vehicleId = 2, start = LocalDate.of(2026, 7, 1), end = LocalDate.of(2026, 7, 2)),
        )

        assertEquals(2L, widgetTour(vehicle, tours)?.id)
    }

    @Test
    fun demoToursAndOtherVehiclesAreIgnored() {
        val tours = listOf(
            tour(id = 1, start = LocalDate.of(2026, 7, 1), end = null, isDemo = true),
            tour(id = 2, start = LocalDate.of(2026, 7, 1), end = LocalDate.of(2026, 7, 3), isDemo = true),
            tour(id = 3, vehicleId = 2, start = LocalDate.of(2026, 7, 1), end = null),
        )

        assertNull(widgetTour(vehicle, tours))
        assertNull(widgetTour(vehicle, emptyList()))
    }

    @Test
    fun demoVehicleShowsNothing() {
        val demoVehicle = vehicle.copy(isDemo = true)

        assertNull(widgetTour(demoVehicle, listOf(tour(id = 1, start = today, end = null))))
    }

    @Test
    fun observedStateFollowsTheCurrentVehicleAndItsStations() = runTest {
        val other = vehicle.copy(id = 2, uuid = "v2", name = "Zweiter")
        val tours = FakeTourRepository(
            listOf(
                tour(id = 1, start = LocalDate.of(2026, 7, 8), end = null, destination = "Eins"),
                tour(id = 2, vehicleId = 2, start = LocalDate.of(2026, 7, 9), end = null, destination = "Zwei"),
            ),
        )
        val stations = FakeStationRepository(listOf(station(2, nights = 4)))
        val vehicles = FakeVehicleRepository(initial = listOf(vehicle, other), currentVehicleId = 2)

        val state = observeTourWidgetState(vehicles, tours, stations, { today }, "Tour").first()

        assertEquals(TourWidgetState.Running(tourId = 2, title = "Zwei", nights = 4, costs = emptyList(), distanceKm = null, day = 2), state)
    }

    private fun tour(
        id: Long,
        start: LocalDate,
        end: LocalDate?,
        vehicleId: Long = 1,
        name: String = "",
        destination: String = "",
        overnightStays: Int = 0,
        distanceKm: Int = 0,
        costs: List<Money> = emptyList(),
        isDemo: Boolean = false,
    ) = Tour(
        id = id,
        vehicleId = vehicleId,
        startDate = start,
        endDate = end,
        name = name,
        destination = destination,
        tourType = TourType.VACATION,
        travelDays = 0,
        overnightStays = overnightStays,
        distanceKm = distanceKm,
        costs = costs,
        notes = "",
        mapLink = null,
        createdAt = Instant.EPOCH,
        updatedAt = Instant.EPOCH,
        isDemo = isDemo,
    )

    private fun station(
        tourId: Long,
        type: StationType = StationType.OVERNIGHT,
        nights: Int? = null,
        costs: List<Money> = emptyList(),
    ) = Station(
        vehicleId = 1,
        tourId = tourId,
        type = type,
        date = today,
        nights = nights,
        costs = costs.map { StationCost(CostCategory.PITCH, it) },
        createdAt = Instant.EPOCH,
        updatedAt = Instant.EPOCH,
    )
}
