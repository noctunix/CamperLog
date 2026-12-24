package app.restvolt.camperlog.widget

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.restvolt.camperlog.domain.LogType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LogbookWidgetFeedbackTest {

    private val zone = ZoneId.of("Europe/Berlin")
    private val noon = LocalDateTime.of(2026, 10, 5, 12, 0).atZone(zone).toInstant()
    private val preferences = ApplicationProvider.getApplicationContext<Context>()
        .getSharedPreferences("feedback-test", Context.MODE_PRIVATE)
    private val store = LogbookWidgetFeedbackStore(preferences)

    @Test
    fun feedbackIsActiveForTenMinutesAndNotAfter() {
        val feedback = LogRowFeedback.Recorded(7, noon)

        assertTrue(feedback.isActive(noon, zone))
        assertTrue(feedback.isActive(noon.plusSeconds(9 * 60 + 59), zone))
        assertFalse(feedback.isActive(noon.plusSeconds(10 * 60), zone))
    }

    @Test
    fun feedbackFromTheFutureIsNotActive() {
        assertFalse(LogRowFeedback.Recorded(7, noon.plusSeconds(60)).isActive(noon, zone))
    }

    @Test
    fun feedbackEndsAtMidnightEvenWithinTheWindow() {
        val late = LocalDateTime.of(2026, 10, 5, 23, 55).atZone(zone).toInstant()
        val feedback = LogRowFeedback.Recorded(7, late)

        assertTrue(feedback.isActive(late.plusSeconds(4 * 60), zone))
        assertFalse(feedback.isActive(late.plusSeconds(6 * 60), zone))
    }

    @Test
    fun storeReturnsEachKindOfFeedbackPerVehicleAndType() {
        store.put(1, LogType.CASSETTE_EMPTIED, LogRowFeedback.Recorded(7, noon), zone)
        store.put(1, LogType.FUELED, LogRowFeedback.RecordFailed(noon), zone)
        store.put(1, LogType.GAS_HEATER_RUN, LogRowFeedback.UndoFailed(9, noon), zone)
        store.put(2, LogType.CASSETTE_EMPTIED, LogRowFeedback.Recorded(8, noon), zone)

        assertEquals(
            mapOf(
                LogType.CASSETTE_EMPTIED to LogRowFeedback.Recorded(7, noon),
                LogType.GAS_HEATER_RUN to LogRowFeedback.UndoFailed(9, noon),
                LogType.FUELED to LogRowFeedback.RecordFailed(noon),
            ),
            store.active(1, noon, zone),
        )
        assertEquals(mapOf(LogType.CASSETTE_EMPTIED to LogRowFeedback.Recorded(8, noon)), store.active(2, noon, zone))
    }

    @Test
    fun storeDropsExpiredFeedback() {
        store.put(1, LogType.CASSETTE_EMPTIED, LogRowFeedback.Recorded(7, noon), zone)

        assertEquals(emptyMap<LogType, LogRowFeedback>(), store.active(1, noon.plusSeconds(11 * 60), zone))
    }

    @Test
    fun clearRemovesOnlyThatRow() {
        store.put(1, LogType.CASSETTE_EMPTIED, LogRowFeedback.Recorded(7, noon), zone)
        store.put(1, LogType.FUELED, LogRowFeedback.Recorded(8, noon), zone)

        store.clear(1, LogType.CASSETTE_EMPTIED)

        assertEquals(setOf(LogType.FUELED), store.active(1, noon, zone).keys)
    }

    @Test
    fun putPrunesExpiredAndUnreadableEntries() {
        store.put(1, LogType.CASSETTE_EMPTIED, LogRowFeedback.Recorded(7, noon), zone)
        preferences.edit().putString("1:FUELED", "kaputt").apply()

        store.put(2, LogType.FUELED, LogRowFeedback.Recorded(8, noon.plusSeconds(20 * 60)), zone)

        assertEquals(setOf("2:FUELED"), preferences.all.keys)
    }

    @Test
    fun unreadableEntriesAreIgnored() {
        preferences.edit()
            .putString("1:CASSETTE_EMPTIED", "R|abc|1")
            .putString("1:FUELED", "X|1|1")
            .putString("1:GAS_HEATER_RUN", "R|1")
            .apply()

        assertEquals(emptyMap<LogType, LogRowFeedback>(), store.active(1, Instant.ofEpochMilli(1), ZoneOffset.UTC))
    }
}
