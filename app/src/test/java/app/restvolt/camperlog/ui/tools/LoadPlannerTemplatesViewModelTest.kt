package app.restvolt.camperlog.ui.tools

import android.database.SQLException
import app.restvolt.camperlog.domain.LOAD_TEMPLATES
import app.restvolt.camperlog.domain.LoadCategory
import app.restvolt.camperlog.domain.LoadProfile
import app.restvolt.camperlog.domain.LoadTemplate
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

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LoadPlannerTemplatesViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val profile = LoadProfile(id = 1, vehicleId = 1, name = "Standard")

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.collect(flow: StateFlow<*>) {
        backgroundScope.launch { flow.collect {} }
    }

    private fun template(key: String): LoadTemplate = LOAD_TEMPLATES.single { it.key == key }

    private fun names(vararg templates: LoadTemplate): Map<String, String> = templates.associate { it.key to "Name ${it.key}" }

    @Test
    fun addTemplates_createsItemsWithCategoryMassAndDefaultsFromTheTemplates() = runTest(dispatcher) {
        val loadPlans = FakeLoadPlanRepository(profiles = listOf(profile))
        val viewModel = LoadPlannerViewModel(FakeVehicleRepository(listOf(defaultVehicle())), loadPlans, FakeChecklistRepository(), FakeTourRepository(), requestedVehicleId = null)
        collect(viewModel.uiState)
        val awning = template("awning")
        val grill = template("grill")
        val adult = template("adult")

        viewModel.addTemplates(1, listOf(awning, grill, adult), names(awning, grill, adult), currentProfileId = 1)

        val items = viewModel.uiState.value.plan.items
        assertEquals(listOf("Name awning", "Name grill", "Name adult"), items.map { it.name })
        assertEquals(listOf(LoadCategory.FIXTURE, LoadCategory.EQUIPMENT, LoadCategory.PERSON), items.map { it.category })
        assertEquals(listOf(30_000L, 10_000L, 75_000L), items.map { it.massGrams })
        assertTrue(items.all { it.quantity == 1 && it.positionCm == null && it.vehicleId == 1L })
        assertEquals(listOf(true, false, false), items.map { it.inWeighing })
        assertEquals(LoadPlannerMessage.TemplatesAdded(3), viewModel.message.value)
    }

    @Test
    fun addTemplates_activatesOnlyTheNotWeighedItemsInTheCurrentProfile() = runTest(dispatcher) {
        val loadPlans = FakeLoadPlanRepository(profiles = listOf(profile))
        val viewModel = LoadPlannerViewModel(FakeVehicleRepository(listOf(defaultVehicle())), loadPlans, FakeChecklistRepository(), FakeTourRepository(), requestedVehicleId = null)
        collect(viewModel.uiState)
        val otherProfileId = loadPlans.saveProfile(LoadProfile(vehicleId = 1, name = "Langreise"))
        val awning = template("awning")
        val grill = template("grill")

        viewModel.addTemplates(1, listOf(awning, grill), names(awning, grill), currentProfileId = 1)

        val plan = viewModel.uiState.value.plan
        val grillId = plan.items.single { it.name == "Name grill" }.id
        assertEquals(1, plan.itemStates.size)
        val state = plan.itemStates.single()
        assertEquals(grillId, state.itemId)
        assertEquals(1L, state.profileId)
        assertTrue(state.active)
        assertTrue(plan.itemStates.none { it.profileId == otherProfileId })
    }

    @Test
    fun addTemplates_writesAllItemsInASingleRepositoryCall() = runTest(dispatcher) {
        val loadPlans = FakeLoadPlanRepository(profiles = listOf(profile))
        val viewModel = LoadPlannerViewModel(FakeVehicleRepository(listOf(defaultVehicle())), loadPlans, FakeChecklistRepository(), FakeTourRepository(), requestedVehicleId = null)
        collect(viewModel.uiState)
        val picked = LOAD_TEMPLATES.take(5)

        viewModel.addTemplates(1, picked, names(*picked.toTypedArray()), currentProfileId = 1)

        assertEquals(1, loadPlans.addItemsCalls)
        assertEquals(5, viewModel.uiState.value.plan.items.size)
    }

    @Test
    fun addTemplates_withoutEntriesDoesNothing() = runTest(dispatcher) {
        val loadPlans = FakeLoadPlanRepository(profiles = listOf(profile))
        val viewModel = LoadPlannerViewModel(FakeVehicleRepository(listOf(defaultVehicle())), loadPlans, FakeChecklistRepository(), FakeTourRepository(), requestedVehicleId = null)
        collect(viewModel.uiState)

        viewModel.addTemplates(1, emptyList(), emptyMap(), currentProfileId = 1)

        assertEquals(0, loadPlans.addItemsCalls)
        assertNull(viewModel.message.value)
    }

    @Test
    fun addTemplates_reportsADatabaseFailureAndKeepsThePlanUnchanged() = runTest(dispatcher) {
        val loadPlans = FakeLoadPlanRepository(profiles = listOf(profile), addItemsFailure = SQLException("disk full"))
        val viewModel = LoadPlannerViewModel(FakeVehicleRepository(listOf(defaultVehicle())), loadPlans, FakeChecklistRepository(), FakeTourRepository(), requestedVehicleId = null)
        collect(viewModel.uiState)
        val grill = template("grill")

        viewModel.addTemplates(1, listOf(grill), names(grill), currentProfileId = 1)

        assertEquals(LoadPlannerMessage.TemplatesAddFailed, viewModel.message.value)
        assertTrue(viewModel.uiState.value.plan.items.isEmpty())
    }
}
