package app.restvolt.camperlog.ui.tools

import android.database.SQLException
import app.restvolt.camperlog.domain.LoadCategory
import app.restvolt.camperlog.domain.LoadCheckWeighing
import app.restvolt.camperlog.domain.LoadCheckWeighingInput
import app.restvolt.camperlog.domain.LoadItem
import app.restvolt.camperlog.domain.LoadProfile
import app.restvolt.camperlog.domain.LoadTankKind
import app.restvolt.camperlog.domain.LoadTankSettings
import app.restvolt.camperlog.ui.FakeChecklistRepository
import app.restvolt.camperlog.ui.FakeLoadPlanRepository
import app.restvolt.camperlog.ui.FakeTourRepository
import app.restvolt.camperlog.ui.FakeVehicleRepository
import app.restvolt.camperlog.ui.defaultVehicle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class LoadPlannerCheckWeighingViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.collect(flow: StateFlow<*>) {
        backgroundScope.launch { flow.collect {} }
    }

    private val weighedVehicle = defaultVehicle(id = 1).copy(
        measuredFrontAxleKg = 1000,
        measuredRearAxleKg = 1200,
        measuredEmptyWeightKg = 2150,
        weighingDate = LocalDate.of(2025, 12, 1),
        wheelbaseCm = 350,
        freshWaterTankDl = 1000,
    )

    private val crate = LoadItem(
        id = 5,
        vehicleId = 1,
        name = "Kiste",
        category = LoadCategory.EQUIPMENT,
        massGrams = 20_000,
        quantity = 1,
        positionCm = 100,
        inWeighing = false,
        createdAt = Instant.EPOCH,
        updatedAt = Instant.EPOCH,
    )

    private val tank = LoadTankSettings(vehicleId = 1, kind = LoadTankKind.FRESH_WATER, positionCm = 200, densityGramsPerLitre = 1000, weighingLevelDl = 0)

    private val standard = LoadProfile(id = 1, vehicleId = 1, name = "Standard")
    private val longTrip = LoadProfile(id = 2, vehicleId = 1, name = "Langreise")

    private fun loadPlans(failure: Throwable? = null, checkWeighings: List<LoadCheckWeighing> = emptyList()) = FakeLoadPlanRepository(
        items = listOf(crate),
        profiles = listOf(standard, longTrip),
        tankSettings = listOf(tank),
        checkWeighings = checkWeighings,
        checkWeighingFailure = failure,
    ).also { runBlocking { it.setItemActive(1, 5, true) } }

    private fun viewModel(vehicles: FakeVehicleRepository, plans: FakeLoadPlanRepository) =
        LoadPlannerViewModel(vehicles, plans, FakeChecklistRepository(), FakeTourRepository(), requestedVehicleId = null)

    private val input = LoadCheckWeighingInput(weighedOn = LocalDate.of(2026, 1, 15), totalKg = "2250", note = "Waage Süd")

    @Test
    fun recording_usesTheSelectedProfileAndSnapshotsItsForecast() = runTest(dispatcher) {
        val vehicles = FakeVehicleRepository(listOf(weighedVehicle))
        val plans = loadPlans()
        val viewModel = viewModel(vehicles, plans)
        collect(viewModel.uiState)
        viewModel.selectProfile(1, 1)
        val forecast = checkNotNull(viewModel.uiState.value.forecast)

        viewModel.saveCheckWeighing(input, original = null)

        val stored = viewModel.uiState.value.plan.checkWeighings.single()
        assertEquals(1L, stored.profileId)
        assertEquals("Standard", stored.profileName)
        assertEquals(1L, stored.vehicleId)
        assertEquals(LocalDate.of(2026, 1, 15), stored.weighedOn)
        assertEquals(2250, stored.measuredTotalKg)
        assertEquals("Waage Süd", stored.note)
        assertEquals(2220.0, stored.forecastTotalKg!!, 0.001)
        assertEquals(forecast.totalKg!!, stored.forecastTotalKg!!, 0.0)
        assertEquals(forecast.frontAxleKg!!, stored.forecastFrontAxleKg!!, 0.0)
        assertEquals(forecast.rearAxleKg!!, stored.forecastRearAxleKg!!, 0.0)
    }

    @Test
    fun recording_inAnotherProfileSnapshotsThatProfilesForecast() = runTest(dispatcher) {
        val viewModel = viewModel(FakeVehicleRepository(listOf(weighedVehicle)), loadPlans())
        collect(viewModel.uiState)
        viewModel.selectProfile(1, 2)

        viewModel.saveCheckWeighing(input, original = null)

        val stored = viewModel.uiState.value.plan.checkWeighings.single()
        assertEquals(2L, stored.profileId)
        assertEquals("Langreise", stored.profileName)
        assertEquals(2200.0, stored.forecastTotalKg!!, 0.001)
    }

    @Test
    fun theSnapshotKeepsItsValuesWhenThePlanChangesAfterwards() = runTest(dispatcher) {
        val viewModel = viewModel(FakeVehicleRepository(listOf(weighedVehicle)), loadPlans())
        collect(viewModel.uiState)
        viewModel.selectProfile(1, 1)
        viewModel.saveCheckWeighing(input, original = null)

        viewModel.setItemActive(1, crate, false)

        assertEquals(2200.0, viewModel.uiState.value.forecast!!.totalKg!!, 0.001)
        assertEquals(2220.0, viewModel.uiState.value.plan.checkWeighings.single().forecastTotalKg!!, 0.001)
    }

    @Test
    fun recording_leavesTheBaselineWeighingOfTheVehicleTheItemsAndTheTanksUntouched() = runTest(dispatcher) {
        val vehicles = FakeVehicleRepository(listOf(weighedVehicle))
        val plans = loadPlans()
        val viewModel = viewModel(vehicles, plans)
        collect(viewModel.uiState)
        val itemsBefore = viewModel.uiState.value.plan.items
        val tanksBefore = viewModel.uiState.value.plan.tankSettings

        viewModel.saveCheckWeighing(input.copy(totalKg = "", frontAxleKg = "1050", rearAxleKg = "1210"), original = null)
        viewModel.saveCheckWeighing(input, original = viewModel.uiState.value.plan.checkWeighings.single())

        val vehicle = vehicles.vehicles.single()
        assertEquals(weighedVehicle, vehicle)
        assertEquals(1000, vehicle.measuredFrontAxleKg)
        assertEquals(1200, vehicle.measuredRearAxleKg)
        assertEquals(2150, vehicle.measuredEmptyWeightKg)
        assertEquals(LocalDate.of(2025, 12, 1), vehicle.weighingDate)
        assertEquals(0, vehicles.saveCount)
        assertEquals(itemsBefore, viewModel.uiState.value.plan.items)
        assertEquals(tanksBefore, viewModel.uiState.value.plan.tankSettings)
    }

    @Test
    fun recording_withoutAnyBaselineStoresTheWeighedValuesWithoutAForecast() = runTest(dispatcher) {
        val unweighed = defaultVehicle(id = 1)
        val viewModel = viewModel(FakeVehicleRepository(listOf(unweighed)), loadPlans())
        collect(viewModel.uiState)

        viewModel.saveCheckWeighing(input, original = null)

        val stored = viewModel.uiState.value.plan.checkWeighings.single()
        assertEquals(2250, stored.measuredTotalKg)
        assertNull(stored.forecastTotalKg)
        assertNull(stored.forecastFrontAxleKg)
        assertNull(stored.forecastRearAxleKg)
    }

    @Test
    fun editing_keepsProfileAndSnapshotEvenWhenAnotherProfileIsSelectedNow() = runTest(dispatcher) {
        val viewModel = viewModel(FakeVehicleRepository(listOf(weighedVehicle)), loadPlans())
        collect(viewModel.uiState)
        viewModel.selectProfile(1, 1)
        viewModel.saveCheckWeighing(input, original = null)
        val recorded = viewModel.uiState.value.plan.checkWeighings.single()
        viewModel.selectProfile(1, 2)

        viewModel.saveCheckWeighing(
            LoadCheckWeighingInput(weighedOn = LocalDate.of(2026, 1, 16), frontAxleKg = "1100", rearAxleKg = "1180", note = "korrigiert"),
            original = recorded,
        )

        val edited = viewModel.uiState.value.plan.checkWeighings.single()
        assertEquals(recorded.id, edited.id)
        assertEquals(1L, edited.profileId)
        assertEquals("Standard", edited.profileName)
        assertEquals(recorded.forecastTotalKg, edited.forecastTotalKg)
        assertEquals(recorded.forecastFrontAxleKg, edited.forecastFrontAxleKg)
        assertEquals(recorded.forecastRearAxleKg, edited.forecastRearAxleKg)
        assertEquals(LocalDate.of(2026, 1, 16), edited.weighedOn)
        assertEquals(1100, edited.measuredFrontAxleKg)
        assertEquals(1180, edited.measuredRearAxleKg)
        assertNull(edited.measuredTotalKg)
        assertEquals("korrigiert", edited.note)
    }

    @Test
    fun anInvalidInputIsNotSaved() = runTest(dispatcher) {
        val viewModel = viewModel(FakeVehicleRepository(listOf(weighedVehicle)), loadPlans())
        collect(viewModel.uiState)

        viewModel.saveCheckWeighing(input.copy(totalKg = ""), original = null)
        viewModel.saveCheckWeighing(input.copy(weighedOn = LocalDate.now().plusDays(1)), original = null)

        assertTrue(viewModel.uiState.value.plan.checkWeighings.isEmpty())
        assertNull(viewModel.message.value)
    }

    @Test
    fun deleting_offersUndoAndRestoringBringsTheWeighingBackUnchanged() = runTest(dispatcher) {
        val viewModel = viewModel(FakeVehicleRepository(listOf(weighedVehicle)), loadPlans())
        collect(viewModel.uiState)
        viewModel.saveCheckWeighing(input, original = null)
        val recorded = viewModel.uiState.value.plan.checkWeighings.single()

        viewModel.deleteCheckWeighing(recorded)

        assertTrue(viewModel.uiState.value.plan.checkWeighings.isEmpty())
        assertEquals(LoadPlannerMessage.CheckWeighingDeleted(recorded), viewModel.message.value)

        viewModel.restoreCheckWeighing(recorded)

        assertEquals(listOf(recorded), viewModel.uiState.value.plan.checkWeighings)
    }

    @Test
    fun aDatabaseErrorWhileSavingReportsAFailureInsteadOfCrashing() = runTest(dispatcher) {
        val plans = loadPlans(failure = SQLException("disk full"))
        val viewModel = viewModel(FakeVehicleRepository(listOf(weighedVehicle)), plans)
        collect(viewModel.uiState)

        viewModel.saveCheckWeighing(input, original = null)

        assertEquals(LoadPlannerMessage.CheckWeighingSaveFailed, viewModel.message.value)
        assertTrue(viewModel.uiState.value.plan.checkWeighings.isEmpty())
    }

    @Test
    fun aDatabaseErrorWhileDeletingOrRestoringIsReported() = runTest(dispatcher) {
        val recorded = LoadCheckWeighing(
            id = 9,
            uuid = "check-9",
            vehicleId = 1,
            profileId = 1,
            profileName = "Standard",
            weighedOn = LocalDate.of(2026, 1, 15),
            measuredTotalKg = 2250,
            createdAt = Instant.EPOCH,
            updatedAt = Instant.EPOCH,
        )
        val plans = loadPlans(failure = SQLException("disk full"), checkWeighings = listOf(recorded))
        val viewModel = viewModel(FakeVehicleRepository(listOf(weighedVehicle)), plans)
        collect(viewModel.uiState)

        viewModel.deleteCheckWeighing(recorded)
        assertEquals(LoadPlannerMessage.CheckWeighingDeleteFailed, viewModel.message.value)
        assertEquals(listOf(recorded), viewModel.uiState.value.plan.checkWeighings)

        viewModel.restoreCheckWeighing(recorded)
        assertEquals(LoadPlannerMessage.CheckWeighingSaveFailed, viewModel.message.value)
    }
}
