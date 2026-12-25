package app.restvolt.camperlog.ui.tools

import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import app.restvolt.camperlog.domain.LoadCategory
import app.restvolt.camperlog.domain.LoadItem
import app.restvolt.camperlog.domain.LoadPlan
import app.restvolt.camperlog.domain.LoadProfile
import app.restvolt.camperlog.domain.LoadProfileItemState
import app.restvolt.camperlog.domain.LoadTankKind
import app.restvolt.camperlog.domain.LoadTankSettings
import app.restvolt.camperlog.domain.MAX_LOAD_POSITION_CM
import app.restvolt.camperlog.domain.MIN_LOAD_POSITION_CM
import app.restvolt.camperlog.domain.forecastLoad
import app.restvolt.camperlog.ui.defaultVehicle
import app.restvolt.camperlog.ui.theme.CamperLogTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.util.Locale

/** Marker und Platzieren-Chip der Seitenansicht sind ohne Ziehen und ohne Tippen auf die Zeichenfläche bedienbar. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "de-rDE-w411dp-h891dp-xxhdpi")
class LoadSideViewSemanticsTest {

    @get:Rule
    val compose = createComposeRule()

    private val vehicle = defaultVehicle(name = "Camper").copy(
        measuredFrontAxleKg = 1000,
        measuredRearAxleKg = 500,
        wheelbaseCm = 300,
        freshWaterTankDl = 1000,
    )

    private fun item(positionCm: Int?, inWeighing: Boolean = true) = LoadItem(
        id = 5,
        vehicleId = 1,
        name = "Grill",
        category = LoadCategory.EQUIPMENT,
        massGrams = 50_000,
        positionCm = positionCm,
        inWeighing = inWeighing,
        createdAt = Instant.EPOCH,
        updatedAt = Instant.EPOCH,
    )

    private class Recorder {
        var movedItem: Pair<LoadItem, Int>? = null
        var movedTank: Pair<LoadTankSettings, Int>? = null
        var editedItem: LoadItem? = null
        var editedTank: LoadTankKind? = null
    }

    private fun show(plan: LoadPlan, recorder: Recorder) {
        compose.setContent {
            CamperLogTheme {
                LoadSideView(
                    vehicle = vehicle,
                    plan = plan,
                    profileId = 1,
                    forecast = forecastLoad(vehicle, plan, 1),
                    locale = Locale.GERMANY,
                    onItemPositionChange = { item, cm -> recorder.movedItem = item to cm },
                    onTankPositionChange = { settings, cm -> recorder.movedTank = settings to cm },
                    onEditItem = { recorder.editedItem = it },
                    onEditTank = { recorder.editedTank = it },
                )
            }
        }
    }

    private fun planOf(vararg items: LoadItem, tanks: List<LoadTankSettings> = emptyList(), states: List<LoadProfileItemState> = emptyList()) = LoadPlan(
        vehicleId = 1,
        items = items.toList(),
        tankSettings = tanks,
        profiles = listOf(LoadProfile(id = 1, vehicleId = 1, name = "Standard")),
        itemStates = states,
    )

    private fun SemanticsNodeInteraction.invokeCustomAction(label: String) {
        val action = fetchSemanticsNode().config.getOrNull(SemanticsActions.CustomActions)?.firstOrNull { it.label == label }
        assertNotNull("Aktion '$label' fehlt", action)
        compose.runOnIdle { action!!.action() }
    }

    private fun SemanticsNodeInteraction.customActionLabels(): List<String> =
        fetchSemanticsNode().config.getOrNull(SemanticsActions.CustomActions).orEmpty().map { it.label }

    @Test
    fun itemMarker_opensEditDialogAndMovesByTenCentimetres() {
        val recorder = Recorder()
        show(planOf(item(positionCm = 300)), recorder)
        val marker = compose.onNodeWithContentDescription("Grill, 300 cm")

        marker.assert(SemanticsMatcher("öffnet den Gegenstand") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "Gegenstand bearbeiten" })
        marker.performSemanticsAction(SemanticsActions.OnClick)
        assertEquals("Grill", recorder.editedItem?.name)

        marker.invokeCustomAction("10 cm nach vorn verschieben")
        assertEquals(290, recorder.movedItem?.second)
        marker.invokeCustomAction("10 cm nach hinten verschieben")
        assertEquals(310, recorder.movedItem?.second)
    }

    @Test
    fun itemMarker_offersNoMoveBeyondTheValidPositionRange() {
        show(planOf(item(positionCm = MIN_LOAD_POSITION_CM)), Recorder())
        assertEquals(listOf("10 cm nach hinten verschieben"), compose.onNodeWithContentDescription("Grill, -500 cm").customActionLabels())
    }

    @Test
    fun itemMarker_atTheUpperLimit_offersOnlyForward() {
        show(planOf(item(positionCm = MAX_LOAD_POSITION_CM)), Recorder())
        assertEquals(listOf("10 cm nach vorn verschieben"), compose.onNodeWithContentDescription("Grill, 2.500 cm").customActionLabels())
    }

    @Test
    fun tankMarker_opensTheTankSettingsAndMoves() {
        val recorder = Recorder()
        val tank = LoadTankSettings(vehicleId = 1, kind = LoadTankKind.FRESH_WATER, positionCm = 100, densityGramsPerLitre = 1000)
        show(planOf(tanks = listOf(tank)), recorder)
        val marker = compose.onNode(SemanticsMatcher("öffnet die Tankeinstellungen") {
            it.config.getOrNull(SemanticsActions.OnClick)?.label?.startsWith("Tankeinstellungen für") == true
        })

        marker.performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(LoadTankKind.FRESH_WATER, recorder.editedTank)

        marker.invokeCustomAction("10 cm nach hinten verschieben")
        assertEquals(110, recorder.movedTank?.second)
        assertNull(recorder.movedItem)
    }

    @Test
    fun placementChip_offersAnActionThatOpensTheItemDialog_andTheHintIsAnnounced() {
        val recorder = Recorder()
        show(
            planOf(item(positionCm = null, inWeighing = false), states = listOf(LoadProfileItemState(profileId = 1, itemId = 5, active = true))),
            recorder,
        )
        val chip = compose.onNodeWithText("Platzieren: Grill")

        chip.invokeCustomAction("Position eingeben")
        assertEquals("Grill", recorder.editedItem?.name)

        chip.performClick()
        compose.onNodeWithText("Tippe auf das Fahrzeug, um Grill zu platzieren.")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
    }
}
