package app.restvolt.camperlog.widget

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "de-rDE")
class TrackWidgetLinesTest {

    private val resources = ApplicationProvider.getApplicationContext<Context>().resources
    private val at1432 = LocalDate.of(2026, 7, 10).atTime(14, 32).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private val at1530 = LocalDate.of(2026, 7, 10).atTime(15, 30).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun lines(state: TrackWidgetState) = trackWidgetLines(resources, Locale.GERMANY, state)

    @Test
    fun noTourSaysSoWithoutASecondLine() {
        assertEquals(TrackWidgetLines("Keine laufende Tour", null), lines(TrackWidgetState.NoTour))
    }

    @Test
    fun idleShowsTheTitleAndThatNothingIsRecorded() {
        assertEquals(TrackWidgetLines("Lofoten", "Keine Aufzeichnung"), lines(TrackWidgetState.Idle(1, "Lofoten")))
    }

    @Test
    fun recordingShowsTheStartTimeOfDayInTheDeviceFormat() {
        assertEquals(TrackWidgetLines("Aufzeichnung läuft seit 14:32", "Lofoten"), lines(TrackWidgetState.Recording(1, "Lofoten", at1432)))
        assertEquals(TrackWidgetLines("Aufzeichnung läuft", "Lofoten"), lines(TrackWidgetState.Recording(1, "Lofoten", null)))
    }

    @Test
    fun pausedShowsTheScheduledResumeOnlyWhenThereIsOne() {
        assertEquals(TrackWidgetLines("Pausiert bis 15:30", "Lofoten"), lines(TrackWidgetState.Paused(1, "Lofoten", at1530)))
        assertEquals(TrackWidgetLines("Pausiert", "Lofoten"), lines(TrackWidgetState.Paused(1, "Lofoten", null)))
        assertNull(lines(TrackWidgetState.NoTour).secondary)
    }
}
