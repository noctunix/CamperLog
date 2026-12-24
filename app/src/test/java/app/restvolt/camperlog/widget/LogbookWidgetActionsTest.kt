package app.restvolt.camperlog.widget

import android.content.Context
import android.database.sqlite.SQLiteException
import androidx.test.core.app.ApplicationProvider
import app.restvolt.camperlog.domain.DiagnosticsLogSource
import app.restvolt.camperlog.domain.LogRepository
import app.restvolt.camperlog.domain.LogType
import app.restvolt.camperlog.domain.StationType
import app.restvolt.camperlog.ui.FakeDiagnosticsLogRepository
import app.restvolt.camperlog.ui.FakeLogRepository
import app.restvolt.camperlog.ui.FakeStationRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LogbookWidgetActionsTest {

    private val today = LocalDate.of(2026, 10, 5)
    private val zone = ZoneId.of("UTC")
    private var now = Instant.parse("2026-10-05T10:00:00Z")
    private val logs = FakeLogRepository()
    private val stations = FakeStationRepository(logs = logs)
    private val diagnostics = FakeDiagnosticsLogRepository()
    private val store = LogbookWidgetFeedbackStore(
        ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("actions-test", Context.MODE_PRIVATE),
    )

    private fun actions(logRepository: LogRepository = logs) =
        LogbookWidgetActions(logRepository, stations, store, diagnostics, now = { now }, today = { today }, zone = { zone })

    private fun feedback(type: LogType) = store.active(1, now, zone)[type]

    @Test
    fun record_createsTodaysEntryForTheVehicleAndRemembersItForUndo() = runTest {
        actions().record(1, LogType.DIESEL_HEATER_RUN)

        val entry = logs.entries.single()
        assertEquals(today, entry.date)
        assertEquals(1L, entry.vehicleId)
        assertEquals(LogRowFeedback.Recorded(entry.id, now), feedback(LogType.DIESEL_HEATER_RUN))
    }

    @Test
    fun record_withASupplyTypeUsesTheSharedSupplyStation() = runTest {
        actions().record(1, LogType.CASSETTE_EMPTIED)
        actions().record(1, LogType.GREY_WATER_EMPTIED)

        assertEquals(1, stations.stations.size)
        assertEquals(StationType.SUPPLY, stations.stations.single().type)
        assertTrue(logs.entries.all { it.stationId == stations.stations.single().id })
    }

    @Test
    fun record_withFueledCreatesAFuelStation() = runTest {
        actions().record(1, LogType.FUELED)

        assertEquals(StationType.FUEL, stations.stations.single().type)
        assertEquals(stations.stations.single().id, logs.entries.single().stationId)
    }

    @Test
    fun record_whenSavingFails_logsTheErrorAndShowsAFailureInsteadOfThrowing() = runTest {
        stations.failWrites = true

        actions().record(1, LogType.CASSETTE_EMPTIED)

        assertEquals(LogRowFeedback.RecordFailed(now), feedback(LogType.CASSETTE_EMPTIED))
        val logged = diagnostics.observeAll().first().single()
        assertEquals(DiagnosticsLogSource.WIDGET, logged.source)
        assertEquals(emptyList<Any>(), logs.entries)
    }

    @Test
    fun undo_removesTheRecordedEntryAndItsBareStation() = runTest {
        actions().record(1, LogType.CASSETTE_EMPTIED)

        actions().undo(1, LogType.CASSETTE_EMPTIED)

        assertEquals(emptyList<Any>(), logs.entries)
        assertEquals(emptyList<Any>(), stations.stations)
        assertNull(feedback(LogType.CASSETTE_EMPTIED))
    }

    @Test
    fun undo_keepsEarlierEntriesOfTheSameType() = runTest {
        val earlier = logs.add(1, LogType.GAS_HEATER_RUN, today.minusDays(1))
        actions().record(1, LogType.GAS_HEATER_RUN)

        actions().undo(1, LogType.GAS_HEATER_RUN)

        assertEquals(listOf(earlier), logs.entries)
    }

    @Test
    fun undo_afterTheWindowDoesNothing() = runTest {
        actions().record(1, LogType.DIESEL_HEATER_RUN)
        now = now.plusSeconds(10 * 60)

        actions().undo(1, LogType.DIESEL_HEATER_RUN)

        assertEquals(1, logs.entries.size)
    }

    @Test
    fun undo_ofAnEntryAlreadyDeletedInTheAppJustClearsTheRow() = runTest {
        actions().record(1, LogType.DIESEL_HEATER_RUN)
        logs.delete(logs.entries.single().id)

        actions().undo(1, LogType.DIESEL_HEATER_RUN)

        assertNull(feedback(LogType.DIESEL_HEATER_RUN))
        assertEquals(emptyList<Any>(), diagnostics.observeAll().first())
    }

    @Test
    fun undo_ofAFailedRecordJustClearsTheFailure() = runTest {
        store.put(1, LogType.FUELED, LogRowFeedback.RecordFailed(now), zone)

        actions().undo(1, LogType.FUELED)

        assertNull(feedback(LogType.FUELED))
    }

    @Test
    fun undo_whenRemovingFails_logsTheErrorAndKeepsTheUndoPossible() = runTest {
        actions().record(1, LogType.DIESEL_HEATER_RUN)
        val entryId = logs.entries.single().id
        val failing = object : LogRepository by logs {
            override suspend fun delete(id: Long) {
                throw SQLiteException("simulierter Schreibfehler")
            }
        }

        actions(failing).undo(1, LogType.DIESEL_HEATER_RUN)

        assertEquals(LogRowFeedback.UndoFailed(entryId, now), feedback(LogType.DIESEL_HEATER_RUN))
        assertEquals(1, diagnostics.observeAll().first().size)
        assertEquals(1, logs.entries.size)

        actions().undo(1, LogType.DIESEL_HEATER_RUN)

        assertEquals(emptyList<Any>(), logs.entries)
        assertNull(feedback(LogType.DIESEL_HEATER_RUN))
    }

    @Test
    fun feedbackOfAnotherVehicleIsNotTouched() = runTest {
        actions().record(2, LogType.DIESEL_HEATER_RUN)

        actions().undo(1, LogType.DIESEL_HEATER_RUN)

        assertEquals(1, logs.entries.size)
    }
}
