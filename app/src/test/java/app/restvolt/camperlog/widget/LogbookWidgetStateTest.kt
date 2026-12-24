package app.restvolt.camperlog.widget

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.restvolt.camperlog.domain.LogType
import app.restvolt.camperlog.ui.FakeLogRepository
import app.restvolt.camperlog.ui.FakeVehicleRepository
import app.restvolt.camperlog.ui.defaultVehicle
import app.restvolt.camperlog.ui.logbook.LogbookUiState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en")
class LogbookWidgetStateTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val today = LocalDate.of(2026, 10, 5)
    private val now = Instant.parse("2026-10-05T10:00:00Z")
    private val zone = ZoneId.of("UTC")
    private val store = LogbookWidgetFeedbackStore(context.getSharedPreferences("state-test", Context.MODE_PRIVATE))

    @Test
    fun rowsFollowTheTypesAndOrderOfTheLogbookTab() {
        val state = logbookWidgetState(defaultVehicle(1, "Bulli"), emptyMap(), emptyMap(), "Fallback") as LogbookWidgetState.Shown

        assertEquals(LogbookUiState().tiles.map { it.type }, state.rows.map { it.type })
    }

    @Test
    fun rowsCarryLatestDateAndFeedbackOfTheirType() {
        val feedback = LogRowFeedback.Recorded(5, now)

        val state = logbookWidgetState(
            vehicle = defaultVehicle(3, "Bulli"),
            latest = mapOf(LogType.FUELED to today.minusDays(2)),
            feedback = mapOf(LogType.CASSETTE_EMPTIED to feedback),
            fallbackName = "Fallback",
        ) as LogbookWidgetState.Shown

        assertEquals(3L, state.vehicleId)
        assertEquals("Bulli", state.vehicleName)
        assertEquals(LogWidgetRow(LogType.FUELED, today.minusDays(2), null), state.rows.first { it.type == LogType.FUELED })
        assertEquals(LogWidgetRow(LogType.CASSETTE_EMPTIED, null, feedback), state.rows.first { it.type == LogType.CASSETTE_EMPTIED })
    }

    @Test
    fun aVehicleWithoutNameUsesTheFallback() {
        val state = logbookWidgetState(defaultVehicle(1, ""), emptyMap(), emptyMap(), "My camper") as LogbookWidgetState.Shown

        assertEquals("My camper", state.vehicleName)
    }

    @Test
    fun theDemoVehicleIsEmpty() {
        val demo = defaultVehicle(1, "Demo").copy(isDemo = true)

        assertEquals(LogbookWidgetState.Empty, logbookWidgetState(demo, mapOf(LogType.FUELED to today), emptyMap(), "Fallback"))
    }

    @Test
    fun loadReadsTheCurrentVehicleOnlyAndAppliesActiveFeedback() = runTest {
        val logs = FakeLogRepository()
        logs.add(1, LogType.CASSETTE_EMPTIED, today)
        logs.add(2, LogType.CASSETTE_EMPTIED, today.minusDays(5))
        val vehicles = FakeVehicleRepository(listOf(defaultVehicle(1, "A"), defaultVehicle(2, "B")), currentVehicleId = 2)
        store.put(2, LogType.FUELED, LogRowFeedback.RecordFailed(now), zone)
        store.put(1, LogType.GAS_HEATER_RUN, LogRowFeedback.RecordFailed(now), zone)

        val state = loadLogbookWidgetState(vehicles, logs, store, now.plusSeconds(60), zone, "Fallback") as LogbookWidgetState.Shown

        assertEquals("B", state.vehicleName)
        assertEquals(today.minusDays(5), state.rows.first { it.type == LogType.CASSETTE_EMPTIED }.lastDate)
        assertEquals(LogRowFeedback.RecordFailed(now), state.rows.first { it.type == LogType.FUELED }.feedback)
        assertNull(state.rows.first { it.type == LogType.GAS_HEATER_RUN }.feedback)
    }

    @Test
    fun loadIgnoresExpiredFeedback() = runTest {
        store.put(1, LogType.FUELED, LogRowFeedback.Recorded(4, now), zone)

        val state = loadLogbookWidgetState(FakeVehicleRepository(), FakeLogRepository(), store, now.plusSeconds(11 * 60), zone, "Fallback")

        assertNull((state as LogbookWidgetState.Shown).rows.first { it.type == LogType.FUELED }.feedback)
    }

    @Test
    fun loadForTheDemoVehicleIsEmpty() = runTest {
        val vehicles = FakeVehicleRepository(listOf(defaultVehicle(1, "Demo").copy(isDemo = true)))

        assertEquals(LogbookWidgetState.Empty, loadLogbookWidgetState(vehicles, FakeLogRepository(), store, now, zone, "Fallback"))
    }

    @Test
    fun inputsEmitAgainWhenTheLogbookChanges() = runTest {
        val logs = FakeLogRepository()
        val vehicles = FakeVehicleRepository()
        val flow = observeLogbookWidgetInputs(vehicles, logs)
        assertEquals(emptyMap<LogType, LocalDate>(), flow.first().second)

        logs.add(1, LogType.FUELED, today)

        assertEquals(mapOf(LogType.FUELED to today), flow.first().second)
    }

    @Test
    fun lastRecordedTextNamesTodayYesterdayDaysAndNever() {
        val resources = context.resources

        assertEquals("Never recorded", lastRecordedText(resources, null, today))
        assertEquals("Last: today", lastRecordedText(resources, today, today))
        assertEquals("Last: yesterday", lastRecordedText(resources, today.minusDays(1), today))
        assertEquals("Last: 3 days ago", lastRecordedText(resources, today.minusDays(3), today))
    }
}
