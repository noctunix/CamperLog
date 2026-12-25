package app.restvolt.camperlog.ui.detail

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.restvolt.camperlog.domain.TrackGap
import app.restvolt.camperlog.ui.theme.CamperLogTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

/** [TrackGapsDialog] für sich allein, siehe CountryPickerTest zum Grund. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "de-rDE")
class TrackGapsDialogTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val start = Instant.ofEpochSecond(1_600_000_000)
    private val gaps = listOf(
        TrackGap(1, start, start.plusSeconds(80 * 60), 34_000.0),
        TrackGap(2, start.plusSeconds(3 * 3_600), start.plusSeconds(3 * 3_600 + 20 * 60), 5_000.0),
    )

    private fun show(diagnosticsLogEnabled: Boolean, onDismiss: () -> Unit = {}) {
        compose.setContent {
            CamperLogTheme { TrackGapsDialog(gaps, diagnosticsLogEnabled, onDismiss) }
        }
    }

    @Test
    fun explainsTheCausesAndListsEveryGap() {
        show(diagnosticsLogEnabled = false)

        compose.onNodeWithText("Positionen, die ungenauer als 100 m sind, werden verworfen.", substring = true).assertExists()
        compose.onNodeWithText("durch die Akkuoptimierung", substring = true).assertExists()
        compose.onNodeWithText("Akkuoptimierung öffnen").assertExists()
        compose.onNodeWithText("Stillstand ist keine Lücke", substring = true).assertExists()
        compose.onNodeWithText("(1 h 20 min, 34,0 km)", substring = true).assertExists()
        compose.onNodeWithText("(20 min, 5,0 km)", substring = true).assertExists()
    }

    @Test
    fun logHint_appearsOnlyWithTheDiagnosticsLogOn() {
        show(diagnosticsLogEnabled = false)
        compose.onNodeWithText("Verworfene Positionen stehen im Fehlerprotokoll", substring = true).assertDoesNotExist()
    }

    @Test
    fun logHint_isShownWithTheDiagnosticsLogOn() {
        show(diagnosticsLogEnabled = true)
        compose.onNodeWithText("Verworfene Positionen stehen im Fehlerprotokoll", substring = true).assertExists()
    }

    @Test
    fun closing_callsOnDismiss() {
        var dismissed = false
        show(diagnosticsLogEnabled = false, onDismiss = { dismissed = true })

        compose.onNodeWithText("Schließen").performClick()

        assertTrue(dismissed)
    }
}
