package app.restvolt.camperlog.ui

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.restvolt.camperlog.domain.DocumentKind
import app.restvolt.camperlog.domain.Tour
import app.restvolt.camperlog.domain.TourType
import app.restvolt.camperlog.domain.Vehicle
import app.restvolt.camperlog.domain.VehicleDocument
import app.restvolt.camperlog.ui.theme.CamperLogTheme
import app.restvolt.camperlog.ui.theme.AccentColor
import app.restvolt.camperlog.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate

/**
 * Deep Links aus getippten Benachrichtigungen: eine Wartungs-Benachrichtigung wählt ihr
 * Fahrzeug aus und öffnet den Fahrzeug-Reiter, eine Sicherungs-Erinnerung öffnet den Daten-Screen.
 * Analog zu `StationFlowTest`s `pendingGeoIntent`-Tests, nur dass hier direkt beim Start statt über
 * ein Formular navigiert wird.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "de-rDE-w411dp-h891dp-xxhdpi")
class NotificationNavigationFlowTest {

    @get:Rule
    val compose = createComposeRule()

    private fun vehicle(id: Long, name: String) = Vehicle(id = id, uuid = "vehicle-$id", name = name, createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH)

    @Test
    fun pendingVehicleId_selectsTheVehicleAndOpensItsTab() {
        val vehicles = FakeVehicleRepository(initial = listOf(vehicle(1, "Erstes"), vehicle(2, "Zweites")), currentVehicleId = 1)
        compose.setContent {
            CamperLogTheme {
                CamperLogNavHost(
                    FakeTourRepository(),
                    vehicles,
                    FakeLogRepository(),
                    FakeStationRepository(),
                    FakeExchangeRateRepository(),
                    FakeVehicleDocumentRepository(), FakeDiaryEntryRepository(), FakeChecklistRepository(), FakeChecklistTemplateRepository(), FakeAttachmentRepository(), FakeAttachmentFileStore(), FakeBackupImporter(),
                    ThemeMode.SYSTEM,
                    AccentColor.AZURE,
                    canShowStartDialogs = false,
                    countryLookup = FakeCountryLookupRepository(),
                    tracks = FakeTrackRepository(),
                    pendingVehicleId = 2,
                    onAccentColorChange = { },
                    formDraftStore = FakeFormDraftStore(),
                ) {}
            }
        }
        compose.waitForIdle()

        assertEquals(2L, vehicles.currentVehicleId)
        compose.onNodeWithText("Zweites").assertExists()
        compose.onNodeWithText("Reparatur hinzufügen").assertExists()
    }

    @Test
    fun pendingOpenData_opensTheDataScreen() {
        compose.setContent {
            CamperLogTheme {
                CamperLogNavHost(
                    FakeTourRepository(),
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
                    pendingOpenData = true,
                    onAccentColorChange = { },
                    formDraftStore = FakeFormDraftStore(),
                ) {}
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("Sicherung", substring = false).assertExists()
    }

    @Test
    fun pendingDocumentId_selectsItsVehicleAndOpensTheDocumentDetail() {
        val vehicles = FakeVehicleRepository(initial = listOf(vehicle(1, "Erstes"), vehicle(2, "Zweites")), currentVehicleId = 1)
        val document = VehicleDocument(
            id = 7,
            uuid = "document-7",
            vehicleId = 2,
            kind = DocumentKind.INSURANCE,
            title = "KFZ-Police",
            expiryDate = LocalDate.now(),
            createdAt = Instant.EPOCH,
            updatedAt = Instant.EPOCH,
        )
        compose.setContent {
            CamperLogTheme {
                CamperLogNavHost(
                    FakeTourRepository(),
                    vehicles,
                    FakeLogRepository(),
                    FakeStationRepository(),
                    FakeExchangeRateRepository(),
                    FakeVehicleDocumentRepository(listOf(document)), FakeDiaryEntryRepository(), FakeChecklistRepository(), FakeChecklistTemplateRepository(), FakeAttachmentRepository(), FakeAttachmentFileStore(), FakeBackupImporter(),
                    ThemeMode.SYSTEM,
                    AccentColor.AZURE,
                    canShowStartDialogs = false,
                    countryLookup = FakeCountryLookupRepository(),
                    tracks = FakeTrackRepository(),
                    pendingDocumentId = 7,
                    onAccentColorChange = { },
                    formDraftStore = FakeFormDraftStore(),
                ) {}
            }
        }
        compose.waitForIdle()

        assertEquals(2L, vehicles.currentVehicleId)
        compose.onNodeWithText("KFZ-Police").assertExists()
        compose.onNodeWithText("Versicherung").assertExists()
    }

    @Test
    fun pendingDiaryTourId_opensTheNewDiaryEntryEditorAboveTheTourDetail() {
        val tour = Tour(
            id = 1,
            vehicleId = 1,
            startDate = LocalDate.of(2026, 7, 1),
            endDate = null,
            destination = "Lofoten",
            tourType = TourType.VACATION,
            travelDays = 1,
            overnightStays = 0,
            distanceKm = 0,
            costs = emptyList(),
            notes = "",
            mapLink = null,
            createdAt = Instant.EPOCH,
            updatedAt = Instant.EPOCH,
        )
        compose.setContent {
            CamperLogTheme {
                CamperLogNavHost(
                    FakeTourRepository(listOf(tour)),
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
                    pendingDiaryTourId = 1,
                    onAccentColorChange = { },
                    formDraftStore = FakeFormDraftStore(),
                ) {}
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("Neuer Tagebucheintrag").assertExists()

        compose.onNodeWithContentDescription("Zurück").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Neuer Tagebucheintrag").assertDoesNotExist()
        compose.onNodeWithText("Lofoten").assertExists()
    }
}
