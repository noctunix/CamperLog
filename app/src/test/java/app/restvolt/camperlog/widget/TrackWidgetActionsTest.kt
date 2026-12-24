package app.restvolt.camperlog.widget

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.restvolt.camperlog.domain.DiagnosticsLogSource
import app.restvolt.camperlog.tracking.ActiveRecording
import app.restvolt.camperlog.tracking.TrackRecordingService
import app.restvolt.camperlog.tracking.TrackRecordingSettings
import app.restvolt.camperlog.ui.FakeDiagnosticsLogRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TrackWidgetActionsTest {

    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val now = Instant.parse("2026-10-05T10:00:00Z")
    private val diagnostics = FakeDiagnosticsLogRepository()
    private val store by lazy { TrackWidgetFeedbackStore(context.getSharedPreferences("track-actions-test", Context.MODE_PRIVATE)) }

    @Before
    fun setUp() = TrackRecordingSettings.resetShared()

    @After
    fun tearDown() {
        TrackRecordingSettings.resetShared()
        context.getSharedPreferences(TrackRecordingSettings.PREFERENCES_NAME, Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun actions(pause: () -> Boolean = { true }, stop: () -> Boolean = { true }) =
        TrackWidgetActions(pause, stop, store, diagnostics, now = { now })

    @Test
    fun deliveredActionsReportSuccessAndClearAnEarlierFailure() = runTest {
        store.markFailed(now)

        assertTrue(actions().pause())
        assertFalse(store.isFailed(now))
        store.markFailed(now)
        assertTrue(actions().stop())
        assertFalse(store.isFailed(now))
        assertTrue(diagnostics.observeAll().first().isEmpty())
    }

    @Test
    fun anUndeliveredActionIsLoggedAndShownAsFailureForAShortWhile() = runTest {
        assertFalse(actions(pause = { false }).pause())

        assertTrue(store.isFailed(now.plusSeconds(60)))
        assertFalse(store.isFailed(now.plus(TRACK_WIDGET_FAILURE_WINDOW)))
        assertEquals(DiagnosticsLogSource.WIDGET, diagnostics.observeAll().first().single().source)
    }

    @Test
    fun aThrowingActionIsLoggedInsteadOfCrashing() = runTest {
        assertFalse(actions(stop = { error("boom") }).stop())

        assertTrue(store.isFailed(now))
        assertTrue(diagnostics.observeAll().first().single().message.contains("boom"))
    }

    @Test
    fun theWidgetReusesTheServiceEntryPointsOfTheNotification() = runTest {
        val settings = TrackRecordingSettings.get(context)
        settings.trackedTourId = 4
        settings.activeRecording = ActiveRecording(4, 1)
        val widget = TrackWidgetActions({ TrackRecordingService.pause(context) }, { TrackRecordingService.stop(context) }, store, diagnostics)
        val app = context as Application

        assertTrue(widget.pause())
        assertTrue(shadowOf(app).nextStartedService.action!!.endsWith(".PAUSE"))
        assertNull(settings.activeRecording)
        assertEquals(4L, settings.trackedTourId)

        assertTrue(widget.stop())
        assertTrue(shadowOf(app).nextStartedService.action!!.endsWith(".STOP"))
        assertNull(settings.trackedTourId)
    }

    @Test
    fun failureOlderThanTheWindowOrFromTheFutureIsNotShown() {
        store.markFailed(now)

        assertFalse(store.isFailed(now.plus(Duration.ofMinutes(5))))
        assertFalse(store.isFailed(now.minusSeconds(1)))
    }
}
