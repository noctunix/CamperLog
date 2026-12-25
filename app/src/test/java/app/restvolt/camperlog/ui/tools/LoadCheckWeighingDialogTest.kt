package app.restvolt.camperlog.ui.tools

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import app.restvolt.camperlog.domain.LoadCheckWeighing
import app.restvolt.camperlog.domain.LoadCheckWeighingInput
import app.restvolt.camperlog.ui.theme.CamperLogTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate

/** [LoadCheckWeighingDialog] für sich allein, siehe CountryPickerTest zum Grund. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "de-rDE")
class LoadCheckWeighingDialogTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun totalField() = compose.onNode(hasSetTextAction() and hasText("Gesamtgewicht"))
    private fun frontField() = compose.onNode(hasSetTextAction() and hasText("Vorderachse"))
    private fun noteField() = compose.onNode(hasSetTextAction() and hasText("Notizen"))

    private fun setNewDialog(forecastTotalKg: Double?, onSave: (LoadCheckWeighingInput) -> Unit) {
        compose.setContent {
            CamperLogTheme {
                LoadCheckWeighingDialog(
                    original = null,
                    profileName = "Standard",
                    forecastTotalKg = forecastTotalKg,
                    onDismiss = {},
                    onSave = onSave,
                )
            }
        }
    }

    @Test
    fun newDialog_showsTheForecastOfTheProfile_andSavesTheEnteredTotalAndNoteForToday() {
        var saved: LoadCheckWeighingInput? = null
        setNewDialog(forecastTotalKg = 1820.4) { saved = it }

        compose.onNodeWithText("Prognose für Standard: 1.820 kg").assertExists()
        totalField().performTextInput("1865")
        noteField().performScrollTo().performTextInput("Waage Süd")
        compose.onNodeWithText("Speichern").performClick()

        assertEquals(LocalDate.now(), saved?.weighedOn)
        assertEquals("1865", saved?.totalKg)
        assertEquals("Waage Süd", saved?.note)
        assertEquals("", saved?.frontAxleKg)
    }

    @Test
    fun newDialog_withoutAForecast_saysSo() {
        setNewDialog(forecastTotalKg = null) {}

        compose.onNodeWithText("Für Standard gibt es keine Prognose.").assertExists()
    }

    @Test
    fun savingWithoutAnyWeight_showsTheRequiredErrorAndDoesNotSave() {
        var saved: LoadCheckWeighingInput? = null
        setNewDialog(forecastTotalKg = 1820.0) { saved = it }

        compose.onNodeWithText("Speichern").performClick()

        compose.onNodeWithText("Trage das Gesamtgewicht oder beide Achslasten ein").assertExists()
        assertNull(saved)
    }

    @Test
    fun savingWithOnlyOneAxle_asksForTheOtherAxleAndDoesNotSave() {
        var saved: LoadCheckWeighingInput? = null
        setNewDialog(forecastTotalKg = 1820.0) { saved = it }

        frontField().performScrollTo().performTextInput("900")
        compose.onNodeWithText("Speichern").performClick()

        compose.onNodeWithText("Trage auch die andere Achslast ein").assertExists()
        assertNull(saved)
    }

    @Test
    fun editDialog_showsTheRecordedValuesAndForecast_andOffersDeleting() {
        val original = LoadCheckWeighing(
            id = 4,
            uuid = "w4",
            vehicleId = 1,
            profileId = null,
            profileName = "Langreise",
            weighedOn = LocalDate.of(2026, 6, 1),
            measuredTotalKg = 1865,
            forecastTotalKg = 1820.0,
            note = "Waage Süd",
            createdAt = Instant.EPOCH,
            updatedAt = Instant.EPOCH,
        )
        var deleted = false
        compose.setContent {
            CamperLogTheme {
                LoadCheckWeighingDialog(
                    original = original,
                    profileName = original.profileName,
                    forecastTotalKg = original.forecastTotalKg,
                    onDismiss = {},
                    onSave = {},
                    onDelete = { deleted = true },
                )
            }
        }

        compose.onNodeWithText("Kontrollwiegung bearbeiten").assertExists()
        compose.onNodeWithText("Prognose für Langreise: 1.820 kg").assertExists()
        compose.onNodeWithText("1865").assertExists()
        compose.onNodeWithText("Waage Süd").assertExists()
        compose.onNodeWithText("Kontrollwiegung löschen").performScrollTo().performClick()

        assertTrue(deleted)
    }
}
