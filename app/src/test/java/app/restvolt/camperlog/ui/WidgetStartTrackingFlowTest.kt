package app.restvolt.camperlog.ui

import android.content.Context
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import app.restvolt.camperlog.domain.Tour
import app.restvolt.camperlog.domain.TourType
import app.restvolt.camperlog.tracking.TrackRecordingService
import app.restvolt.camperlog.tracking.TrackRecordingSettings
import app.restvolt.camperlog.ui.theme.AccentColor
import app.restvolt.camperlog.ui.theme.CamperLogTheme
import app.restvolt.camperlog.ui.theme.ThemeMode
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate

/** Widget-Knopf "Aufzeichnung starten": die App öffnet die Tourdetailseite und startet über den gemeinsamen Startablauf. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "de-rDE-w411dp-h891dp-xxhdpi")
class WidgetStartTrackingFlowTest {

    @get:Rule
    val compose = createComposeRule()

    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val settings get() = TrackRecordingSettings.get(context)
    private var handled = 0

    @Before
    fun setUp() {
        TrackRecordingSettings.resetShared()
        context.getSharedPreferences("location", Context.MODE_PRIVATE).edit().putBoolean("enabled", true).commit()
    }

    @After
    fun tearDown() = TrackRecordingSettings.resetShared()

    private fun tour(endDate: LocalDate? = null) = Tour(
        id = 1,
        vehicleId = 1,
        startDate = LocalDate.of(2026, 7, 1),
        endDate = endDate,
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

    private fun open(tour: Tour) {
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
                    pendingStartTrackingTourId = 1,
                    onStartTrackingIntentHandled = { handled++ },
                    onAccentColorChange = { },
                    formDraftStore = FakeFormDraftStore(),
                ) {}
            }
        }
        compose.waitForIdle()
    }

    private fun grantLocation() {
        shadowOf(context as android.app.Application).grantPermissions(
            "android.permission.ACCESS_FINE_LOCATION",
            "android.permission.ACCESS_COARSE_LOCATION",
        )
    }

    @Test
    fun runningTourWithTrackingOn_startsTheRecordingThroughTheSharedFlow() {
        settings.enabled = true
        grantLocation()

        open(tour())

        val started = shadowOf(context as android.app.Application).nextStartedService
        assertEquals(TrackRecordingService::class.java.name, started.component?.className)
        assertEquals(1L, started.getLongExtra("tour_id", -1))
        assertEquals(1L, settings.trackedTourId)
        assertTrue(settings.batteryHintShown)
        assertTrue(handled >= 1)
    }

    @Test
    fun trackingSwitchOff_neverStartsAnything() {
        grantLocation()

        open(tour())

        assertNull(shadowOf(context as android.app.Application).nextStartedService)
        assertNull(settings.trackedTourId)
        assertTrue(handled >= 1)
    }

    @Test
    fun finishedTour_isMarkedHandledWithoutStarting() {
        settings.enabled = true
        grantLocation()

        open(tour(endDate = LocalDate.of(2026, 7, 5)))

        assertNull(shadowOf(context as android.app.Application).nextStartedService)
        assertNull(settings.trackedTourId)
        assertTrue(handled >= 1)
    }
}
