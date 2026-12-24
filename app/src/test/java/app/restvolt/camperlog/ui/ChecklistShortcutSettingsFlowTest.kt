package app.restvolt.camperlog.ui

import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import app.restvolt.camperlog.CamperLogApp
import app.restvolt.camperlog.domain.ChecklistTemplate
import app.restvolt.camperlog.ui.theme.AccentColor
import app.restvolt.camperlog.ui.theme.CamperLogTheme
import app.restvolt.camperlog.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

/** Abschnitt "Checklisten-Shortcut" in den Einstellungen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "de-rDE-w411dp-h891dp-xxhdpi")
class ChecklistShortcutSettingsFlowTest {

    @get:Rule
    val compose = createComposeRule()

    private val settings get() = ApplicationProvider.getApplicationContext<CamperLogApp>().checklistShortcutSettings

    private fun template(id: Long, name: String) = ChecklistTemplate(id = id, name = name, createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH)

    private fun openSettings(templates: List<ChecklistTemplate>) {
        compose.setContent {
            CamperLogTheme {
                CamperLogNavHost(
                    FakeTourRepository(emptyList()), FakeVehicleRepository(), FakeLogRepository(), FakeStationRepository(),
                    FakeExchangeRateRepository(), FakeVehicleDocumentRepository(), FakeDiaryEntryRepository(), FakeChecklistRepository(),
                    FakeChecklistTemplateRepository(templates), FakeAttachmentRepository(), FakeAttachmentFileStore(), FakeBackupImporter(),
                    ThemeMode.SYSTEM, AccentColor.AZURE, canShowStartDialogs = false, countryLookup = FakeCountryLookupRepository(),
                    tracks = FakeTrackRepository(), homeLocations = FakeHomeLocationRepository(), paymentMethods = FakePaymentMethodRepository(),
                    diagnosticsLog = FakeDiagnosticsLogRepository(), onAccentColorChange = { },
                ) { }
            }
        }
        compose.onNodeWithText("Fahrzeug").performClick()
        compose.onNodeWithContentDescription("Weitere Optionen").performClick()
        compose.onNodeWithText("Einstellungen").performClick()
    }

    @Test
    fun choosingAFixedTemplateAndGoingBackToLastUsed() {
        openSettings(listOf(template(1, "Abfahrt"), template(2, "Ankunft")))
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Checklisten-Shortcut"))
        compose.onNode(hasText("Zuletzt verwendete Vorlage") and isSelected()).assertExists()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Ankunft"))

        compose.onNodeWithText("Ankunft").performClick()

        assertEquals(2L, settings.values.value.fixedTemplateId)
        compose.onNode(hasText("Ankunft") and isSelected()).assertExists()

        compose.onNodeWithText("Zuletzt verwendete Vorlage").performClick()

        assertNull(settings.values.value.fixedTemplateId)
    }

    @Test
    fun theSectionIsHiddenWithoutAnyTemplate() {
        openSettings(emptyList())
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Zahlungsarten"))

        compose.onNodeWithText("Checklisten-Shortcut").assertDoesNotExist()
    }
}
