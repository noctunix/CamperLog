package app.restvolt.camperlog.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodes
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import app.restvolt.camperlog.domain.countryFlagEmoji
import app.restvolt.camperlog.ui.settings.RadioGroup
import app.restvolt.camperlog.ui.theme.CamperLogTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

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

    @Test
    fun collapsibleSectionAnnouncesItsStateAndHasNoIconDescription() {
        compose.setContent {
            CamperLogTheme {
                var expanded by remember { mutableStateOf(false) }
                CollapsibleSection(title = "Strom", expanded = expanded, onToggle = { expanded = !expanded }, summary = null) {
                    Text("Inhalt")
                }
            }
        }

        val header = compose.onNode(hasText("Strom"))
        header.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Zugeklappt"))
        header.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription)).assertCountEquals(0)
        header.performClick()
        header.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Aufgeklappt"))
    }

    @Test
    fun clickableRowNamesTheActionAndKeepsFullSize() {
        compose.setContent {
            CamperLogTheme {
                Column { Text("Moskenes", Modifier.clickableRow("Auswählen") {}) }
            }
        }

        val row = compose.onNode(hasText("Moskenes"))
        row.assertHeightIsAtLeast(48.dp)
        row.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        row.assert(SemanticsMatcher("Klickbeschriftung Auswählen") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "Auswählen" })
    }

    @Test
    fun radioGroupRowsHaveFullSizeTouchTargets() {
        compose.setContent { CamperLogTheme { RadioGroup(listOf("Hell", "Dunkel"), "Hell", {}) { it } } }

        compose.onNode(hasText("Hell")).assertHeightIsAtLeast(48.dp)
        compose.onNode(hasText("Dunkel")).assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun tappingTheTimeFieldItselfOpensThePicker() {
        compose.setContent { CamperLogTheme { TimeField("Ankunft", null) {} } }

        compose.onNode(hasSetTextAction()).performClick()

        compose.onNodeWithText("OK").assertExists()
    }

    @Test
    fun countryChipSpeaksTheNameWithoutTheFlagEmoji() {
        compose.setContent { CamperLogTheme { CountryChip("DE", Locale.GERMANY) } }

        compose.onNode(hasText("${countryFlagEmoji("DE")} Deutschland") and hasContentDescription("Deutschland")).assertExists()
    }
}
