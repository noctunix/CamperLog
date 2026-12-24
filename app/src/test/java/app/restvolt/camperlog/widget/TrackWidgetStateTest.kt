package app.restvolt.camperlog.widget

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.restvolt.camperlog.data.LocationPermissionRevoker
import app.restvolt.camperlog.domain.Tour
import app.restvolt.camperlog.domain.TourType
import app.restvolt.camperlog.domain.Vehicle
import app.restvolt.camperlog.tracking.ActiveRecording
import app.restvolt.camperlog.tracking.TrackRecordingSettings
import app.restvolt.camperlog.ui.FakeTourRepository
import app.restvolt.camperlog.ui.FakeVehicleRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate

private object StateTestRevoker : LocationPermissionRevoker {
    override fun revokeOnKill() = Unit
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TrackWidgetStateTest {

    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val now = 1_000_000L
    private val vehicle = Vehicle(id = 1, uuid = "v1", name = "Bulli", createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH)
    private val idle = TrackingSnapshot(active = null, trackedTourId = null, startedAtMillis = null, scheduledResumeAtMillis = null)

    @After
    fun clear() {
        context.getSharedPreferences(TrackRecordingSettings.PREFERENCES_NAME, Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun state(tours: List<Tour>, tracking: TrackingSnapshot = idle, vehicle: Vehicle = this.vehicle) =
        trackWidgetState(vehicle, tours, tracking, now, "Tour")

    @Test
    fun withoutARunningTourOfTheVehicle_thereIsNothingToRecord() {
        assertEquals(TrackWidgetState.NoTour, state(emptyList()))
        assertEquals(TrackWidgetState.NoTour, state(listOf(tour(1, end = LocalDate.of(2026, 7, 9)))))
        assertEquals(TrackWidgetState.NoTour, state(listOf(tour(2, vehicleId = 2))))
    }

    @Test
    fun demoVehicleAndDemoToursAreIgnored() {
        assertEquals(TrackWidgetState.NoTour, state(listOf(tour(1)), vehicle = vehicle.copy(isDemo = true)))
        assertEquals(TrackWidgetState.NoTour, state(listOf(tour(1, isDemo = true))))
    }

    @Test
    fun runningTourWithoutRecording_isIdleWithItsTitle() {
        assertEquals(TrackWidgetState.Idle(1, "Lofoten"), state(listOf(tour(1, destination = "Lofoten"))))
        assertEquals(TrackWidgetState.Idle(1, "Tour"), state(listOf(tour(1))))
    }

    @Test
    fun activeRecordingOfTheTour_isRecordingSinceTheSegmentStart() {
        val tracking = TrackingSnapshot(ActiveRecording(1, 2), trackedTourId = 1, startedAtMillis = 500L, scheduledResumeAtMillis = null)

        assertEquals(TrackWidgetState.Recording(1, "Tour", 500L), state(listOf(tour(1)), tracking))
        assertEquals(TrackWidgetState.Recording(1, "Tour", null), state(listOf(tour(1)), tracking.copy(startedAtMillis = null)))
    }

    @Test
    fun trackedTourWithoutActiveRecording_isPausedWithTheFutureAutoResume() {
        val paused = TrackingSnapshot(active = null, trackedTourId = 1, startedAtMillis = null, scheduledResumeAtMillis = now + 60_000)

        assertEquals(TrackWidgetState.Paused(1, "Tour", now + 60_000), state(listOf(tour(1)), paused))
        assertEquals(TrackWidgetState.Paused(1, "Tour", null), state(listOf(tour(1)), paused.copy(scheduledResumeAtMillis = now - 1)))
        assertEquals(TrackWidgetState.Paused(1, "Tour", null), state(listOf(tour(1)), paused.copy(scheduledResumeAtMillis = null)))
    }

    @Test
    fun recordingOfAnotherTour_leavesTheRunningTourIdle() {
        val elsewhere = TrackingSnapshot(ActiveRecording(9, 1), trackedTourId = 9, startedAtMillis = 5L, scheduledResumeAtMillis = null)

        assertEquals(TrackWidgetState.Idle(1, "Tour"), state(listOf(tour(1)), elsewhere))
    }

    @Test
    fun observedState_followsTheStoredRecordingState() = runTest {
        val settings = TrackRecordingSettings(context, StateTestRevoker)
        val states = mutableListOf<TrackWidgetState>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            observeTrackWidgetState(FakeVehicleRepository(), FakeTourRepository(listOf(tour(1))), settings, { now }, "Tour").collect { states += it }
        }

        settings.trackedTourId = 1
        settings.recordingStartedAtMillis = 700L
        settings.activeRecording = ActiveRecording(1, 1)
        settings.activeRecording = null
        settings.trackedTourId = null
        job.cancel()

        assertEquals(
            listOf(
                TrackWidgetState.Idle(1, "Tour"),
                TrackWidgetState.Paused(1, "Tour", null),
                TrackWidgetState.Recording(1, "Tour", 700L),
                TrackWidgetState.Paused(1, "Tour", null),
                TrackWidgetState.Idle(1, "Tour"),
            ),
            states,
        )
    }

    private fun tour(
        id: Long,
        vehicleId: Long = 1,
        end: LocalDate? = null,
        destination: String = "",
        isDemo: Boolean = false,
    ) = Tour(
        id = id,
        vehicleId = vehicleId,
        startDate = LocalDate.of(2026, 7, 8),
        endDate = end,
        destination = destination,
        tourType = TourType.VACATION,
        travelDays = 0,
        overnightStays = 0,
        distanceKm = 0,
        costs = emptyList(),
        notes = "",
        mapLink = null,
        createdAt = Instant.EPOCH,
        updatedAt = Instant.EPOCH,
        isDemo = isDemo,
    )
}
