package app.restvolt.camperlog.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.restvolt.camperlog.ui.tours.TourCardMetric
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "de-rDE")
class TourListSectionTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun selectedFieldsAreCheckedAndTappingReportsTheChange() {
        val toggles = mutableListOf<Pair<TourCardMetric, Boolean>>()
        compose.setContent {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                TourListSection(listOf(TourCardMetric.TRAVEL_DAYS, TourCardMetric.STATIONS)) { metric, enabled -> toggles += metric to enabled }
            }
        }

        compose.onNodeWithText("Reisetage").assertIsOn()
        compose.onNodeWithText("Länder").assertIsOff()

        compose.onNodeWithText("Länder").performScrollTo().performClick()
        compose.onNodeWithText("Reisetage").performClick()

        assertEquals(listOf(TourCardMetric.COUNTRIES to true, TourCardMetric.TRAVEL_DAYS to false), toggles)
    }

    @Test
    fun withFourSelectedFieldsTheOthersAreDisabled() {
        val selected = listOf(TourCardMetric.TRAVEL_DAYS, TourCardMetric.STATIONS, TourCardMetric.NIGHTS, TourCardMetric.DISTANCE)
        compose.setContent { TourListSection(selected) { _, _ -> } }

        compose.onNodeWithText("Länder").assertIsNotEnabled()
        compose.onNodeWithText("Tourart").assertIsNotEnabled()
        compose.onNodeWithText("Reisetage").assertIsEnabled()
    }

    @Test
    fun theLastSelectedFieldCannotBeUnchecked() {
        compose.setContent { TourListSection(listOf(TourCardMetric.STATIONS)) { _, _ -> } }

        compose.onNodeWithText("Stationen").assertIsNotEnabled()
        compose.onNodeWithText("Länder").assertIsEnabled()
    }
}
