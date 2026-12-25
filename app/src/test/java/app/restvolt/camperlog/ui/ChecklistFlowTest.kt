package app.restvolt.camperlog.ui

import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.restvolt.camperlog.domain.EUR
import app.restvolt.camperlog.domain.Money
import app.restvolt.camperlog.domain.Tour
import app.restvolt.camperlog.domain.TourType
import app.restvolt.camperlog.ui.theme.CamperLogTheme
import app.restvolt.camperlog.ui.theme.AccentColor
import app.restvolt.camperlog.ui.theme.ThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate

/** Checklisten-Abläufe an einer Tour: Vorschläge einfügen, Checkliste starten, Punkt abhaken, Vorlagenverwaltung öffnen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "de-rDE-w411dp-h891dp-xxhdpi")
class ChecklistFlowTest {

    @get:Rule
    val compose = createComposeRule()

    private fun start(vararg tours: Tour): FakeTourRepository {
        val repository = FakeTourRepository(tours.toList())
        compose.setContent {
            CamperLogTheme {
                CamperLogNavHost(
                    repository,
                    FakeVehicleRepository(),
                    FakeLogRepository(),
                    FakeStationRepository(),
                    FakeExchangeRateRepository(),
                    FakeVehicleDocumentRepository(), FakeDiaryEntryRepository(), FakeChecklistRepository(), FakeChecklistTemplateRepository(), FakeAttachmentRepository(), FakeAttachmentFileStore(), FakeBackupImporter(),
                    ThemeMode.SYSTEM,
                    AccentColor.AZURE,
                    canShowStartDialogs = false,
                    countryLookup = FakeCountryLookupRepository(),
                    tracks = FakeTrackRepository(),
                    onAccentColorChange = { },
                    formDraftStore = FakeFormDraftStore(),
                ) { }
            }
        }
        return repository
    }

    private fun tour(id: Long = 1, destination: String = "Lofoten") = Tour(
        id = id,
        vehicleId = 1,
        startDate = LocalDate.of(2026, 7, 1),
        endDate = LocalDate.of(2026, 7, 10),
        destination = destination,
        tourType = TourType.VACATION,
        travelDays = 10,
        overnightStays = 9,
        distanceKm = 2000,
        costs = listOf(Money(8_990, EUR)),
        notes = "",
        mapLink = null,
        createdAt = Instant.EPOCH,
        updatedAt = Instant.EPOCH,
    )

    @Test
    fun addSuggestedTemplates_startChecklistOnATour_tickItem_updatesProgress() {
        start(tour())
        compose.onNodeWithText("Lofoten").performClick()
        compose.onNodeWithText("Checklisten").performScrollTo().performClick()
        compose.onNodeWithText("Checkliste starten").performScrollTo().performClick()

        // Ohne Vorlagen bietet die Auswahl zuerst die Vorschläge an.
        compose.onNodeWithText("Vorlagen-Vorschläge hinzufügen").performClick()
        compose.onNodeWithText("Abfahrt").performClick()

        compose.onNodeWithText("Erledigt: 0/12").assertExists()
        compose.onNodeWithText("Dachluken und Fenster schließen").performClick()

        compose.onNodeWithText("Erledigt: 1/12").assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
    }

    @Test
    fun firstDepartureChecklistStartsWithoutAddingTemplatesFirst() {
        start(tour())
        compose.onNodeWithText("Lofoten").performClick()
        compose.onNodeWithText("Checklisten").performScrollTo().performClick()
        compose.onNodeWithText("Checkliste starten").performScrollTo().performClick()
        compose.onNodeWithText("Abfahrtscheckliste starten").performClick()
        compose.onNodeWithText("Erledigt: 0/12").assertExists()
        compose.onNodeWithContentDescription("Zurück").performClick()
        compose.onNodeWithText("Checkliste starten").performScrollTo().performClick()
        compose.onNode(hasText("Abfahrt") and hasAnyAncestor(isDialog())).assertExists()
        compose.onNodeWithText("Abfahrtscheckliste starten").assertDoesNotExist()
    }

    @Test
    fun startedChecklistAppearsInTheTourSectionWithItsProgress() {
        start(tour())
        compose.onNodeWithText("Lofoten").performClick()
        compose.onNodeWithText("Checklisten").performScrollTo().performClick()
        compose.onNodeWithText("Checkliste starten").performScrollTo().performClick()
        compose.onNodeWithText("Vorlagen-Vorschläge hinzufügen").performClick()
        compose.onNodeWithText("Ankunft").performClick()
        compose.onNodeWithContentDescription("Zurück").performClick()

        compose.onNode(hasText("Ankunft") and hasText("0/6")).assertExists()
    }

    @Test
    fun checklistPickerOnATour_manageTemplatesButton_opensTemplateManagement() {
        start(tour())
        compose.onNodeWithText("Lofoten").performClick()
        compose.onNodeWithText("Checklisten").performScrollTo().performClick()
        compose.onNodeWithText("Checkliste starten").performScrollTo().performClick()

        compose.onNodeWithContentDescription("Vorlagen verwalten").performClick()

        compose.onNodeWithText("Checklisten-Vorlagen").assertExists()
    }
}
