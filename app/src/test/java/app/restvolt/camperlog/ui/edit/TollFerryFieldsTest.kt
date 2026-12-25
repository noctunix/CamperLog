package app.restvolt.camperlog.ui.edit

import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import app.restvolt.camperlog.ui.theme.CamperLogTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Länderfeld der Vignette: Beschreibung nennt das gewählte Land, Fehler wird als solcher ausgewiesen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "de-rDE")
class TollFerryFieldsTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun chosenCountry_isPartOfTheButtonDescription() {
        compose.setContent { CamperLogTheme { CountryField(code = "AT", errorText = null, onSelect = {}) } }

        compose.onNodeWithContentDescription("Land: Österreich").assertExists()
    }

    @Test
    fun noCountry_descriptionOffersTheChoice() {
        compose.setContent { CamperLogTheme { CountryField(code = "", errorText = null, onSelect = {}) } }

        compose.onNodeWithContentDescription("Land wählen").assertExists()
    }

    @Test
    fun error_isExposedOnTheButtonAndAnnounced() {
        compose.setContent { CamperLogTheme { CountryField(code = "", errorText = "Pflichtfeld", onSelect = {}) } }

        compose.onNodeWithContentDescription("Land wählen").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Error))
        compose.onNodeWithText("Pflichtfeld").assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
    }
}
