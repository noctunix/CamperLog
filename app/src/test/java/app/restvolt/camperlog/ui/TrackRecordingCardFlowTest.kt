package app.restvolt.camperlog.ui

import android.content.Context
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import app.restvolt.camperlog.domain.EUR
import app.restvolt.camperlog.domain.Money
import app.restvolt.camperlog.domain.Tour
import app.restvolt.camperlog.domain.TourType
import app.restvolt.camperlog.domain.TrackPoint
import app.restvolt.camperlog.tracking.ActiveRecording
import app.restvolt.camperlog.tracking.TrackRecordingService
import app.restvolt.camperlog.tracking.TrackRecordingSettings
import app.restvolt.camperlog.ui.theme.CamperLogTheme
import app.restvolt.camperlog.ui.theme.AccentColor
import app.restvolt.camperlog.ui.theme.ThemeMode
import java.time.Instant
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Karte "Track" im Tourdetail: Sichtbarkeit, Schalter mit Akkuhinweis, Pausieren/Fortsetzen, Löschen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "de-rDE-w411dp-h891dp-xxhdpi")
class TrackRecordingCardFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val settings get() = TrackRecordingSettings.get(context)

    @Before
    fun setUp() {
        TrackRecordingSettings.resetShared()
        // Standort-Schalter an: sonst entzöge ein Ausschalten die Berechtigung, was Robolectric nicht kann.
        context.getSharedPreferences("location", Context.MODE_PRIVATE).edit().putBoolean("enabled", true).commit()
    }

    @After
    fun tearDown() {
        TrackRecordingSettings.resetShared()
    }

    private fun openTour(
        tracks: FakeTrackRepository = FakeTrackRepository(),
        scrollTo: String? = "Für diese Tour aufzeichnen",
        running: Boolean = false,
        enableTracking: Boolean = true,
    ) {
        if (enableTracking) settings.enabled = true
        val firstTour = lofoten(1).let { if (running) it.copy(endDate = null) else it }
        compose.setContent {
            CamperLogTheme {
                CamperLogNavHost(FakeTourRepository(listOf(firstTour, lofoten(2).copy(destination = "Dolomiten"))), FakeVehicleRepository(), FakeLogRepository(), FakeStationRepository(), FakeExchangeRateRepository(), FakeVehicleDocumentRepository(), FakeDiaryEntryRepository(), FakeChecklistRepository(), FakeChecklistTemplateRepository(), FakeAttachmentRepository(), FakeAttachmentFileStore(), FakeBackupImporter(), ThemeMode.SYSTEM, AccentColor.AZURE, canShowStartDialogs = false, countryLookup = FakeCountryLookupRepository(), tracks = tracks, onAccentColorChange = { }, formDraftStore = FakeFormDraftStore()) { }
            }
        }
        // Mit gesetztem trackedTourId zeigt auch die Aufzeichnungsleiste den Tournamen; auf der Liste zählt nur die Karte.
        compose.onNode(hasText("Lofoten") and hasAnyAncestor(hasScrollAction())).performClick()
        if (scrollTo != null) compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(scrollTo))
    }

    private fun grantLocation() {
        shadowOf(compose.activity.application).grantPermissions(
            "android.permission.ACCESS_FINE_LOCATION",
            "android.permission.ACCESS_COARSE_LOCATION",
            "android.permission.POST_NOTIFICATIONS",
        )
    }

    @Test
    fun finishedTourWithoutPoints_hidesTheCard() {
        openTour(scrollTo = null)

        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Stationen", substring = true))
        compose.onNodeWithText("Für diese Tour aufzeichnen").assertDoesNotExist()
        compose.onNodeWithText("Track").assertDoesNotExist()
    }

    @Test
    fun finishedTourWithPoints_onlyOffersDeleteWithoutASwitch() {
        val tracks = FakeTrackRepository(listOf(point(1, 1, 0)))
        openTour(tracks, scrollTo = "Track löschen")

        compose.onNodeWithText("Für diese Tour aufzeichnen").assertDoesNotExist()
    }

    @Test
    fun inactiveTracking_requiresExplicitActivationBeforeStarting() {
        grantLocation()
        openTour(running = true, enableTracking = false, scrollTo = "Für diese Tour aufzeichnen · Nicht aktiviert")
        compose.onNodeWithText("Für diese Tour aufzeichnen · Nicht aktiviert").performClick()
        assertFalse(settings.enabled)
        compose.onNodeWithText("Aktivieren").performClick()
        assertTrue(settings.enabled)
        assertNull(settings.trackedTourId)
        assertNull(shadowOf(compose.activity.application).nextStartedService)

        compose.onNodeWithText("Für diese Tour aufzeichnen").performClick()

        assertTrue(settings.enabled)
        assertEquals(1L, settings.trackedTourId)
        val started = shadowOf(compose.activity.application).nextStartedService
        assertEquals(TrackRecordingService::class.java.name, started.component?.className)
    }

    @Test
    fun firstSwitchOn_showsBatteryHintOnceAndStartsTheService() {
        grantLocation()
        openTour(running = true)
        compose.onNodeWithText("Noch kein Track aufgezeichnet.").assertExists()

        compose.onNodeWithText("Für diese Tour aufzeichnen").performClick()

        compose.onNodeWithText("Aufzeichnung im Hintergrund").assertExists()
        val started = shadowOf(compose.activity.application).nextStartedService
        assertEquals(TrackRecordingService::class.java.name, started.component?.className)
        assertEquals(1L, started.getLongExtra("tour_id", -1))
        assertTrue(settings.batteryHintShown)

        compose.onNodeWithText("Jetzt nicht").performClick()
        // Stoppen und erneut starten: der Hinweis erscheint beim zweiten Mal nicht mehr.
        compose.onNodeWithText("Aufzeichnung beenden").performClick()
        compose.onNodeWithText("Für diese Tour aufzeichnen").performClick()
        compose.onNodeWithText("Aufzeichnung im Hintergrund").assertDoesNotExist()
    }

    @Test
    fun runningRecording_showsIntervalAndOffersPause() {
        settings.trackedTourId = 1
        settings.activeRecording = ActiveRecording(tourId = 1, segment = 1)
        grantLocation()
        openTour(running = true, scrollTo = "Aufzeichnung pausieren")

        compose.onNodeWithText("Aufzeichnung läuft, Position alle 15 min.").assertExists()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
    }

    @Test
    fun pausing_opensDurationDialogAndWithoutAChoiceKeepsTheTourMarkedAndOffersResume() {
        settings.trackedTourId = 1
        settings.activeRecording = ActiveRecording(tourId = 1, segment = 1)
        grantLocation()
        openTour(running = true, scrollTo = "Aufzeichnung pausieren")

        compose.onNodeWithText("Aufzeichnung pausieren").performClick()
        compose.onNodeWithText("Automatisch fortsetzen nach").assertExists()
        compose.onNodeWithText("Ohne automatisches Fortsetzen").performClick()

        assertNull(settings.activeRecording)
        assertNull(settings.scheduledResumeAtMillis)
        assertEquals(1L, settings.trackedTourId)
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Aufzeichnung pausiert."))
        compose.onNodeWithText("Aufzeichnung pausiert.").assertExists()
        compose.onNodeWithText("Aufzeichnung fortsetzen").assertExists()
    }

    @Test
    fun pauseDurationDialog_offersAllDurationsAndCancelLeavesTheRecordingRunning() {
        settings.trackedTourId = 1
        settings.activeRecording = ActiveRecording(tourId = 1, segment = 1)
        grantLocation()
        openTour(running = true, scrollTo = "Aufzeichnung pausieren")

        compose.onNodeWithText("Aufzeichnung pausieren").performClick()
        compose.onNodeWithText("Ohne automatisches Fortsetzen").assertExists()
        compose.onNodeWithText("30 min").assertExists()
        compose.onNodeWithText("1 h").assertExists()
        compose.onNodeWithText("3 h").assertExists()
        compose.onNodeWithText("8 h").assertExists()
        compose.onNodeWithText("1 Tag").assertExists()
        compose.onNodeWithText("Abbrechen").performClick()

        assertEquals(ActiveRecording(1, 1), settings.activeRecording)
    }

    @Test
    fun choosingADuration_pausesAndSchedulesAnAutoResumeHint() {
        settings.trackedTourId = 1
        settings.activeRecording = ActiveRecording(tourId = 1, segment = 1)
        grantLocation()
        openTour(running = true, scrollTo = "Aufzeichnung pausieren")

        compose.onNodeWithText("Aufzeichnung pausieren").performClick()
        compose.onNodeWithText("1 h").performClick()

        assertNull(settings.activeRecording)
        assertNotNull(settings.scheduledResumeAtMillis)
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Setzt automatisch um", substring = true))
        compose.onNodeWithText("Setzt automatisch um", substring = true).assertExists()
    }

    @Test
    fun resumedAfterTimedPause_showsTheHintOnceAndClearsTheFlag() {
        settings.trackedTourId = 1
        settings.activeRecording = ActiveRecording(tourId = 1, segment = 1)
        settings.resumedAfterTimedPause = true
        grantLocation()
        openTour(running = true, scrollTo = "Aufzeichnung pausieren")

        compose.onNodeWithText("Nach der gewählten Pause automatisch fortgesetzt.").assertExists()
        assertFalse(settings.resumedAfterTimedPause)
    }

    @Test
    fun resuming_startsTheServiceAgainForTheSameTour() {
        settings.trackedTourId = 1
        grantLocation()
        openTour(running = true, scrollTo = "Aufzeichnung fortsetzen")

        compose.onNodeWithText("Aufzeichnung fortsetzen").performClick()

        val started = shadowOf(compose.activity.application).nextStartedService
        assertEquals(TrackRecordingService::class.java.name, started.component?.className)
        assertEquals(1L, started.getLongExtra("tour_id", -1))
    }

    @Test
    fun pausedByReboot_showsTheRebootHintInsteadOfTheNormalPausedText() {
        settings.trackedTourId = 1
        settings.pausedByReboot = true
        grantLocation()
        openTour(running = true, scrollTo = "Aufzeichnung fortsetzen")

        compose.onNodeWithText("Durch einen Geräteneustart unterbrochen.").assertExists()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        compose.onNodeWithText("Aufzeichnung pausiert.").assertDoesNotExist()
    }

    @Test
    fun resumingAfterPausedByReboot_clearsTheRebootMarker() {
        settings.trackedTourId = 1
        settings.pausedByReboot = true
        grantLocation()
        openTour(running = true, scrollTo = "Aufzeichnung fortsetzen")

        compose.onNodeWithText("Aufzeichnung fortsetzen").performClick()

        assertFalse(settings.pausedByReboot)
    }

    @Test
    fun resumedAfterBoot_showsTheHintOnceAndClearsTheFlag() {
        settings.trackedTourId = 1
        settings.activeRecording = ActiveRecording(tourId = 1, segment = 1)
        settings.resumedAfterBoot = true
        grantLocation()
        openTour(running = true, scrollTo = "Aufzeichnung pausieren")

        compose.onNodeWithText("Nach einem Geräteneustart automatisch fortgesetzt.").assertExists()
        assertFalse(settings.resumedAfterBoot)
    }

    @Test
    fun switchingOffEndsTheRecordingAndClearsTheMarker() {
        settings.trackedTourId = 1
        settings.activeRecording = ActiveRecording(tourId = 1, segment = 1)
        grantLocation()
        openTour(running = true)

        compose.onNodeWithText("Für diese Tour aufzeichnen").performClick()

        compose.onNodeWithText("Aufzeichnung läuft", substring = true).assertDoesNotExist()
        assertNull(settings.activeRecording)
        assertNull(settings.trackedTourId)
    }

    @Test
    fun recordingForAnotherTour_isMentioned() {
        settings.trackedTourId = 2
        openTour(running = true)

        compose.onNodeWithText("Für eine andere Tour läuft gerade eine Aufzeichnung. Ein Start hier beendet sie.").assertExists()
    }

    @Test
    fun deletingTheTrack_asksFirstAndClearsIt() {
        val tracks = FakeTrackRepository(listOf(point(1, 1, 0), point(1, 1, 60), point(1, 2, 120), point(2, 1, 0)))
        openTour(tracks, scrollTo = "Track löschen")
        compose.onNodeWithText("0,0 km · 3 Punkte · 2 Aufzeichnungen").assertExists()

        compose.onNodeWithText("Track löschen").performClick()
        compose.onNodeWithText("Alle 3 aufgezeichneten Punkte dieser Tour werden gelöscht. Die Stationen bleiben.").assertExists()
        compose.onNodeWithText("Abbrechen").performClick()
        assertEquals(4, tracks.points.size)

        compose.onNodeWithText("Track löschen").performClick()
        compose.onNode(hasText("Track löschen") and hasClickActionInDialog()).performClick()

        // Enddatum gesetzt und keine Punkte mehr: Die Karte verschwindet jetzt ganz.
        compose.onNodeWithText("Track").assertDoesNotExist()
        assertEquals(listOf(2L), tracks.points.map { it.tourId })
    }

    @Test
    fun deleteIsDisabledWhileRecordingThisTour() {
        settings.trackedTourId = 1
        settings.activeRecording = ActiveRecording(tourId = 1, segment = 2)
        grantLocation()
        openTour(FakeTrackRepository(listOf(point(1, 1, 0))), scrollTo = "Track löschen")

        compose.onNodeWithText("Track löschen").assertIsNotEnabled()
    }

    private fun hasClickActionInDialog() = androidx.compose.ui.test.hasAnyAncestor(androidx.compose.ui.test.isDialog())

    @Test
    fun trackLength_isShownWithoutJoiningSegments() {
        // 0.01° Breite sind etwa 1112 m; der Sprung zwischen den Segmenten zählt nicht.
        val tracks = FakeTrackRepository(
            listOf(point(1, 1, 0), point(1, 1, 60, latitude = 68.21), point(1, 2, 120, latitude = 69.0), point(1, 2, 180, latitude = 69.01)),
        )
        openTour(tracks, scrollTo = "Track löschen")
        compose.onNodeWithText("2,2 km · 4 Punkte · 2 Aufzeichnungen").assertExists()
    }

    @Test
    fun trackWithAGap_showsTheGapLineAndTheInfoButtonOpensTheList() {
        // 0,05° Breite sind etwa 5,6 km in 20 Minuten: weder Stillstand noch kurzer Sprung.
        val tracks = FakeTrackRepository(listOf(point(1, 1, 0), point(1, 1, 20 * 60, latitude = 68.25)))
        openTour(tracks, scrollTo = "1 Lücke ohne Positionen (20 min, 5,6 km)")

        compose.onNodeWithText("1 Lücke ohne Positionen (20 min, 5,6 km)").assertExists()
        compose.onNodeWithContentDescription("Zu den Lücken im Track").performSemanticsAction(SemanticsActions.OnClick)

        compose.onNodeWithText("Lücken im Track").assertExists()
        compose.onNode(hasText("(20 min, 5,6 km)", substring = true) and hasAnyAncestor(isDialog())).assertExists()
        compose.onNodeWithText("Akkuoptimierung öffnen").assertExists()
    }

    @Test
    fun trackWithoutAGap_showsNoGapLine() {
        val tracks = FakeTrackRepository(listOf(point(1, 1, 0), point(1, 1, 5 * 60, latitude = 68.25), point(1, 1, 7 * 60 * 60, latitude = 68.25)))
        openTour(tracks, scrollTo = "Track löschen")

        compose.onNodeWithText("ohne Positionen", substring = true).assertDoesNotExist()
        compose.onNodeWithContentDescription("Zu den Lücken im Track").assertDoesNotExist()
    }

    private fun point(tourId: Long, segment: Int, seconds: Long, latitude: Double = 68.2) = TrackPoint(
        tourId = tourId,
        segment = segment,
        recordedAt = Instant.ofEpochSecond(1_600_000_000 + seconds),
        latitude = latitude,
        longitude = 13.6,
    )

    private fun lofoten(id: Long) = Tour(
        id = id,
        vehicleId = 1,
        startDate = LocalDate.of(2020, 7, 4),
        endDate = LocalDate.of(2020, 7, 17),
        destination = "Lofoten",
        tourType = TourType.VACATION,
        travelDays = 14,
        overnightStays = 13,
        distanceKm = 3420,
        costs = listOf(Money(48_650, EUR)),
        notes = "",
        mapLink = null,
        createdAt = Instant.EPOCH,
        updatedAt = Instant.EPOCH,
    )
}
