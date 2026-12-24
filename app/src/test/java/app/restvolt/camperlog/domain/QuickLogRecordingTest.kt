package app.restvolt.camperlog.domain

import app.restvolt.camperlog.ui.FakeLogRepository
import app.restvolt.camperlog.ui.FakeStationRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class QuickLogRecordingTest {

    private val today = LocalDate.of(2026, 10, 5)
    private val logs = FakeLogRepository()
    private val stations = FakeStationRepository(logs = logs)

    @Test
    fun recording_aSyncedType_createsALinkedSupplyStation() = runTest {
        val entry = recordQuickLogEntry(logs, stations, 1, LogType.CASSETTE_EMPTIED, today)

        val station = stations.stations.single()
        assertEquals(StationType.SUPPLY, station.type)
        assertEquals(setOf(StationService.CASSETTE), station.services)
        assertEquals(station.id, entry.stationId)
        assertEquals(listOf(entry), logs.entries)
    }

    @Test
    fun recording_twoSyncedTypesOnTheSameDay_extendsTheSameStation() = runTest {
        recordQuickLogEntry(logs, stations, 1, LogType.CASSETTE_EMPTIED, today)
        recordQuickLogEntry(logs, stations, 1, LogType.GREY_WATER_EMPTIED, today)

        assertEquals(setOf(StationService.CASSETTE, StationService.GREY_WATER), stations.stations.single().services)
        assertTrue(logs.entries.all { it.stationId == stations.stations.single().id })
    }

    @Test
    fun recording_aSyncedTypeOnAnotherDay_createsAnotherStation() = runTest {
        recordQuickLogEntry(logs, stations, 1, LogType.CASSETTE_EMPTIED, today)
        recordQuickLogEntry(logs, stations, 1, LogType.CASSETTE_EMPTIED, today.minusDays(1))

        assertEquals(2, stations.stations.size)
    }

    @Test
    fun recording_fueled_createsANewFuelStationEachTime() = runTest {
        recordQuickLogEntry(logs, stations, 1, LogType.FUELED, today)
        recordQuickLogEntry(logs, stations, 1, LogType.FUELED, today)

        assertEquals(listOf(StationType.FUEL, StationType.FUEL), stations.stations.map { it.type })
        assertEquals(stations.stations.map { it.id }.toSet(), logs.entries.map { it.stationId }.toSet())
    }

    @Test
    fun recording_aPlainType_addsAnUnlinkedEntryForTheVehicle() = runTest {
        val entry = recordQuickLogEntry(logs, stations, 3, LogType.DIESEL_HEATER_RUN, today)

        assertEquals(emptyList<Station>(), stations.stations)
        assertNull(entry.stationId)
        assertEquals(3L, entry.vehicleId)
        assertEquals(today, entry.date)
    }

    @Test
    fun undo_aPlainEntry_removesIt() = runTest {
        val entry = recordQuickLogEntry(logs, stations, 1, LogType.GAS_HEATER_RUN, today)

        undoQuickLogEntry(logs, stations, entry)

        assertEquals(emptyList<LogEntry>(), logs.entries)
    }

    @Test
    fun undo_oneOfTwoServices_keepsTheStationWithTheOther() = runTest {
        val cassette = recordQuickLogEntry(logs, stations, 1, LogType.CASSETTE_EMPTIED, today)
        recordQuickLogEntry(logs, stations, 1, LogType.GREY_WATER_EMPTIED, today)

        undoQuickLogEntry(logs, stations, cassette)

        assertEquals(setOf(StationService.GREY_WATER), stations.stations.single().services)
        assertEquals(listOf(LogType.GREY_WATER_EMPTIED), logs.entries.map { it.type })
    }

    @Test
    fun undo_theLastServiceOfABareStation_removesTheStationToo() = runTest {
        val entry = recordQuickLogEntry(logs, stations, 1, LogType.CASSETTE_EMPTIED, today)

        undoQuickLogEntry(logs, stations, entry)

        assertEquals(emptyList<Station>(), stations.stations)
        assertEquals(emptyList<LogEntry>(), logs.entries)
    }

    @Test
    fun undo_fueled_removesTheEntryAndTheBareFuelStation() = runTest {
        val entry = recordQuickLogEntry(logs, stations, 1, LogType.FUELED, today)

        undoQuickLogEntry(logs, stations, entry)

        assertEquals(emptyList<Station>(), stations.stations)
        assertEquals(emptyList<LogEntry>(), logs.entries)
    }
}
