package app.restvolt.camperlog.ui

import android.content.Context
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.test.core.app.ApplicationProvider
import app.restvolt.camperlog.domain.EUR
import app.restvolt.camperlog.domain.ElectricityFlatRate
import app.restvolt.camperlog.domain.LogEntry
import app.restvolt.camperlog.domain.LogType
import app.restvolt.camperlog.domain.LteQuality
import app.restvolt.camperlog.domain.Money
import app.restvolt.camperlog.domain.PitchSlope
import app.restvolt.camperlog.domain.Station
import app.restvolt.camperlog.domain.StationService
import app.restvolt.camperlog.domain.StationType
import app.restvolt.camperlog.domain.Tour
import app.restvolt.camperlog.domain.TourType
import app.restvolt.camperlog.tracking.ActiveRecording
import app.restvolt.camperlog.tracking.TrackRecordingSettings
import app.restvolt.camperlog.ui.onboarding.IntroductionSettings
import app.restvolt.camperlog.ui.theme.CamperLogTheme
import app.restvolt.camperlog.ui.theme.AccentColor
import app.restvolt.camperlog.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.util.Currency

/** End-to-end-Abläufe durch Navigation, Screens und ViewModels gegen ein Fake-Repository. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "de-rDE-w411dp-h891dp-xxhdpi")
class TourFlowTest {

    @get:Rule
    val compose = createComposeRule()

    private fun start(vararg tours: Tour): FakeTourRepository = start(FakeVehicleRepository(), *tours)

    private fun start(vehicles: FakeVehicleRepository, vararg tours: Tour): FakeTourRepository =
        start(vehicles, emptyList(), *tours)

    private fun start(vehicles: FakeVehicleRepository, stations: List<Station>, vararg tours: Tour): FakeTourRepository {
        // Die Ersteinrichtung ist hier nicht Gegenstand des Tests; sie soll "Tour starten" nicht vorschalten.
        IntroductionSettings(ApplicationProvider.getApplicationContext()).seen = true
        val repository = FakeTourRepository(tours.toList())
        compose.setContent {
            CamperLogTheme {
                CamperLogNavHost(
                    repository,
                    vehicles,
                    FakeLogRepository(),
                    FakeStationRepository(stations),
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

    /** Wie [start], aber mit geteiltem Stations- und Bordbuch-Repository für den Undo-Verknüpfungstest. */
    private fun startForStationUndo(
        stations: FakeStationRepository,
        logs: FakeLogRepository,
        vararg tours: Tour,
    ): FakeTourRepository {
        IntroductionSettings(ApplicationProvider.getApplicationContext()).seen = true
        val repository = FakeTourRepository(tours.toList())
        compose.setContent {
            CamperLogTheme {
                CamperLogNavHost(
                    repository,
                    FakeVehicleRepository(),
                    logs,
                    stations,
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

    private fun destinationField() = compose.onNode(hasSetTextAction() and hasText("Ziel"))

    /** Löscht die Tour über das Overflow-Menü der Detailseite (Bearbeiten/Teilen/Löschen liegen dort). */
    private fun deleteTourFromOverflowMenu() {
        compose.onNodeWithContentDescription("Weitere Optionen").performClick()
        compose.onNodeWithText("Tour löschen").performClick()
    }

    /**
     * Verlässt das Tourformular über die Entwurf-Abfrage und behält die Änderungen zur Fortsetzung.
     */
    private fun leaveFormKeepingChanges() {
        compose.onNodeWithContentDescription("Zurück").performClick()
        compose.onNodeWithText("Entwurf behalten").performClick()
        compose.waitForIdle()
    }

    /** Kalenderzelle des Tages; das Datumsfeld im Formular trägt dasselbe Datum. */
    private fun dayCell(day: Int) = hasText(", $day. ", substring = true) and hasClickAction() and hasAnyAncestor(isDialog())

    private fun pickDay(fieldLabel: String, day: Int) {
        compose.onNodeWithContentDescription("$fieldLabel wählen").performClick()
        // Tageszellen tragen ihr volles Datum als Text, z. B. "Samstag, 10. Oktober 2026".
        compose.onNode(dayCell(day)).performClick()
        compose.onNodeWithText("OK").performClick()
    }

    /**
     * Der Haken in der Kopfzeile bestätigt gültige Eingaben und verlässt sofort ohne Rückfrage.
     */
    @Test
    fun finishCheckmark_leavesImmediatelyWithoutLeaveDialog() {
        val repository = start()
        compose.onNodeWithText("Neue Tour").performClick()
        destinationField().performTextInput("Gardasee")

        compose.onNodeWithContentDescription("Tour anlegen").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Tourentwurf verlassen?").assertDoesNotExist()
        compose.onNodeWithText("Gardasee").assertExists()
        assertEquals("Gardasee", repository.tours.single().destination)
    }

    @Test
    fun createTour_appearsInListAndIsStored() {
        val repository = start()
        compose.onNodeWithText("Halte Touren und einzelne Stationen fest. Eine Tour fasst die Stationen einer Reise zusammen. Deine Daten bleiben auf diesem Gerät, bis du sie selbst exportierst.").assertExists()

        compose.onNodeWithText("Neue Tour").performClick()
        pickDay("Startdatum", 10)
        pickDay("Enddatum", 12)
        destinationField().performTextInput("Gardasee")
        leaveFormKeepingChanges()

        compose.onNodeWithText("Gardasee").assertExists()
        val saved = repository.tours.single()
        assertEquals("Gardasee", saved.destination)
        assertEquals(10, saved.startDate.dayOfMonth)
        assertEquals(12, saved.endDate?.dayOfMonth)
        assertEquals(3, saved.travelDays)
    }

    /** Kernregressionstest: Eine neue Tour bekommt sofort eine echte, stabile id, ganz ohne Speichern-Button. */
    @Test
    fun newTour_isPersistedImmediatelyWithAStableId() {
        val repository = start()

        compose.onNodeWithText("Neue Tour").performClick()

        compose.onNodeWithText("Entwurf behalten").assertDoesNotExist()
        val created = repository.tours.single()
        assertTrue(created.id != 0L)
    }

    /**
     * Der eigentliche Auslöser dieses Umbaus: Die GPS-Aufzeichnung startet beim Ankreuzen direkt
     * gegen die schon existierende, echte Tour-id, ohne auf einen expliziten Speichern-Erfolg zu warten.
     */
    @Test
    fun newTour_trackSwitch_startsRecordingAgainstTheRealIdWithoutAnyExplicitSave() {
        TrackRecordingSettings.resetShared()
        val context = ApplicationProvider.getApplicationContext<Context>()
        shadowOf(context as android.app.Application).grantPermissions(
            "android.permission.ACCESS_FINE_LOCATION",
            "android.permission.ACCESS_COARSE_LOCATION",
            "android.permission.POST_NOTIFICATIONS",
        )
        val settings = TrackRecordingSettings.get(context)
        settings.enabled = true
        val repository = start()
        compose.onNodeWithText("Neue Tour").performClick()
        compose.waitForIdle()
        val tourId = repository.tours.single().id

        compose.onNode(hasText("GPS-Track aufzeichnen") and hasClickAction()).performClick()
        compose.waitForIdle()

        assertEquals(tourId, settings.trackedTourId)
        TrackRecordingSettings.resetShared()
    }

    @Test
    fun newTour_trackSwitch_showsTheBatteryHintOnlyOnTheFirstStart() {
        TrackRecordingSettings.resetShared()
        val context = ApplicationProvider.getApplicationContext<Context>()
        shadowOf(context as android.app.Application).grantPermissions(
            "android.permission.ACCESS_FINE_LOCATION",
            "android.permission.ACCESS_COARSE_LOCATION",
            "android.permission.POST_NOTIFICATIONS",
        )
        val settings = TrackRecordingSettings.get(context)
        settings.enabled = true
        start()
        compose.onNodeWithText("Neue Tour").performClick()
        compose.waitForIdle()
        val trackRow = compose.onNode(hasText("GPS-Track aufzeichnen") and hasClickAction())

        trackRow.performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Aufzeichnung im Hintergrund").assertExists()
        assertTrue(settings.batteryHintShown)
        compose.onNodeWithText("Jetzt nicht").performClick()
        trackRow.performClick()
        compose.waitForIdle()
        trackRow.performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Aufzeichnung im Hintergrund").assertDoesNotExist()
        TrackRecordingSettings.resetShared()
    }

    @Test
    fun newTour_showsAssignedVehicleWhenExactlyOneRealVehicleExists() {
        start(FakeVehicleRepository(listOf(defaultVehicle(id = 1, name = "Hymer B-Klasse"))))
        compose.onNodeWithText("Neue Tour").performClick()

        compose.onNodeWithText("Hymer B-Klasse").assertExists()
    }

    @Test
    fun newTour_prefillsStartDateAndNowButtonFillsEndDateAndTime() {
        val repository = start()
        compose.onNodeWithText("Neue Tour").performClick()

        // Das Startdatum ist heute vorbelegt; der einzige "Jetzt"-Button setzt daher das Enddatum.
        compose.onAllNodesWithText("Jetzt")[0].performClick()
        destinationField().performTextInput("Gardasee")
        leaveFormKeepingChanges()

        assertEquals(LocalDate.now(), repository.tours.single().startDate)
        assertEquals(LocalDate.now(), repository.tours.single().endDate)
        assertNotNull(repository.tours.single().endTime)
    }

    /**
     * Ohne Speichern-Button blockiert ein fehlendes Startdatum nichts mehr: Der Fehler erscheint
     * inline, sobald der Nutzer irgendein Feld bearbeitet hat, speichert aber trotzdem weiter -
     * mit dem heutigen Datum als unauffälligem Platzhalter, bis der Nutzer selbst eins wählt.
     */
    @Test
    fun typingWithPrefilledStartDateKeepsTheTourWithoutRequiredError() {
        val repository = start()
        compose.onNodeWithText("Neue Tour").performClick()
        destinationField().performTextInput("Gardasee")

        compose.onNodeWithText("Startdatum erforderlich").assertDoesNotExist()

        leaveFormKeepingChanges()
        compose.waitForIdle()

        val saved = repository.tours.single()
        assertEquals("Gardasee", saved.destination)
        assertEquals(LocalDate.now(), saved.startDate)
    }

    @Test
    fun editTour_updatesDetailAndList() {
        val repository = start(tour(id = 1, destination = "Gardasee"))

        compose.onNodeWithText("Gardasee").performClick()
        compose.onNodeWithContentDescription("Bearbeiten").performClick()
        destinationField().performTextReplacement("Comer See")
        leaveFormKeepingChanges()

        // Zurück in der Detailansicht: Der Titel zeigt das neue Ziel; eine eigene "Ziel"-Zeile gibt es
        // ohne gesetzten Namen nicht, das wäre doppelt zum Titel.
        compose.onNodeWithContentDescription("Bearbeiten").assertExists()
        compose.onAllNodesWithText("Comer See").assertCountEquals(1)
        compose.onNodeWithContentDescription("Zurück").performClick()
        compose.onNodeWithText("Comer See").assertExists()
        compose.onNodeWithText("Gardasee").assertDoesNotExist()
        assertEquals("Comer See", repository.tours.single().destination)
    }

    @Test
    fun finishRunningTourUsesTodayAndDerivedMetrics() {
        val today = LocalDate.now()
        val running = tour(id = 1, destination = "Lofoten").copy(
            startDate = today.minusDays(2),
            endDate = null,
            travelDays = 99,
            overnightStays = 99,
            distanceKm = 99,
        )
        val overnight = station(id = 1, tourId = running.id).copy(
            type = StationType.OVERNIGHT,
            date = today.minusDays(1),
            nights = 2,
        )
        val repository = start(FakeVehicleRepository(), listOf(overnight), running)

        compose.onNodeWithText("Lofoten").performClick()
        compose.onNodeWithText("Tour beenden").performScrollTo().performClick()
        compose.onNode(hasText("Tour beenden") and hasAnyAncestor(isDialog())).performClick()

        compose.onNodeWithText("Tour beendet").assertExists()
        val finished = repository.tours.single()
        assertEquals(today, finished.endDate)
        assertEquals(3, finished.travelDays)
        assertEquals(2, finished.overnightStays)
        assertEquals(0, finished.distanceKm)
    }

    @Test
    fun runningTourWithoutTrackShowsEstimatedDistanceFromStationCoordinates() {
        val today = LocalDate.now()
        val running = tour(id = 1, destination = "Lofoten").copy(startDate = today.minusDays(2), endDate = null)
        // 1° Breite sind etwa 111 km Luftlinie, mit dem Umrechnungsfaktor 1,3 geschätzt 145 km.
        val first = station(id = 1, tourId = running.id).copy(date = today.minusDays(2), latitude = 50.0, longitude = 10.0)
        val second = station(id = 2, tourId = running.id).copy(date = today.minusDays(1), latitude = 51.0, longitude = 10.0)
        start(FakeVehicleRepository(), listOf(first, second), running)

        compose.onNodeWithText("Lofoten").performClick()

        compose.onNodeWithText("≈ 145 km (geschätzt)").assertExists()
    }

    @Test
    fun runningTourCardShowsStatusAndCanFinishActiveRecording() {
        TrackRecordingSettings.resetShared()
        val settings = TrackRecordingSettings.get(ApplicationProvider.getApplicationContext<Context>())
        settings.activeRecording = ActiveRecording(tourId = 1, segment = 1)
        val today = LocalDate.now()
        val running = tour(id = 1, destination = "Lofoten").copy(startDate = today.minusDays(2), endDate = null)
        val repository = start(running)

        compose.onNodeWithText("Unterwegs seit", substring = true).assertExists()
        compose.onNodeWithText("Tour beenden").performClick()
        compose.onNode(hasText("Tour beenden") and hasAnyAncestor(isDialog())).performClick()

        compose.onNodeWithText("Tour beendet").assertExists()
        assertEquals(today, repository.tours.single().endDate)
        // Beenden aus der Liste stoppt eine laufende Aufzeichnung ebenso wie aus der Detailseite.
        assertNull(settings.activeRecording)
        TrackRecordingSettings.resetShared()
    }

    @Test
    fun listOffersNoDeleteAction() {
        start(tour(id = 1, destination = "Gardasee"))

        compose.onNodeWithContentDescription("Tour löschen").assertDoesNotExist()
    }

    @Test
    fun deleteTour_fromDetail_removesItAndOffersUndo() {
        val repository = start(tour(id = 1, destination = "Gardasee"))

        compose.onNodeWithText("Gardasee").performClick()
        deleteTourFromOverflowMenu()

        compose.onNodeWithText("Tourenlog").assertExists()
        compose.onNodeWithText("„Gardasee“ gelöscht").assertExists()
        compose.onNodeWithText("Halte Touren und einzelne Stationen fest. Eine Tour fasst die Stationen einer Reise zusammen. Deine Daten bleiben auf diesem Gerät, bis du sie selbst exportierst.").assertExists()
        assertEquals(0, repository.tours.size)
    }

    @Test
    fun deleteTour_undo_restoresIt() {
        val original = tour(id = 1, destination = "Gardasee")
        val repository = start(original)

        compose.onNodeWithText("Gardasee").performClick()
        deleteTourFromOverflowMenu()
        compose.onNodeWithText("Rückgängig").performClick()

        compose.onNodeWithText("Gardasee").assertExists()
        assertEquals(listOf(original), repository.tours)
    }

    @Test
    fun deleteTour_undo_restoresItsStationsAndRelinksTheirLogbookEntries() {
        val tour = tour(id = 1, destination = "Lofoten")
        val overnight = Station(
            id = 1,
            uuid = "station-1",
            vehicleId = 1,
            tourId = 1,
            type = StationType.SUPPLY,
            date = LocalDate.of(2026, 7, 4),
            services = setOf(StationService.CASSETTE),
            createdAt = Instant.EPOCH,
            updatedAt = Instant.EPOCH,
        )
        val linked = LogEntry(
            id = 1,
            uuid = "log-1",
            vehicleId = 1,
            type = LogType.CASSETTE_EMPTIED,
            date = overnight.date,
            createdAt = Instant.EPOCH,
            stationId = overnight.id,
        )
        val logs = FakeLogRepository(listOf(linked))
        val stations = FakeStationRepository(listOf(overnight), logs)
        startForStationUndo(stations, logs, tour)

        compose.onNodeWithText("Lofoten").performClick()
        deleteTourFromOverflowMenu()

        assertEquals(emptyList<Station>(), stations.stations)
        assertEquals(null, logs.entries.single().stationId)

        compose.onNodeWithText("Rückgängig").performClick()

        assertEquals(listOf(overnight), stations.stations)
        assertEquals(overnight.id, logs.entries.single().stationId)
    }

    @Test
    fun deleteTour_writeFails_keepsItAndReportsError() {
        val repository = start(tour(id = 1, destination = "Gardasee"))
        repository.failWrites = true

        compose.onNodeWithText("Gardasee").performClick()
        deleteTourFromOverflowMenu()

        compose.onNodeWithText("Tour konnte nicht gelöscht werden.").assertExists()
        compose.onNodeWithText("Gardasee").assertExists()
        assertEquals(1, repository.tours.size)
    }

    /**
     * Ohne Speichern-Button gibt es keinen abgelehnten Speicherversuch mehr, der Fehler erst
     * sichtbar macht - stattdessen zeigt das Formular sie inline, sobald der Nutzer ein Feld
     * bearbeitet hat, und meldet sie TalkBack über dieselbe Sprechblase wie zuvor.
     */
    @Test
    fun newTour_invalidCostShowsErrorInlineWithoutAnExplicitSave() {
        start()
        compose.onNodeWithText("Neue Tour").performClick()
        compose.waitForIdle()
        pickDay("Startdatum", 10)
        compose.onNodeWithText("Sonstige Kosten").performScrollTo().performClick()
        compose.onNode(hasSetTextAction() and hasText("Kosten (€)")).performTextInput("abc")

        compose.onNodeWithText("Bitte diese Felder prüfen: Kosten")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
    }

    @Test
    fun requiredFields_areMarkedUntilAnErrorReplacesTheHint() {
        start()
        compose.onNodeWithText("Neue Tour").performClick()

        compose.onNode(hasText("Startdatum") and hasClickAction()).assert(!hasText("Pflichtfeld"))
        compose.onNode(hasText("Enddatum") and hasClickAction()).assert(!hasText("Pflichtfeld"))
        destinationField().assert(!hasText("Pflichtfeld"))
        compose.onNodeWithText("Ohne Enddatum gilt diese Tour schon jetzt als laufend. Kennzahlen kommen automatisch dazu, sobald du sie beendest.").assertExists()
        compose.onNodeWithText("Kartenlink").assertDoesNotExist()
        compose.onNode(hasSetTextAction() and hasText("Notizen")).assert(!hasText("Pflichtfeld"))

        // Das vorbelegte Startdatum ist gültig; eine Eingabe macht daher keinen Startdatum-Fehler sichtbar.
        destinationField().performTextInput("x")

        compose.onNodeWithText("Bitte diese Felder prüfen: Startdatum").assertDoesNotExist()
    }

    @Test
    fun screenTitlesAndSections_areHeadings() {
        start(tour(id = 1, destination = "Gardasee").copy(notes = "Ruhiger Platz", mapLink = "https://example.org/karte"))
        compose.onNodeWithText("Tourenlog").assert(isHeading())

        compose.onNodeWithText("Gardasee").performClick()
        compose.onNode(hasText("Gardasee") and isHeading()).assertExists()
        // Die Notiz-Karte ist das letzte Element der Liste und steht außerhalb des von der LazyColumn
        // vorgehaltenen Bereichs; performScrollTo() braucht den Knoten dafür schon im Baum, scrollToIndex nicht.
        val detailList = compose.onNode(hasScrollAction())
        val lastIndex = checkNotNull(detailList.fetchSemanticsNode().config.getOrNull(SemanticsProperties.CollectionInfo)).rowCount - 1
        detailList.performScrollToIndex(lastIndex)
        compose.onNodeWithText("Notizen").assert(isHeading())
        compose.onNodeWithText("Notizen").performClick()
        compose.onNodeWithText("Kartenlink").assert(isHeading())

        compose.onNodeWithContentDescription("Zurück").performClick()
        compose.onNodeWithContentDescription("Übersicht").performClick()
        compose.onNodeWithText("Übersicht").assert(isHeading())
        compose.onNodeWithText("Gesamt").assert(isHeading())
    }

    @Test
    fun datePicker_usesGermanOnGermanDevice() {
        start()
        compose.onNodeWithText("Neue Tour").performClick()
        compose.onNodeWithContentDescription("Startdatum wählen").performClick()

        compose.onAllNodes(hasText("Montag", substring = true) and hasAnyAncestor(isDialog())).onFirst().assertExists()
        compose.onAllNodes(hasText("Monday", substring = true)).assertCountEquals(0)
    }

    @Test
    @Config(qualifiers = "en-rUS-w411dp-h891dp-xxhdpi")
    fun englishDevice_usesEnglishLabelsAndCalendar() {
        start()
        compose.onNodeWithText("Tour log").assertExists()
        compose.onNodeWithText("New tour").performClick()
        compose.onNodeWithContentDescription("Choose Start date").performClick()
        compose.onAllNodes(hasText("Monday", substring = true) and hasAnyAncestor(isDialog())).onFirst().assertExists()
        compose.onAllNodes(hasText("Montag", substring = true)).assertCountEquals(0)
    }

    @Test
    fun dateField_opensPickerViaScreenReaderClick() {
        start()
        compose.onNodeWithText("Neue Tour").performClick()

        val field = compose.onNode(hasText("Startdatum") and hasClickAction())
        field.assert(
            SemanticsMatcher("OnClick-Label") {
                it.config.getOrNull(SemanticsActions.OnClick)?.label == "Startdatum wählen"
            },
        )
        field.performSemanticsAction(SemanticsActions.OnClick)

        compose.onNodeWithText("OK").assertExists()
    }

    @Test
    fun dateField_opensPickerViaEnterKey() {
        start()
        compose.onNodeWithText("Neue Tour").performClick()

        val field = compose.onNode(hasText("Startdatum") and hasClickAction())
        field.requestFocus()
        field.performKeyInput { pressKey(Key.Enter) }

        compose.onNodeWithText("OK").assertExists()
    }

    @Test
    fun choiceField_namesGroupInEachOptionAndMarksSelection() {
        start()
        compose.onNodeWithText("Neue Tour").performClick()

        // Gruppenname nur einmal pro Option, nicht als eigener Fokusstopp.
        compose.onAllNodesWithText("Tourart").assertCountEquals(0)
        val vacation = compose.onNodeWithContentDescription("Tourart: Urlaub")
        vacation.performScrollTo().assertIsNotSelected().performClick()

        vacation.assertIsSelected()
        compose.onNodeWithContentDescription("Tourart: Wochenende").assertIsNotSelected()
    }

    @Test
    fun endDatePicker_disablesDaysBeforeStart() {
        start()
        compose.onNodeWithText("Neue Tour").performClick()
        pickDay("Startdatum", 10)

        compose.onNodeWithContentDescription("Enddatum wählen").performClick()
        compose.onNode(dayCell(9)).assertIsNotEnabled()
        compose.onNode(dayCell(10)).assertIsEnabled()
        compose.onNode(dayCell(11)).assertIsEnabled()
    }

    /** Ohne Speichern-Button zeigt sich ein Validierungsfehler einer bestehenden Tour sofort inline, kein Klick nötig. */
    @Test
    fun existingTour_invalidMapLinkShowsErrorInlineWithoutAnyExplicitSave() {
        start(tour(id = 1, destination = "Ostsee").copy(mapLink = "https://example.org/karte"))
        compose.onNodeWithText("Ostsee").performClick()
        compose.onNodeWithContentDescription("Bearbeiten").performClick()

        compose.onNode(hasSetTextAction() and hasText("Kartenlink")).performTextReplacement("kein link")

        compose.onNodeWithText("Nur http- oder https-Links").assertExists()
    }

    @Test
    fun completedTourMetricsAreExpandedWhenAlreadyFilledAndEndDateCanBeCleared() {
        val repository = start(tour(id = 1, destination = "Ostsee"))
        compose.onNodeWithText("Ostsee").performClick()
        compose.onNodeWithContentDescription("Bearbeiten").performClick()

        // Schon gespeicherte Kennzahlen sind sofort sichtbar, kein Aufklappen nötig.
        compose.onNodeWithText("Automatisch berechnet. Die gespeicherten Werte können angepasst werden.").assertExists()
        compose.onNode(hasSetTextAction() and hasText("Reisetage")).assertExists()
        // Lässt sich trotzdem einklappen.
        compose.onNodeWithText("Kennzahlen").performClick()
        compose.onNode(hasSetTextAction() and hasText("Reisetage")).assertDoesNotExist()
        compose.onNodeWithText("Kennzahlen").performClick()
        compose.onNode(hasSetTextAction() and hasText("Reisetage")).assertExists()

        compose.onNodeWithContentDescription("Enddatum löschen").performClick()
        // Ohne Enddatum sind die Felder nicht mehr editierbar, nur noch der statische Hinweis.
        compose.onNode(hasSetTextAction() and hasText("Reisetage")).assertDoesNotExist()
        leaveFormKeepingChanges()

        assertEquals(null, repository.tours.single().endDate)
    }

    @Test
    fun trackOption_isACheckboxThatTogglesImmediatelyInTheForm() {
        TrackRecordingSettings.resetShared()
        val settings = TrackRecordingSettings.get(ApplicationProvider.getApplicationContext<Context>())
        settings.enabled = true
        start()
        compose.onNodeWithText("Neue Tour").performClick()

        // Wie bei "Gerne wieder" bei Stationen ist die ganze Zeile der Umschalter, keine separate Switch-Wirkung erst beim Speichern.
        val trackRow = compose.onNode(hasText("GPS-Track aufzeichnen") and hasClickAction())
        trackRow.assertIsOff()
        trackRow.performClick()
        trackRow.assertIsOn()

        TrackRecordingSettings.resetShared()
    }

    @Test
    fun mapLinkFieldIsOnlyShownForLegacyTourWithLink() {
        start(tour(id = 1, destination = "Ostsee").copy(mapLink = "https://example.org/karte"))
        compose.onNodeWithText("Ostsee").performClick()
        compose.onNodeWithContentDescription("Bearbeiten").performClick()

        compose.onNode(hasSetTextAction() and hasText("Kartenlink")).assertExists()
    }

    /**
     * Ohne Speichern-Button gibt es keinen manuellen Wiederholungsversuch mehr: Ein fehlgeschlagener
     * Autosave meldet sich genauso wie zuvor, erholt sich aber selbst beim nächsten erfolgreichen
     * Schreibzugriff - hier ausgelöst durchs endgültige Sichern beim Verlassen des Formulars.
     */
    @Test
    fun newTourAutosave_writeFails_showsErrorAndRecoversOnTheNextWrite() {
        val repository = start()
        repository.failWrites = true

        compose.onNodeWithText("Neue Tour").performClick()

        compose.onNodeWithText("Tour konnte nicht gespeichert werden.").assertExists()
        assertEquals(0, repository.tours.size)

        repository.failWrites = false
        destinationField().performTextInput("Ostsee")
        leaveFormKeepingChanges()
        compose.waitForIdle()

        assertEquals(listOf("Ostsee"), repository.tours.map { it.destination })
    }

    /**
     * Der Konflikt "schon eine laufende Tour für dieses Fahrzeug" blockiert die Eingabe nicht mehr:
     * Er zeigt sich als dauerhafter Inline-Hinweis, lässt den Nutzer aber weitertippen und legt die
     * Tour erst an, sobald er sich auflöst.
     */
    @Test
    fun newTour_runningVehicleConflict_showsInlineHintWithoutBlockingInput() {
        val repository = start()
        repository.failWithRunningTourConflict = true

        compose.onNodeWithText("Neue Tour").performClick()

        compose.onNodeWithText("Für dieses Fahrzeug läuft bereits eine Tour.").assertExists()
        destinationField().performTextInput("Ostsee")
        compose.onNodeWithText("Für dieses Fahrzeug läuft bereits eine Tour.").assertExists()
        assertEquals(0, repository.tours.size)

        repository.failWithRunningTourConflict = false
        leaveFormKeepingChanges()
        compose.waitForIdle()

        assertEquals(listOf("Ostsee"), repository.tours.map { it.destination })
    }

    @Test
    fun exportCsv_readFails_reportsError() {
        val repository = start(tour(id = 1, destination = "Gardasee"))
        repository.failExportRead = true

        compose.onNodeWithContentDescription("Weitere Optionen").performClick()
        compose.onNodeWithText("Daten").performClick()
        compose.onNodeWithText("Als CSV exportieren").performClick()

        compose.onNodeWithText("CSV-Export fehlgeschlagen").assertExists()
        compose.onNodeWithText("Als CSV exportieren").assertIsEnabled()
    }

    @Test
    fun createTour_resetsSearchAndConfirmsSaving() {
        start(tour(id = 1, destination = "Gardasee"))
        compose.onNode(hasSetTextAction() and hasText("Name oder Ziel suchen")).performTextInput("garda")

        compose.onNodeWithText("Neue Tour").performClick()
        pickDay("Startdatum", 10)
        pickDay("Enddatum", 12)
        destinationField().performTextInput("Ostsee")
        leaveFormKeepingChanges()

        compose.onNodeWithText("Tour gespeichert").assertExists()
        compose.onNodeWithText("Ostsee").assertExists()
        compose.onNodeWithText("Gardasee").assertExists()
    }

    @Test
    fun list_offersNewTourFabAndOverviewInTopBar() {
        start(tour(id = 1, destination = "Gardasee"))

        compose.onNode(hasText("Neue Tour") and hasClickAction()).assertIsDisplayed()
        compose.onNodeWithContentDescription("Übersicht").performClick()

        compose.onNodeWithContentDescription("Zurück").assertExists()
        compose.onNodeWithText("Übersicht").assertExists()
    }

    /** Eine neue Tour speichert sich schon laufend selbst - ohne jede Eingabe bleibt also keine Karteileiche zurück. */
    @Test
    fun leavingNewTourWithoutAnyInput_discardsItSilentlyWithoutAsking() {
        val repository = start()
        compose.onNodeWithText("Neue Tour").performClick()
        compose.waitForIdle()
        assertEquals(1, repository.tours.size)

        compose.onNodeWithContentDescription("Zurück").performClick()

        compose.onNodeWithText("Tourentwurf verlassen?").assertDoesNotExist()
        assertEquals(0, repository.tours.size)
    }

    /** Mit einer sinnvollen Eingabe fragt das Verlassen nach; der lokale Entwurf bleibt wiederaufnehmbar. */
    @Test
    fun leavingNewTourAfterTyping_asksAndKeepingLeavesTheTour() {
        val repository = start()
        compose.onNodeWithText("Neue Tour").performClick()
        destinationField().performTextInput("Ostsee")

        compose.onNodeWithContentDescription("Zurück").performClick()
        compose.onNodeWithText("Tourentwurf verlassen?").assertExists()
        compose.onNodeWithText("Entwurf behalten").performClick()
        compose.waitForIdle()

        assertEquals(listOf("Ostsee"), repository.tours.map { it.destination })
    }

    /** "Verwerfen" löscht die automatisch angelegte neue Tour trotz sinnvoller Eingabe wieder komplett. */
    @Test
    fun leavingNewTourAfterTyping_discardingDeletesTheTour() {
        val repository = start()
        compose.onNodeWithText("Neue Tour").performClick()
        destinationField().performTextInput("Ostsee")

        compose.onNodeWithContentDescription("Zurück").performClick()
        compose.onNodeWithText("Tourentwurf verlassen?").assertExists()
        compose.onNodeWithText("Verwerfen").performClick()
        compose.waitForIdle()

        assertEquals(0, repository.tours.size)
    }

    /** Ein unverändertes Formular einer bestehenden Tour verlässt sich ohne jede Rückfrage. */
    @Test
    fun leavingUnmodifiedExistingTourEdit_leavesWithoutAsking() {
        start(tour(id = 1, destination = "Gardasee"))
        compose.onNodeWithText("Gardasee").performClick()
        compose.onNodeWithContentDescription("Bearbeiten").performClick()

        compose.onNodeWithContentDescription("Zurück").performClick()

        compose.onNodeWithText("Tourentwurf verlassen?").assertDoesNotExist()
        compose.onNodeWithContentDescription("Bearbeiten").assertExists()
    }

    /**
     * Das Bearbeiten einer bestehenden Tour fragt beim Verlassen mit echten Änderungen jetzt über
     * die Entwurf-Abfrage nach; Verwerfen setzt die Tour auf den beim Öffnen geladenen
     * Stand zurück, statt sie (wie bei einer neuen Tour) zu löschen.
     */
    @Test
    fun leavingDirtyExistingTourEdit_asksAndDiscardRevertsToTheOpenedState() {
        val repository = start(tour(id = 1, destination = "Gardasee"))
        compose.onNodeWithText("Gardasee").performClick()
        compose.onNodeWithContentDescription("Bearbeiten").performClick()
        destinationField().performTextReplacement("Ostsee")

        compose.onNodeWithContentDescription("Zurück").performClick()
        compose.onNodeWithText("Tourentwurf verlassen?").assertExists()
        compose.onNodeWithText("Hierbleiben").performClick()
        destinationField().assertExists()

        compose.onNodeWithContentDescription("Zurück").performClick()
        compose.onNodeWithText("Verwerfen").performClick()
        compose.onNodeWithContentDescription("Bearbeiten").assertExists()
        assertEquals("Gardasee", repository.tours.single().destination)
    }

    @Test
    fun createTour_withSecondCurrencyFromPicker() {
        val repository = start()
        compose.onNodeWithText("Neue Tour").performClick()
        pickDay("Startdatum", 10)
        pickDay("Enddatum", 12)
        destinationField().performTextInput("Lofoten")
        compose.onNodeWithText("Sonstige Kosten").performScrollTo().performClick()
        compose.onNode(hasSetTextAction() and hasText("Kosten (€)")).performScrollTo().performTextInput("12.50")
        compose.onNodeWithContentDescription("Betrag in EUR entfernen").assertDoesNotExist()

        compose.onNodeWithText("Weitere Währung").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Währung: Dänische Krone").performScrollTo().performClick()
        compose.onNodeWithText("EUR · Euro").assertDoesNotExist()
        compose.onNode(hasText("NOK · Norwegische Krone") and isSelectable()).performClick()
        compose.onNode(hasSetTextAction() and hasText("Kosten (NOK)")).performScrollTo().performTextInput("1.450")
        compose.onNodeWithContentDescription("Betrag in NOK entfernen").assertExists()
        leaveFormKeepingChanges()

        compose.onNodeWithText("Lofoten").assertExists()
        val nok = Currency.getInstance("NOK")
        assertEquals(listOf(Money(1_250, EUR), Money(145_000, nok)), repository.tours.single().costs)
    }

    /** Ein ungültiger Betrag zeigt den Fehler; die gesamte Eingabe bleibt als Rohentwurf erhalten. */
    @Test
    fun newTour_amountTooLarge_showsMaximumAndDoesNotPartiallyCommitInput() {
        val repository = start()
        compose.onNodeWithText("Neue Tour").performClick()
        pickDay("Startdatum", 10)
        pickDay("Enddatum", 12)
        destinationField().performTextInput("Lofoten")
        compose.onNodeWithText("Sonstige Kosten").performScrollTo().performClick()
        compose.onNode(hasSetTextAction() and hasText("Kosten (€)")).performScrollTo().performTextInput("100000000000,01")

        compose.onNodeWithText("Betrag zu groß, höchstens 100.000.000.000,00", substring = true).assertExists()

        leaveFormKeepingChanges()
        compose.waitForIdle()

        val saved = repository.tours.single()
        assertEquals("", saved.destination)
        assertEquals(emptyList<Money>(), saved.costs)
    }

    @Test
    fun newTour_startsWithLastUsedCurrency() {
        start(tour(id = 1, destination = "Lofoten").copy(costs = listOf(Money(10_000, Currency.getInstance("NOK")))))
        compose.onNodeWithText("Neue Tour").performClick()
        compose.onNodeWithText("Sonstige Kosten").performScrollTo().performClick()

        compose.onNode(hasSetTextAction() and hasText("Kosten (NOK)")).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun search_filtersListByDestination() {
        start(tour(id = 1, destination = "Gardasee"), tour(id = 2, destination = "Ostsee"))

        compose.onNode(hasSetTextAction() and hasText("Name oder Ziel suchen")).performTextInput("ost")

        compose.onNodeWithText("Ostsee").assertExists()
        compose.onNodeWithText("Gardasee").assertDoesNotExist()
    }

    @Test
    fun search_filtersListByName() {
        start(
            tour(id = 1, destination = "Gardasee").copy(name = "Familienurlaub"),
            tour(id = 2, destination = "Ostsee"),
        )

        compose.onNode(hasSetTextAction() and hasText("Name oder Ziel suchen")).performTextInput("familien")

        compose.onNodeWithText("Familienurlaub").assertExists()
        compose.onNodeWithText("Ostsee").assertDoesNotExist()
    }

    @Test
    fun tourCard_showsStopCountWhenAboveZeroButNotForTourWithoutStops() {
        val lofoten = tour(id = 1, destination = "Lofoten")
        val ostsee = tour(id = 2, destination = "Ostsee")
        val stations = listOf(
            station(id = 1, tourId = lofoten.id),
            station(id = 2, tourId = lofoten.id),
            station(id = 3, tourId = null),
        )
        start(FakeVehicleRepository(), stations, lofoten, ostsee)

        // Die Tourart steht bewusst nicht in der Kennzahlenzeile, sie ergibt sich meist schon aus dem Datum.
        compose.onNodeWithText("3 Reisetage · 2 Stationen").assertExists()
        compose.onNodeWithText("Wochenende").assertDoesNotExist()
        compose.onNodeWithText("Jahr 2025", substring = true).assertDoesNotExist()
    }

    @Test
    fun runningTour_showsLiveComputedTravelDaysInList() {
        val running = tour(id = 1, destination = "Lofoten").copy(
            startDate = LocalDate.now().minusDays(2),
            endDate = null,
            travelDays = 0,
        )
        start(running)

        // Der gespeicherte Wert ist 0 (frisch angelegte laufende Tour); die Karte zeigt live 3 Tage.
        compose.onNodeWithText("3 Reisetage", substring = true).assertExists()
    }

    private fun station(id: Long, tourId: Long?) = Station(
        id = id,
        vehicleId = 1,
        tourId = tourId,
        type = StationType.SIGHT,
        date = LocalDate.of(2025, 6, 2),
        createdAt = Instant.EPOCH,
        updatedAt = Instant.EPOCH,
    )

    private fun tour(id: Long, destination: String) = Tour(
        id = id,
        vehicleId = 1,
        startDate = LocalDate.of(2025, 6, 1),
        endDate = LocalDate.of(2025, 6, 3),
        destination = destination,
        tourType = TourType.WEEKEND,
        travelDays = 3,
        overnightStays = 2,
        distanceKm = 420,
        costs = listOf(Money(8_990, EUR)),
        notes = "",
        mapLink = null,
        createdAt = Instant.EPOCH,
        updatedAt = Instant.EPOCH,
    )
}
