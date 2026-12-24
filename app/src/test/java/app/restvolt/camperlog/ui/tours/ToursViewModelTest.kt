package app.restvolt.camperlog.ui.tours

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.restvolt.camperlog.domain.ChecklistTemplate
import app.restvolt.camperlog.domain.CostCategory
import app.restvolt.camperlog.domain.CountryLookupRepository
import app.restvolt.camperlog.domain.EUR
import app.restvolt.camperlog.domain.Money
import app.restvolt.camperlog.domain.Station
import app.restvolt.camperlog.domain.StationCost
import app.restvolt.camperlog.domain.StationType
import app.restvolt.camperlog.domain.Tour
import app.restvolt.camperlog.domain.TourType
import app.restvolt.camperlog.ui.FakeChecklistRepository
import app.restvolt.camperlog.ui.FakeChecklistTemplateRepository
import app.restvolt.camperlog.ui.FakeCountryLookupRepository
import app.restvolt.camperlog.ui.FakeStationRepository
import app.restvolt.camperlog.ui.FakeTourRepository
import app.restvolt.camperlog.ui.FakeTrackRepository
import app.restvolt.camperlog.ui.FakeVehicleRepository
import app.restvolt.camperlog.ui.VehicleScopeSettings
import app.restvolt.camperlog.ui.checklists.ChecklistShortcutSettings
import app.restvolt.camperlog.ui.defaultVehicle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.util.Currency

/**
 * Deckt den Fahrzeugfilter der Tourenliste ab: Touren dürfen nie unter einem Fahrzeug erscheinen,
 * dem sie nicht wirklich zugeordnet sind, auch wenn Fahrzeugliste und aktuelles Fahrzeug aus
 * getrennten Datenquellen (Room-Flows) kommen und zu unterschiedlichen Zeitpunkten aktualisieren.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ToursViewModelTest {

    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val dispatcher = UnconfinedTestDispatcher()
    private val nok = Currency.getInstance("NOK")

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    /** Startet die Sammlung des `WhileSubscribed`-Zustands, damit [StateFlow.value] im Test aktuell ist. */
    private fun TestScope.collect(flow: StateFlow<*>) {
        backgroundScope.launch { flow.collect {} }
    }

    private fun viewModel(
        vehicles: FakeVehicleRepository,
        tours: FakeTourRepository,
        checklistTemplates: FakeChecklistTemplateRepository = FakeChecklistTemplateRepository(),
        checklists: FakeChecklistRepository = FakeChecklistRepository(),
        shortcutSettings: ChecklistShortcutSettings = ChecklistShortcutSettings(context),
        stations: FakeStationRepository = FakeStationRepository(),
        countryLookup: CountryLookupRepository = FakeCountryLookupRepository(),
        cardSettings: TourCardSettings = TourCardSettings(context),
    ) = ToursViewModel(
        tours,
        vehicles,
        stations,
        FakeTrackRepository(),
        VehicleScopeSettings(context),
        checklistTemplates,
        checklists,
        shortcutSettings,
        cardSettings,
        countryLookup,
        computeDispatcher = dispatcher,
    )

    @Test
    fun addingANewVehicleLeavesTheCurrentVehiclesToursUntouched() = runTest(dispatcher) {
        val hannes = defaultVehicle(id = 1, name = "Hannes")
        val vehicles = FakeVehicleRepository(listOf(hannes), currentVehicleId = 1)
        val tours = FakeTourRepository(listOf(tour(id = 1, vehicleId = 1), tour(id = 2, vehicleId = 1), runningTour(id = 3, vehicleId = 1)))
        val viewModel = viewModel(vehicles, tours)
        collect(viewModel.uiState)

        val before = viewModel.uiState.value.tours.map { it.id }.toSet()
        assertEquals(setOf(1L, 2L, 3L), before)

        // Entspricht dem gemeldeten Ablauf: ein neues Fahrzeug kommt dazu, ohne dass das aktuelle
        // Fahrzeug wechselt - die Fahrzeugliste und die Auswahl kommen aus getrennten Flows.
        vehicles.save(defaultVehicle(id = 0, name = "Audi"))

        val after = viewModel.uiState.value
        assertEquals(1L, after.currentVehicleId)
        assertEquals(setOf(1L, 2L, 3L), after.tours.map { it.id }.toSet())
        assertEquals(3, after.tours.count { it.vehicleId == 1L })
    }

    @Test
    fun finishingARunningTourRightAfterAddingAVehicleKeepsItUnderItsOwnVehicle() = runTest(dispatcher) {
        val hannes = defaultVehicle(id = 1, name = "Hannes")
        val vehicles = FakeVehicleRepository(listOf(hannes), currentVehicleId = 1)
        val tours = FakeTourRepository(listOf(tour(id = 1, vehicleId = 1), runningTour(id = 2, vehicleId = 1)))
        val viewModel = viewModel(vehicles, tours)
        collect(viewModel.uiState)

        val audiId = vehicles.save(defaultVehicle(id = 0, name = "Audi"))
        viewModel.finish(checkNotNull(tours.tours.firstOrNull { it.id == 2L }), LocalDate.of(2026, 7, 10))

        assertEquals(1L, checkNotNull(tours.tours.firstOrNull { it.id == 1L }).vehicleId)
        assertEquals(1L, checkNotNull(tours.tours.firstOrNull { it.id == 2L }).vehicleId)
        assertEquals(0, tours.tours.count { it.vehicleId == audiId })
    }

    @Test
    fun pinnedTemplatesExposesOnlyTemplatesMarkedPinned() = runTest(dispatcher) {
        val hannes = defaultVehicle(id = 1, name = "Hannes")
        val vehicles = FakeVehicleRepository(listOf(hannes), currentVehicleId = 1)
        val templates = FakeChecklistTemplateRepository(
            listOf(template(id = 1, name = "Abfahrt", pinned = true), template(id = 2, name = "Ankunft", pinned = false)),
        )
        val viewModel = viewModel(vehicles, FakeTourRepository(), templates)
        collect(viewModel.uiState)

        assertEquals(listOf("Abfahrt"), viewModel.uiState.value.pinnedTemplates.map { it.name })
    }

    @Test
    fun startPinnedChecklistAttachesItToTheCurrentVehiclesRunningTour() = runTest(dispatcher) {
        val hannes = defaultVehicle(id = 1, name = "Hannes")
        val vehicles = FakeVehicleRepository(listOf(hannes), currentVehicleId = 1)
        val tours = FakeTourRepository(listOf(runningTour(id = 5, vehicleId = 1)))
        val templates = FakeChecklistTemplateRepository(listOf(template(id = 1, name = "Abfahrt", pinned = true)))
        val checklists = FakeChecklistRepository()
        val shortcutSettings = ChecklistShortcutSettings(context)
        val viewModel = viewModel(vehicles, tours, templates, checklists, shortcutSettings)
        collect(viewModel.uiState)

        viewModel.startPinnedChecklist(viewModel.uiState.value.pinnedTemplates.single())

        val started = checklists.checklists.single()
        assertEquals(1L, started.vehicleId)
        assertEquals(5L, started.tourId)
        assertEquals(started.id, viewModel.startedChecklistId.value)
        assertEquals(1L, shortcutSettings.values.value.lastUsedTemplateId)
    }

    private fun cardViewModel(
        tours: List<Tour>,
        stations: List<Station> = emptyList(),
        countryLookup: CountryLookupRepository = FakeCountryLookupRepository(),
        vararg metrics: TourCardMetric,
    ): ToursViewModel {
        val cardSettings = TourCardSettings(context)
        metrics.forEach { cardSettings.setEnabled(it, true) }
        val vehicles = FakeVehicleRepository(listOf(defaultVehicle(id = 1, name = "Hannes")), currentVehicleId = 1)
        return viewModel(vehicles, FakeTourRepository(tours), stations = FakeStationRepository(stations), countryLookup = countryLookup, cardSettings = cardSettings)
    }

    private fun station(
        id: Long,
        tourId: Long,
        type: StationType = StationType.OVERNIGHT,
        nights: Int? = null,
        costs: List<StationCost> = emptyList(),
        latitude: Double? = null,
        longitude: Double? = null,
    ) = Station(
        id = id,
        vehicleId = 1,
        tourId = tourId,
        type = type,
        date = LocalDate.of(2026, 7, 2),
        nights = nights,
        costs = costs,
        latitude = latitude,
        longitude = longitude,
        createdAt = Instant.EPOCH,
        updatedAt = Instant.EPOCH,
    )

    @Test
    fun nightsOfAFinishedTourComeFromItsStoredValueNotFromItsStations() = runTest(dispatcher) {
        val stations = listOf(station(1, tourId = 1, nights = 5))
        val viewModel = cardViewModel(listOf(tour(id = 1, vehicleId = 1)), stations)
        collect(viewModel.uiState)

        assertEquals(2, viewModel.uiState.value.cardStats.getValue(1).nights)
    }

    @Test
    fun nightsOfARunningTourSumItsOvernightStationsAndCountMissingNightsAsOne() = runTest(dispatcher) {
        val stations = listOf(
            station(1, tourId = 1, nights = 2),
            station(2, tourId = 1, nights = null),
            station(3, tourId = 1, type = StationType.SIGHT, nights = 9),
        )
        val viewModel = cardViewModel(listOf(runningTour(id = 1, vehicleId = 1)), stations)
        collect(viewModel.uiState)

        assertEquals(3, viewModel.uiState.value.cardStats.getValue(1).nights)
    }

    @Test
    fun costsAddManualTourCostsAndStationCostsPerCurrency() = runTest(dispatcher) {
        val stations = listOf(
            station(1, tourId = 1, costs = listOf(StationCost(CostCategory.PITCH, Money(2_500, EUR)))),
            station(2, tourId = 1, costs = listOf(StationCost(CostCategory.FERRY, Money(10_000, nok)))),
            station(3, tourId = 2, costs = listOf(StationCost(CostCategory.PITCH, Money(3_000, EUR)))),
        )
        val tours = listOf(tour(id = 1, vehicleId = 1).copy(costs = listOf(Money(1_000, EUR))), tour(id = 2, vehicleId = 1))
        val viewModel = cardViewModel(tours, stations)
        collect(viewModel.uiState)

        val stats = viewModel.uiState.value.cardStats
        assertEquals(listOf(Money(3_500, EUR), Money(10_000, nok)), stats.getValue(1).costs)
        assertEquals(listOf(Money(3_000, EUR)), stats.getValue(2).costs)
    }

    @Test
    fun countriesAreEmptyUnlessTheFieldIsEnabled() = runTest(dispatcher) {
        val stations = listOf(station(1, tourId = 1, latitude = 60.0, longitude = 10.0))
        val lookup = CountingCountryLookup(mapOf((60.0 to 10.0) to "NO"))
        val viewModel = cardViewModel(listOf(tour(id = 1, vehicleId = 1)), stations, lookup)
        collect(viewModel.uiState)

        assertEquals(emptySet<String>(), viewModel.uiState.value.cardStats.getValue(1).countries)
        assertEquals(0, lookup.calls)
    }

    @Test
    fun countriesCombineDetectedAndManualAdjustmentsLikeTheDetailPage() = runTest(dispatcher) {
        val stations = listOf(
            station(1, tourId = 1, latitude = 60.0, longitude = 10.0),
            station(2, tourId = 1, latitude = 59.0, longitude = 18.0),
        )
        val lookup = CountingCountryLookup(mapOf((60.0 to 10.0) to "NO", (59.0 to 18.0) to "SE"))
        val tours = listOf(tour(id = 1, vehicleId = 1).copy(manualCountriesAdded = setOf("DK"), manualCountriesRemoved = setOf("SE")))
        val viewModel = cardViewModel(tours, stations, lookup, TourCardMetric.COUNTRIES)
        collect(viewModel.uiState)

        assertEquals(setOf("NO", "DK"), viewModel.uiState.value.cardStats.getValue(1).countries)
    }

    @Test
    fun countriesAreNotDetectedAgainWhileTheStationsStayTheSame() = runTest(dispatcher) {
        val stations = listOf(station(1, tourId = 1, latitude = 60.0, longitude = 10.0))
        val lookup = CountingCountryLookup(mapOf((60.0 to 10.0) to "NO"))
        val viewModel = cardViewModel(listOf(tour(id = 1, vehicleId = 1)), stations, lookup, TourCardMetric.COUNTRIES)
        collect(viewModel.uiState)
        assertEquals(1, lookup.calls)

        viewModel.onQueryChange("Ziel")
        viewModel.onYearSelected(2026)

        assertEquals(1, lookup.calls)
        assertEquals(setOf("NO"), viewModel.uiState.value.cardStats.getValue(1).countries)
    }

    @Test
    fun countriesAreDetectedAgainAfterAStationChanged() = runTest(dispatcher) {
        val stationRepository = FakeStationRepository(listOf(station(1, tourId = 1, latitude = 60.0, longitude = 10.0)))
        val lookup = CountingCountryLookup(mapOf((60.0 to 10.0) to "NO", (59.0 to 18.0) to "SE"))
        val cardSettings = TourCardSettings(context).also { it.setEnabled(TourCardMetric.COUNTRIES, true) }
        val vehicles = FakeVehicleRepository(listOf(defaultVehicle(id = 1, name = "Hannes")), currentVehicleId = 1)
        val viewModel = viewModel(vehicles, FakeTourRepository(listOf(tour(id = 1, vehicleId = 1))), stations = stationRepository, countryLookup = lookup, cardSettings = cardSettings)
        collect(viewModel.uiState)

        stationRepository.save(station(2, tourId = 1, latitude = 59.0, longitude = 18.0))

        assertEquals(setOf("NO", "SE"), viewModel.uiState.value.cardStats.getValue(1).countries)
    }

    @Test
    fun cardMetricsFollowTheSettings() = runTest(dispatcher) {
        val cardSettings = TourCardSettings(context)
        val vehicles = FakeVehicleRepository(listOf(defaultVehicle(id = 1, name = "Hannes")), currentVehicleId = 1)
        val viewModel = viewModel(vehicles, FakeTourRepository(listOf(tour(id = 1, vehicleId = 1))), cardSettings = cardSettings)
        collect(viewModel.uiState)
        assertEquals(DEFAULT_TOUR_CARD_METRICS, viewModel.uiState.value.cardMetrics)

        cardSettings.setEnabled(TourCardMetric.DISTANCE, true)

        assertEquals(DEFAULT_TOUR_CARD_METRICS + TourCardMetric.DISTANCE, viewModel.uiState.value.cardMetrics)
    }

    private class CountingCountryLookup(private val codes: Map<Pair<Double, Double>, String>) : CountryLookupRepository {
        var calls = 0
            private set

        override suspend fun countryAt(latitude: Double, longitude: Double): String? {
            calls++
            return codes[latitude to longitude]
        }
    }

    private fun template(id: Long, name: String, pinned: Boolean) =
        ChecklistTemplate(id = id, name = name, pinned = pinned, createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH)

    private fun tour(id: Long, vehicleId: Long) = Tour(
        id = id,
        vehicleId = vehicleId,
        startDate = LocalDate.of(2026, 7, 1),
        endDate = LocalDate.of(2026, 7, 3),
        destination = "Ziel $id",
        tourType = TourType.WEEKEND,
        travelDays = 3,
        overnightStays = 2,
        distanceKm = 100,
        costs = emptyList(),
        notes = "",
        mapLink = null,
        createdAt = Instant.EPOCH,
        updatedAt = Instant.EPOCH,
    )

    private fun runningTour(id: Long, vehicleId: Long) = tour(id, vehicleId).copy(endDate = null, travelDays = 0, overnightStays = 0, distanceKm = 0)
}
