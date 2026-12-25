package app.restvolt.camperlog.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import app.restvolt.camperlog.domain.LoadCategory
import app.restvolt.camperlog.domain.LoadCheckWeighing
import app.restvolt.camperlog.domain.LoadItem
import app.restvolt.camperlog.domain.LoadProfile
import app.restvolt.camperlog.domain.LoadProfileItemState
import app.restvolt.camperlog.ui.theme.CamperLogTheme
import app.restvolt.camperlog.ui.tools.LoadPlannerScreen
import app.restvolt.camperlog.ui.tools.LoadPlannerViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate

/**
 * Abläufe des Beladungsplaners direkt auf [LoadPlannerScreen], nicht über den vollen
 * Navigationsbaum: Dort kommt Robolectric mit einem Formulardialog über der vollen Reiter-Seite
 * nicht verlässlich zur Ruhe, siehe CountryPickerTest.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "de-rDE-w411dp-h891dp-xxhdpi")
class LoadPlannerFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun togglingAnItemWithAPosition_changesTheRearAxleValue_andTogglingItOffRevertsIt() {
        val vehicle = defaultVehicle(name = "Camper").copy(
            measuredFrontAxleKg = 1000,
            measuredRearAxleKg = 500,
            wheelbaseCm = 300,
        )
        val item = LoadItem(
            id = 5,
            vehicleId = 1,
            name = "Grill",
            category = LoadCategory.EQUIPMENT,
            massGrams = 50_000,
            quantity = 1,
            positionCm = 300,
            inWeighing = false,
            createdAt = Instant.EPOCH,
            updatedAt = Instant.EPOCH,
        )
        val loadPlans = FakeLoadPlanRepository(items = listOf(item), profiles = listOf(LoadProfile(id = 1, vehicleId = 1, name = "Standard")))
        val viewModel = LoadPlannerViewModel(FakeVehicleRepository(listOf(vehicle)), loadPlans, FakeChecklistRepository(), FakeTourRepository(), requestedVehicleId = null)
        compose.setContent {
            CamperLogTheme {
                LoadPlannerScreen(
                    viewModel = viewModel,
                    onBack = {},
                    onEditVehicle = {},
                    onOpenChecklist = { _, _, _ -> },
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("500 kg").assertExists()

        compose.onNodeWithContentDescription("Grill in diesem Profil aktiv").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("550 kg").assertExists()
        compose.onNodeWithText("500 kg").assertDoesNotExist()

        compose.onNodeWithContentDescription("Grill in diesem Profil aktiv").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("500 kg").assertExists()
        compose.onNodeWithText("550 kg").assertDoesNotExist()
    }

    @Test
    fun sideView_contentDescriptionReflectsTheRearAxleChangeAfterToggling() {
        val vehicle = defaultVehicle(name = "Camper").copy(
            measuredFrontAxleKg = 1000,
            measuredRearAxleKg = 500,
            wheelbaseCm = 300,
        )
        val item = LoadItem(
            id = 5,
            vehicleId = 1,
            name = "Grill",
            category = LoadCategory.EQUIPMENT,
            massGrams = 50_000,
            quantity = 1,
            positionCm = 300,
            inWeighing = false,
            createdAt = Instant.EPOCH,
            updatedAt = Instant.EPOCH,
        )
        val loadPlans = FakeLoadPlanRepository(items = listOf(item), profiles = listOf(LoadProfile(id = 1, vehicleId = 1, name = "Standard")))
        val viewModel = LoadPlannerViewModel(FakeVehicleRepository(listOf(vehicle)), loadPlans, FakeChecklistRepository(), FakeTourRepository(), requestedVehicleId = null)
        compose.setContent {
            CamperLogTheme {
                LoadPlannerScreen(viewModel = viewModel, onBack = {}, onEditVehicle = {}, onOpenChecklist = { _, _, _ -> })
            }
        }
        compose.waitForIdle()

        compose.onNodeWithContentDescription("hinten 500 kg", substring = true).assertExists()

        compose.onNodeWithContentDescription("Grill in diesem Profil aktiv").performClick()
        compose.waitForIdle()

        compose.onNodeWithContentDescription("hinten 550 kg", substring = true).assertExists()
    }

    @Test
    fun sideView_offersAPlacementChipForAnActiveItemWithoutAPosition() {
        val vehicle = defaultVehicle(name = "Camper").copy(
            measuredFrontAxleKg = 1000,
            measuredRearAxleKg = 500,
            wheelbaseCm = 300,
        )
        val item = LoadItem(
            id = 5,
            vehicleId = 1,
            name = "Grill",
            category = LoadCategory.EQUIPMENT,
            massGrams = 50_000,
            quantity = 1,
            positionCm = null,
            inWeighing = false,
            createdAt = Instant.EPOCH,
            updatedAt = Instant.EPOCH,
        )
        val loadPlans = FakeLoadPlanRepository(
            items = listOf(item),
            profiles = listOf(LoadProfile(id = 1, vehicleId = 1, name = "Standard")),
            itemStates = listOf(LoadProfileItemState(profileId = 1, itemId = 5, active = true)),
        )
        val viewModel = LoadPlannerViewModel(FakeVehicleRepository(listOf(vehicle)), loadPlans, FakeChecklistRepository(), FakeTourRepository(), requestedVehicleId = null)
        compose.setContent {
            CamperLogTheme {
                LoadPlannerScreen(viewModel = viewModel, onBack = {}, onEditVehicle = {}, onOpenChecklist = { _, _, _ -> })
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("Platzieren: Grill").assertExists()
    }

    @Test
    fun emptyPlan_offersTemplates_andAddingTwoShowsThemWithTheirTypicalMasses() {
        val loadPlans = FakeLoadPlanRepository()
        val viewModel = LoadPlannerViewModel(FakeVehicleRepository(listOf(defaultVehicle(name = "Camper"))), loadPlans, FakeChecklistRepository(), FakeTourRepository(), requestedVehicleId = null)
        compose.setContent {
            CamperLogTheme {
                LoadPlannerScreen(viewModel = viewModel, onBack = {}, onEditVehicle = {}, onOpenChecklist = { _, _, _ -> })
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("Noch keine Gegenstände. Starte mit typischen Gewichten aus den Vorlagen.").assertExists()
        compose.onNodeWithText("Vorlagen wählen").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Hinzufügen (0)").assertIsNotEnabled()
        // Semantik-Klick: nach performScrollTo kann die untere Leiste des Dialogs über der Zeile liegen.
        compose.onNodeWithText("Grill").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithText("Campingtisch").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        compose.onNodeWithText("Hinzufügen (2)").assertIsEnabled().performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Grill").assertExists()
        compose.onNodeWithText("1 \u00d7 10 kg").assertExists()
        compose.onNodeWithText("Campingtisch").assertExists()
        compose.onNodeWithText("1 \u00d7 6 kg").assertExists()
        compose.onNodeWithText("Vorlagen wählen").assertDoesNotExist()
    }

    @Test
    fun templatePicker_marksATemplateWhoseNameIsAlreadyInThePlan() {
        val item = LoadItem(
            id = 5,
            vehicleId = 1,
            name = "Grill",
            category = LoadCategory.EQUIPMENT,
            massGrams = 8_000,
            createdAt = Instant.EPOCH,
            updatedAt = Instant.EPOCH,
        )
        val loadPlans = FakeLoadPlanRepository(items = listOf(item), profiles = listOf(LoadProfile(id = 1, vehicleId = 1, name = "Standard")))
        val viewModel = LoadPlannerViewModel(FakeVehicleRepository(listOf(defaultVehicle(name = "Camper"))), loadPlans, FakeChecklistRepository(), FakeTourRepository(), requestedVehicleId = null)
        compose.setContent {
            CamperLogTheme {
                LoadPlannerScreen(viewModel = viewModel, onBack = {}, onEditVehicle = {}, onOpenChecklist = { _, _, _ -> })
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("Vorlagen wählen").assertDoesNotExist()
        compose.onNodeWithContentDescription("Vorlagen").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("schon im Plan").assertExists()
        compose.onNodeWithText("Hinzufügen (0)").assertIsNotEnabled()
    }

    private fun reliefItem(id: Long, name: String, massGrams: Long) = LoadItem(
        id = id,
        vehicleId = 1,
        name = name,
        category = LoadCategory.EQUIPMENT,
        massGrams = massGrams,
        positionCm = 300,
        createdAt = Instant.EPOCH,
        updatedAt = Instant.EPOCH,
    )

    private fun setReliefContent(allowedRearAxleKg: Int) {
        val vehicle = defaultVehicle(name = "Camper").copy(
            measuredFrontAxleKg = 1000,
            measuredRearAxleKg = 500,
            wheelbaseCm = 300,
            allowedRearAxleKg = allowedRearAxleKg,
        )
        val loadPlans = FakeLoadPlanRepository(
            items = listOf(reliefItem(5, "Grill", 10_000), reliefItem(6, "Fahrräder", 120_000)),
            profiles = listOf(LoadProfile(id = 1, vehicleId = 1, name = "Standard")),
            itemStates = listOf(
                LoadProfileItemState(profileId = 1, itemId = 5, active = true),
                LoadProfileItemState(profileId = 1, itemId = 6, active = true),
            ),
        )
        val viewModel = LoadPlannerViewModel(FakeVehicleRepository(listOf(vehicle)), loadPlans, FakeChecklistRepository(), FakeTourRepository(), requestedVehicleId = null)
        compose.setContent {
            CamperLogTheme {
                LoadPlannerScreen(viewModel = viewModel, onBack = {}, onEditVehicle = {}, onOpenChecklist = { _, _, _ -> })
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun overloadedRearAxle_showsTheReliefCardWithTheHeaviestContributor_andOpensItsDialog() {
        // Hinten 500 + 130 kg = 630 kg gegen 600 kg zulässig.
        setReliefContent(allowedRearAxleKg = 600)

        compose.onNodeWithText("Hinterachse entlasten").assertExists()
        compose.onNodeWithText("30 kg zu viel").assertExists()
        compose.onNodeWithText("Fahrräder \u00b7 120 kg auf der Hinterachse").assertExists()
        compose.onNodeWithText("Grill \u00b7 10 kg auf der Hinterachse").assertExists()

        // Den Dialog selbst öffnet der Test nicht: mit diesen Bildschirm-Qualifiern kommt Robolectric
        // beim LoadItemDialog nicht zur Ruhe; der Dialog ist in LoadItemDialogTest abgedeckt.
        compose.onNodeWithText("Fahrräder \u00b7 120 kg auf der Hinterachse")
            .assert(SemanticsMatcher("öffnet den Gegenstand") { it.config.getOrElseNullable(SemanticsActions.OnClick) { null }?.label == "Gegenstand bearbeiten" })
    }

    @Test
    fun comfortableRearAxle_showsNoReliefCard() {
        setReliefContent(allowedRearAxleKg = 2_000)

        compose.onNodeWithText("Hinterachse entlasten").assertDoesNotExist()
        compose.onNodeWithText("Vorderachse entlasten").assertDoesNotExist()
    }

    private fun setChecklistContent(
        itemInWeighing: Boolean,
        checklists: FakeChecklistRepository,
        onOpenChecklist: (Long, Long, Long?) -> Unit,
    ) {
        val item = LoadItem(
            id = 5,
            vehicleId = 1,
            name = "Grill",
            category = LoadCategory.EQUIPMENT,
            massGrams = 8_000,
            inWeighing = itemInWeighing,
            createdAt = Instant.EPOCH,
            updatedAt = Instant.EPOCH,
        )
        val loadPlans = FakeLoadPlanRepository(items = listOf(item), profiles = listOf(LoadProfile(id = 1, vehicleId = 1, name = "Standard")))
        val viewModel = LoadPlannerViewModel(
            FakeVehicleRepository(listOf(defaultVehicle(name = "Camper"))),
            loadPlans,
            checklists,
            FakeTourRepository(),
            requestedVehicleId = null,
        )
        compose.setContent {
            CamperLogTheme {
                LoadPlannerScreen(viewModel = viewModel, onBack = {}, onEditVehicle = {}, onOpenChecklist = onOpenChecklist)
            }
        }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Profilaktionen").performClick()
        compose.waitForIdle()
    }

    @Test
    fun startAsChecklist_isDisabledWhenTheProfileHasNoActiveItems() {
        var opened: Long? = null
        val checklists = FakeChecklistRepository()
        setChecklistContent(itemInWeighing = false, checklists = checklists, onOpenChecklist = { id, _, _ -> opened = id })

        compose.onNodeWithText("Als Checkliste starten").assertIsNotEnabled()

        assertNull(opened)
        assertEquals(0, checklists.checklists.size)
    }

    @Test
    fun startAsChecklist_savesTheActiveItemsAndOpensTheNewChecklist() {
        var opened: Triple<Long, Long, Long?>? = null
        val checklists = FakeChecklistRepository()
        setChecklistContent(itemInWeighing = true, checklists = checklists, onOpenChecklist = { id, vehicleId, tourId -> opened = Triple(id, vehicleId, tourId) })

        compose.onNodeWithText("Als Checkliste starten").assertIsEnabled().performClick()
        compose.waitForIdle()

        val saved = checklists.checklists.single()
        assertEquals("Standard", saved.title)
        assertEquals(listOf("Grill"), saved.items.map { it.text })
        assertEquals(Triple(saved.id, 1L, null), opened)
    }

    @Test
    fun checkWeighingsSection_listsRecordsNewestFirstWithDeviation_andOffersAddingAndEditing() {
        val vehicle = defaultVehicle(name = "Camper").copy(measuredFrontAxleKg = 1000, measuredRearAxleKg = 500, wheelbaseCm = 300)
        val small = LoadCheckWeighing(
            id = 1,
            uuid = "w1",
            vehicleId = 1,
            profileId = 1,
            profileName = "Standard",
            weighedOn = LocalDate.of(2026, 6, 1),
            measuredTotalKg = 1865,
            forecastTotalKg = 1820.0,
            createdAt = Instant.EPOCH,
            updatedAt = Instant.EPOCH,
        )
        val large = small.copy(
            id = 2,
            uuid = "w2",
            weighedOn = LocalDate.of(2026, 6, 10),
            measuredTotalKg = null,
            measuredFrontAxleKg = 1000,
            measuredRearAxleKg = 1210,
            forecastFrontAxleKg = 900.0,
        )
        val loadPlans = FakeLoadPlanRepository(
            profiles = listOf(LoadProfile(id = 1, vehicleId = 1, name = "Standard")),
            checkWeighings = listOf(small, large),
        )
        val viewModel = LoadPlannerViewModel(FakeVehicleRepository(listOf(vehicle)), loadPlans, FakeChecklistRepository(), FakeTourRepository(), requestedVehicleId = null)
        var editedVehicleId: Long? = null
        compose.setContent {
            CamperLogTheme {
                LoadPlannerScreen(viewModel = viewModel, onBack = {}, onEditVehicle = { editedVehicleId = it }, onOpenChecklist = { _, _, _ -> })
            }
        }
        compose.waitForIdle()

        compose.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText("Kontrollwiegungen"))

        compose.onNodeWithText("Kontrollwiegungen").assertExists()
        compose.onNodeWithText("Kontrollwiegung eintragen").assertIsEnabled()
        compose.onNodeWithText("Gesamtgewicht: Prognose 1.820 kg \u00b7 gewogen 1.865 kg \u00b7 +45 kg (+2,5 %)").assertExists()
        compose.onNodeWithText("Gesamtgewicht: Prognose 1.820 kg \u00b7 gewogen 2.210 kg \u00b7 +390 kg (+21,4 %)").assertExists()
        compose.onNodeWithText("Vorderachse: Prognose 900 kg \u00b7 gewogen 1.000 kg \u00b7 +100 kg (+11,1 %)").assertExists()
        compose.onNodeWithText("Hinterachse: gewogen 1.210 kg").assertExists()
        compose.onNodeWithText("10.06.2026 \u00b7 Standard")
            .assert(SemanticsMatcher("öffnet die Kontrollwiegung") { it.config.getOrElseNullable(SemanticsActions.OnClick) { null }?.label == "Kontrollwiegung bearbeiten" })
        compose.onNodeWithText("Weicht deutlich ab", substring = true).assertExists()

        compose.onNodeWithText("Fahrzeug bearbeiten").performSemanticsAction(SemanticsActions.OnClick)

        assertEquals(1L, editedVehicleId)
    }

    @Test
    fun tankSlider_hasOneStepPerLitre() {
        val vehicle = defaultVehicle(name = "Camper").copy(cassetteDl = 190)
        val loadPlans = FakeLoadPlanRepository(profiles = listOf(LoadProfile(id = 1, vehicleId = 1, name = "Standard")))
        val viewModel = LoadPlannerViewModel(FakeVehicleRepository(listOf(vehicle)), loadPlans, FakeChecklistRepository(), FakeTourRepository(), requestedVehicleId = null)
        compose.setContent {
            CamperLogTheme {
                LoadPlannerScreen(viewModel = viewModel, onBack = {}, onEditVehicle = {}, onOpenChecklist = { _, _, _ -> })
            }
        }
        compose.waitForIdle()

        compose.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText("Tanks"))

        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))
            .assert(SemanticsMatcher("18 Zwischenschritte bei 19 Litern") { it.config[SemanticsProperties.ProgressBarRangeInfo].steps == 18 })
    }
}
