package app.restvolt.camperlog.ui.tools

import app.restvolt.camperlog.domain.Checklist
import app.restvolt.camperlog.domain.ChecklistItem
import app.restvolt.camperlog.domain.LoadCategory
import app.restvolt.camperlog.domain.LoadItem
import app.restvolt.camperlog.domain.LoadProfile
import app.restvolt.camperlog.domain.Tour
import app.restvolt.camperlog.domain.TourType
import app.restvolt.camperlog.ui.FakeChecklistRepository
import app.restvolt.camperlog.ui.FakeLoadPlanRepository
import app.restvolt.camperlog.ui.FakeTourRepository
import app.restvolt.camperlog.ui.FakeVehicleRepository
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LoadPlannerChecklistViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()

    private val profile = LoadProfile(id = 1, vehicleId = 1, name = "Langreise")

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.collect(flow: StateFlow<*>) {
        backgroundScope.launch { flow.collect {} }
    }

    private fun item(id: Long, name: String, quantity: Int = 1, inWeighing: Boolean = true) = LoadItem(
        id = id,
        vehicleId = 1,
        name = name,
        category = LoadCategory.EQUIPMENT,
        massGrams = 1_000,
        quantity = quantity,
        inWeighing = inWeighing,
        createdAt = Instant.EPOCH,
        updatedAt = Instant.EPOCH,
    )

    private fun tour(id: Long, endDate: LocalDate? = null, isDemo: Boolean = false) = Tour(
        id = id,
        vehicleId = 1,
        startDate = LocalDate.of(2026, 7, 1),
        endDate = endDate,
        destination = "Lofoten",
        tourType = TourType.VACATION,
        travelDays = 0,
        overnightStays = 0,
        distanceKm = 0,
        costs = emptyList(),
        notes = "",
        mapLink = null,
        createdAt = Instant.EPOCH,
        updatedAt = Instant.EPOCH,
        isDemo = isDemo,
    )

    private fun checklist(id: Long, tourId: Long? = null, checked: Boolean = false) = Checklist(
        id = id,
        vehicleId = 1,
        tourId = tourId,
        title = "Langreise",
        items = listOf(ChecklistItem("Grill", checked)),
        createdAt = Instant.EPOCH,
        updatedAt = Instant.EPOCH,
    )

    private fun TestScope.viewModel(
        checklists: FakeChecklistRepository = FakeChecklistRepository(),
        tours: FakeTourRepository = FakeTourRepository(),
        items: List<LoadItem> = listOf(item(1, "Grill"), item(2, "Fahrrad", quantity = 2)),
    ): LoadPlannerViewModel {
        val loadPlans = FakeLoadPlanRepository(items = items, profiles = listOf(profile))
        val viewModel = LoadPlannerViewModel(FakeVehicleRepository(listOf(defaultVehicle())), loadPlans, checklists, tours, requestedVehicleId = null)
        collect(viewModel.uiState)
        return viewModel
    }

    private val format: (Int, String) -> String = { quantity, name -> "$quantity \u00d7 $name" }

    @Test
    fun startChecklist_withARunningTour_savesItInThatTourAndAnnouncesIt() = runTest(dispatcher) {
        val checklists = FakeChecklistRepository()
        val viewModel = viewModel(checklists, FakeTourRepository(listOf(tour(id = 7))))

        viewModel.startChecklist(profile, format)

        val saved = checklists.checklists.single()
        assertEquals("Langreise", saved.title)
        assertEquals(7L, saved.tourId)
        assertEquals(listOf("2 × Fahrrad", "Grill"), saved.items.map(ChecklistItem::text))
        assertEquals(StartedProfileChecklist(saved.id, vehicleId = 1, tourId = 7), viewModel.startedChecklist.value)
    }

    @Test
    fun startChecklist_withoutARunningTour_savesItWithoutATour() = runTest(dispatcher) {
        val checklists = FakeChecklistRepository()
        val viewModel = viewModel(checklists, FakeTourRepository(listOf(tour(id = 7, endDate = LocalDate.of(2026, 7, 9)))))

        viewModel.startChecklist(profile, format)

        assertNull(checklists.checklists.single().tourId)
        assertNull(viewModel.startedChecklist.value?.tourId)
    }

    @Test
    fun startChecklist_ignoresARunningDemoTour() = runTest(dispatcher) {
        val checklists = FakeChecklistRepository()
        val viewModel = viewModel(checklists, FakeTourRepository(listOf(tour(id = 7, isDemo = true))))

        viewModel.startChecklist(profile, format)

        assertNull(checklists.checklists.single().tourId)
    }

    @Test
    fun startChecklist_reopensAnIncompleteChecklistWithTheSameTitleInsteadOfSavingAgain() = runTest(dispatcher) {
        val checklists = FakeChecklistRepository(listOf(checklist(id = 5)))
        val viewModel = viewModel(checklists)

        viewModel.startChecklist(profile, format)

        assertEquals(1, checklists.checklists.size)
        assertEquals(StartedProfileChecklist(5, vehicleId = 1, tourId = null), viewModel.startedChecklist.value)
    }

    @Test
    fun startChecklist_reopensTheOneInTheRunningTour() = runTest(dispatcher) {
        val checklists = FakeChecklistRepository(listOf(checklist(id = 5), checklist(id = 6, tourId = 7)))
        val viewModel = viewModel(checklists, FakeTourRepository(listOf(tour(id = 7))))

        viewModel.startChecklist(profile, format)

        assertEquals(2, checklists.checklists.size)
        assertEquals(StartedProfileChecklist(6, vehicleId = 1, tourId = 7), viewModel.startedChecklist.value)
    }

    @Test
    fun startChecklist_startsANewOneWhenTheSameTitleIsAlreadyComplete() = runTest(dispatcher) {
        val checklists = FakeChecklistRepository(listOf(checklist(id = 5, checked = true)))
        val viewModel = viewModel(checklists)

        viewModel.startChecklist(profile, format)

        assertEquals(2, checklists.checklists.size)
        assertTrue(viewModel.startedChecklist.value!!.checklistId != 5L)
    }

    @Test
    fun startChecklist_withoutActiveItems_doesNothing() = runTest(dispatcher) {
        val checklists = FakeChecklistRepository()
        val viewModel = viewModel(checklists, items = listOf(item(1, "Grill", inWeighing = false)))

        viewModel.startChecklist(profile, format)

        assertTrue(checklists.checklists.isEmpty())
        assertNull(viewModel.startedChecklist.value)
        assertNull(viewModel.message.value)
    }

    @Test
    fun startChecklist_reportsADatabaseFailure() = runTest(dispatcher) {
        val checklists = FakeChecklistRepository().apply { failSaves = true }
        val viewModel = viewModel(checklists)

        viewModel.startChecklist(profile, format)

        assertEquals(LoadPlannerMessage.ChecklistStartFailed, viewModel.message.value)
        assertNull(viewModel.startedChecklist.value)
    }

    @Test
    fun onChecklistStartHandled_clearsTheAnnouncement() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.startChecklist(profile, format)

        viewModel.onChecklistStartHandled()

        assertNull(viewModel.startedChecklist.value)
    }
}
