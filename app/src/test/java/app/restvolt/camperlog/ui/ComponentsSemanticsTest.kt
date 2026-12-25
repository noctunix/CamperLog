package app.restvolt.camperlog.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import app.restvolt.camperlog.ui.theme.CamperLogTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Semantik der gemeinsamen Bausteine aus `Components.kt`. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "de-rDE-w411dp-h891dp-xxhdpi")
class ComponentsSemanticsTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun sectionHeadingIsMarkedAsHeading() {
        compose.setContent { CamperLogTheme { SectionHeading("Kosten") } }

        compose.onNodeWithText("Kosten").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
    }

    @Test
    fun labeledValueIsOneNodeCarryingLabelAndValue() {
        compose.setContent { CamperLogTheme { LabeledValue("Distanz", "1.200 km") } }

        compose.onNode(hasText("Distanz") and hasText("1.200 km")).assertExists()
    }
}
