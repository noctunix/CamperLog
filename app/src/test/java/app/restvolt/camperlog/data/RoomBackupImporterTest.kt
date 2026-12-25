package app.restvolt.camperlog.data

import android.content.Context
import android.database.SQLException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.restvolt.camperlog.backup.Backup
import app.restvolt.camperlog.backup.BackupAttachment
import app.restvolt.camperlog.backup.BackupChecklist
import app.restvolt.camperlog.backup.BackupDiaryEntry
import app.restvolt.camperlog.backup.BackupLoadCheckWeighing
import app.restvolt.camperlog.backup.BackupReadResult
import app.restvolt.camperlog.backup.BackupTrack
import app.restvolt.camperlog.backup.BackupVehicle
import app.restvolt.camperlog.backup.ImportMode
import app.restvolt.camperlog.backup.ImportResult
import app.restvolt.camperlog.backup.decodeBackup
import app.restvolt.camperlog.ui.FakePaymentMethodRepository
import app.restvolt.camperlog.domain.Attachment
import app.restvolt.camperlog.domain.AttachmentOwnerType
import app.restvolt.camperlog.domain.Checklist
import app.restvolt.camperlog.domain.ChecklistItem
import app.restvolt.camperlog.domain.ChecklistTemplate
import app.restvolt.camperlog.domain.CostCategory
import app.restvolt.camperlog.domain.DiaryEntry
import app.restvolt.camperlog.domain.EUR
import app.restvolt.camperlog.domain.ElectricityBilling
import app.restvolt.camperlog.domain.ExchangeRate
import app.restvolt.camperlog.domain.HomeLocation
import app.restvolt.camperlog.domain.LoadCheckWeighing
import app.restvolt.camperlog.domain.LoadProfile
import app.restvolt.camperlog.domain.LogEntry
import app.restvolt.camperlog.domain.LogType
import app.restvolt.camperlog.domain.Money
import app.restvolt.camperlog.domain.Repair
import app.restvolt.camperlog.domain.RunningTourAlreadyExistsException
import app.restvolt.camperlog.domain.Station
import app.restvolt.camperlog.domain.StationCost
import app.restvolt.camperlog.domain.StationType
import app.restvolt.camperlog.domain.Tour
import app.restvolt.camperlog.domain.TourType
import app.restvolt.camperlog.domain.TrackPoint
import app.restvolt.camperlog.domain.Vehicle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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
import org.robolectric.annotation.Config
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Currency

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RoomBackupImporterTest {

    private val nok = Currency.getInstance("NOK")
    private val sek = Currency.getInstance("SEK")

    private lateinit var db: CamperLogDatabase
    private lateinit var tours: RoomTourRepository
    private lateinit var rates: RoomExchangeRateRepository
    private lateinit var vehicles: RoomVehicleRepository
    private lateinit var logs: RoomLogRepository
    private lateinit var importer: RoomBackupImporter
    private var vehicleId = 0L

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), CamperLogDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        tours = RoomTourRepository(db)
        rates = RoomExchangeRateRepository(db.exchangeRateDao())
        vehicles = RoomVehicleRepository(db)
        logs = RoomLogRepository(db)
        importer = RoomBackupImporter(db, Clock.fixed(Instant.parse("2026-10-04T12:00:00Z"), ZoneOffset.UTC))
        vehicleId = runBlocking {
            db.vehicleDao().insert(VehicleEntity(uuid = "vehicle-1", createdAtMillis = 0, updatedAtMillis = 0))
        }
    }

    @After
    fun tearDown() = db.close()

    private fun uuid(n: Int) = "00000000-0000-4000-8000-%012d".format(n)
    private fun vehicleUuid(n: Int) = "10000000-0000-4000-8000-%012d".format(n)
    private fun repairUuid(n: Int) = "20000000-0000-4000-8000-%012d".format(n)
    private fun logEntryUuid(n: Int) = "30000000-0000-4000-8000-%012d".format(n)
    private fun stationUuid(n: Int) = "40000000-0000-4000-8000-%012d".format(n)
    private fun diaryEntryUuid(n: Int) = "50000000-0000-4000-8000-%012d".format(n)
    private fun checklistTemplateUuid(n: Int) = "60000000-0000-4000-8000-%012d".format(n)
    private fun checklistUuid(n: Int) = "70000000-0000-4000-8000-%012d".format(n)
    private fun homeLocationUuid(n: Int) = "80000000-0000-4000-8000-%012d".format(n)
    /** Import ohne Anhangsdateien, wie bei einer reinen JSON-Sicherung. */
    private suspend fun RoomBackupImporter.import(backup: Backup, mode: ImportMode) = import(backup, mode, emptySet())

    private fun attachmentUuid(n: Int) = "b0000000-0000-4000-8000-%012d".format(n)

    private fun tour(n: Int, destination: String = "Ziel $n", updatedAt: String = "2026-07-10T10:00:00Z") = Tour(
        uuid = uuid(n),
        vehicleId = vehicleId,
        startDate = LocalDate.of(2026, 7, n),
        endDate = LocalDate.of(2026, 7, n + 1),
        destination = destination,
        tourType = TourType.VACATION,
        travelDays = 2,
        overnightStays = 1,
        distanceKm = 100,
        costs = listOf(Money(1000, EUR), Money(5000, nok)),
        notes = "",
        mapLink = null,
        createdAt = Instant.parse("2026-07-01T10:00:00Z"),
        updatedAt = Instant.parse(updatedAt),
    )

    private fun vehicle(n: Int, name: String = "Fahrzeug $n", updatedAt: String = "2026-07-01T10:00:00Z") = Vehicle(
        uuid = vehicleUuid(n),
        name = name,
        createdAt = Instant.parse("2026-01-01T00:00:00Z"),
        updatedAt = Instant.parse(updatedAt),
    )

    private fun repair(n: Int, description: String = "Reparatur $n", updatedAt: String = "2026-07-01T10:00:00Z") = Repair(
        uuid = repairUuid(n),
        vehicleId = 0,
        date = LocalDate.of(2026, 6, n.coerceIn(1, 28)),
        description = description,
        createdAt = Instant.parse("2026-06-01T00:00:00Z"),
        updatedAt = Instant.parse(updatedAt),
    )

    private fun logEntry(n: Int) = LogEntry(
        uuid = logEntryUuid(n),
        vehicleId = 0,
        type = LogType.CASSETTE_EMPTIED,
        date = LocalDate.of(2026, 6, n.coerceIn(1, 28)),
        createdAt = Instant.parse("2026-06-01T00:00:00Z"),
    )

    private fun rate(currency: Currency, perEuro: String, date: String) =
        ExchangeRate(currency, BigDecimal(perEuro), LocalDate.parse(date), "EZB")

    private fun station(n: Int, name: String = "Platz $n", updatedAt: String = "2026-07-01T10:00:00Z") = Station(
        uuid = stationUuid(n),
        vehicleId = 0,
        type = StationType.OVERNIGHT,
        date = LocalDate.of(2026, 7, n.coerceIn(1, 28)),
        name = name,
        nights = 1,
        createdAt = Instant.parse("2026-07-01T10:00:00Z"),
        updatedAt = Instant.parse(updatedAt),
    )

    private fun diaryEntry(n: Int, text: String = "Eintrag $n", updatedAt: String = "2026-07-01T10:00:00Z") = DiaryEntry(
        uuid = diaryEntryUuid(n),
        tourId = 0,
        date = LocalDate.of(2026, 7, n.coerceIn(1, 28)),
        text = text,
        createdAt = Instant.parse("2026-07-01T10:00:00Z"),
        updatedAt = Instant.parse(updatedAt),
    )

    private fun checklistTemplate(n: Int, name: String = "Vorlage $n", items: List<String> = listOf("Punkt $n"), updatedAt: String = "2026-07-01T10:00:00Z") =
        ChecklistTemplate(
            uuid = checklistTemplateUuid(n),
            name = name,
            items = items,
            createdAt = Instant.parse("2026-07-01T10:00:00Z"),
            updatedAt = Instant.parse(updatedAt),
        )

    private fun checklist(n: Int, tourUuid: String?, title: String = "Checkliste $n", updatedAt: String = "2026-07-01T10:00:00Z") = BackupChecklist(
        Checklist(
            uuid = checklistUuid(n),
            vehicleId = 0,
            title = title,
            items = listOf(ChecklistItem("Punkt $n")),
            createdAt = Instant.parse("2026-07-01T10:00:00Z"),
            updatedAt = Instant.parse(updatedAt),
        ),
        vehicleUuid(1),
        tourUuid,
    )

    private fun homeLocation(n: Int, name: String = "Zuhause $n", updatedAt: String = "2026-07-01T10:00:00Z") = HomeLocation(
        uuid = homeLocationUuid(n),
        name = name,
        createdAt = Instant.parse("2026-07-01T10:00:00Z"),
        updatedAt = Instant.parse(updatedAt),
    )

    private fun backup(
        tours: List<Tour>,
        rates: List<ExchangeRate> = emptyList(),
        main: Currency = sek,
        vehicles: List<BackupVehicle> = emptyList(),
        tourVehicleUuid: Map<String, String> = emptyMap(),
        currentVehicleUuid: String? = null,
        stations: List<Station> = emptyList(),
        stationVehicleUuid: Map<String, String> = emptyMap(),
        stationTourUuid: Map<String, String> = emptyMap(),
        logEntryStationUuid: Map<String, String> = emptyMap(),
        diaryEntries: List<BackupDiaryEntry> = emptyList(),
        checklistTemplates: List<ChecklistTemplate> = emptyList(),
        checklists: List<BackupChecklist> = emptyList(),
        tracks: List<BackupTrack> = emptyList(),
        homeLocations: List<HomeLocation> = emptyList(),
        attachments: List<BackupAttachment> = emptyList(),
    ) = Backup(
        exportedAt = Instant.parse("2026-10-04T12:00:00Z"),
        mainCurrency = main,
        rates = rates,
        tours = tours,
        tourVehicleUuid = tourVehicleUuid,
        vehicles = vehicles,
        currentVehicleUuid = currentVehicleUuid,
        stations = stations,
        stationVehicleUuid = stationVehicleUuid,
        stationTourUuid = stationTourUuid,
        logEntryStationUuid = logEntryStationUuid,
        diaryEntries = diaryEntries,
        checklistTemplates = checklistTemplates,
        checklists = checklists,
        tracks = tracks,
        homeLocations = homeLocations,
        attachments = attachments,
    )

    /** Gespeicherte Touren ohne Datenbank-id, damit sie mit Sicherungs-Touren vergleichbar sind. */
    private suspend fun storedTours() = tours.allTours().map { it.copy(id = 0) }

    /** Gespeicherte Stationen ohne Datenbank-id, damit sie mit Sicherungs-Stationen vergleichbar sind. */
    private suspend fun storedStations() = RoomStationRepository(db, RoomLogRepository(db)).allStations().map { it.copy(id = 0) }

    private suspend fun seed(vararg seeded: Tour) = seeded.forEach { tours.restore(it) }

    @Test
    fun mergeRejectsRunningTourWhenTheVehicleAlreadyHasOne() = runTest {
        seed(tour(1).copy(endDate = null))

        try {
            importer.import(backup(listOf(tour(2).copy(endDate = null))), ImportMode.MERGE)
            throw AssertionError("Expected duplicate running tour to be rejected")
        } catch (expected: RunningTourAlreadyExistsException) {
            assertEquals(vehicleId, expected.vehicleId)
        }
        assertEquals(listOf(uuid(1)), storedTours().map(Tour::uuid))
    }

    @Test
    fun merge_addsNewTours_updatesNewer_keepsNewerOrEqualLocal() = runTest {
        seed(
            tour(1, "Lokal alt", updatedAt = "2026-07-10T10:00:00Z"),
            tour(2, "Lokal neu", updatedAt = "2026-07-20T10:00:00Z"),
            tour(3, "Lokal gleich"),
        )

        val result = importer.import(
            backup(
                listOf(
                    tour(1, "Import neu", updatedAt = "2026-07-15T10:00:00Z"),
                    tour(2, "Import alt", updatedAt = "2026-07-15T10:00:00Z"),
                    tour(3, "Import gleich"),
                    tour(4, "Import zusätzlich"),
                ),
            ),
            ImportMode.MERGE,
        )

        assertEquals(ImportResult(addedTours = 1, updatedTours = 1, unchangedTours = 2, importedRates = 0), result)
        assertEquals(
            listOf("Import neu", "Lokal neu", "Lokal gleich", "Import zusätzlich"),
            storedTours().map { it.destination },
        )
        assertEquals(tour(1, "Import neu", updatedAt = "2026-07-15T10:00:00Z"), storedTours().first())
    }

    @Test
    fun merge_assignsCurrentVehicleToToursWithoutVehicleId() = runTest {
        // Sicherungen aus Version 1 kennen noch keine Fahrzeuge; ihre Touren tragen vehicleId 0.
        val result = importer.import(backup(listOf(tour(1).copy(vehicleId = 0))), ImportMode.MERGE)

        assertEquals(ImportResult(addedTours = 1, updatedTours = 0, unchangedTours = 0, importedRates = 0), result)
        assertEquals(vehicleId, tours.allTours().single().vehicleId)
    }

    @Test
    fun merge_updateKeepsLocalIdAndReplacesCosts() = runTest {
        seed(tour(1))
        val id = tours.allTours().single().id
        val newer = tour(1, updatedAt = "2026-08-01T00:00:00Z").copy(costs = listOf(Money(42, sek)))

        importer.import(backup(listOf(newer)), ImportMode.MERGE)

        val stored = tours.allTours().single()
        assertEquals(id, stored.id)
        assertEquals(listOf(Money(42, sek)), stored.costs)
    }

    @Test
    fun merge_addsTourWithManualCountryAdjustments() = runTest {
        val withCountries = tour(1).copy(manualCountriesAdded = setOf("CH"), manualCountriesRemoved = setOf("DE"))

        importer.import(backup(listOf(withCountries)), ImportMode.MERGE)

        val stored = tours.allTours().single()
        assertEquals(setOf("CH"), stored.manualCountriesAdded)
        assertEquals(setOf("DE"), stored.manualCountriesRemoved)
    }

    @Test
    fun merge_updateReplacesManualCountryAdjustments() = runTest {
        seed(tour(1).copy(manualCountriesAdded = setOf("CH")))
        val id = tours.allTours().single().id
        val newer = tour(1, updatedAt = "2026-08-01T00:00:00Z").copy(manualCountriesAdded = setOf("AT"), manualCountriesRemoved = setOf("CH"))

        importer.import(backup(listOf(newer)), ImportMode.MERGE)

        val stored = tours.allTours().single()
        assertEquals(id, stored.id)
        assertEquals(setOf("AT"), stored.manualCountriesAdded)
        assertEquals(setOf("CH"), stored.manualCountriesRemoved)
    }

    @Test
    fun merge_takesOnlyNewerRates_andKeepsMainCurrency() = runTest {
        rates.setMainCurrency(nok)
        rates.saveRate(rate(nok, "11.5", "2026-09-01"))
        rates.saveRate(rate(sek, "11.0", "2026-10-01"))

        val result = importer.import(
            backup(
                emptyList(),
                rates = listOf(rate(nok, "11.7", "2026-09-15"), rate(sek, "10.0", "2026-09-01")),
                main = sek,
            ),
            ImportMode.MERGE,
        )

        assertEquals(1, result.importedRates)
        assertEquals(listOf("11.7", "11.0"), rates.observeRates().first().map { it.perEuro.toPlainString() })
        assertEquals(nok, rates.observeMainCurrency().first())
    }

    @Test
    fun merge_vehicles_addsNewUpdatesNewerKeepsOlderOrEqualUnchanged() = runTest {
        val idA = db.vehicleDao().insert(vehicle(1, name = "Lokal A", updatedAt = "2026-01-01T00:00:00Z").toEntity())
        val idB = db.vehicleDao().insert(vehicle(2, name = "Lokal B", updatedAt = "2026-09-01T00:00:00Z").toEntity())

        val result = importer.import(
            backup(
                tours = emptyList(),
                vehicles = listOf(
                    BackupVehicle(vehicle(1, name = "Import A", updatedAt = "2026-02-01T00:00:00Z"), emptyList(), emptyList()),
                    BackupVehicle(vehicle(2, name = "Import B", updatedAt = "2026-01-01T00:00:00Z"), emptyList(), emptyList()),
                    BackupVehicle(vehicle(3, name = "Import C"), emptyList(), emptyList()),
                ),
            ),
            ImportMode.MERGE,
        )

        assertEquals(1, result.addedVehicles)
        assertEquals(1, result.updatedVehicles)
        val byUuid = vehicles.allVehicles().associateBy { it.uuid }
        assertEquals(idA, byUuid.getValue(vehicleUuid(1)).id)
        assertEquals("Import A", byUuid.getValue(vehicleUuid(1)).name)
        assertEquals(idB, byUuid.getValue(vehicleUuid(2)).id)
        assertEquals("Lokal B", byUuid.getValue(vehicleUuid(2)).name)
        assertEquals("Import C", byUuid.getValue(vehicleUuid(3)).name)
        assertTrue(byUuid.containsKey("vehicle-1"))
    }

    @Test
    fun merge_repairs_addsNewUpdatesNewerKeepsOlderOrEqualUnchanged() = runTest {
        db.vehicleDao().insertRepair(
            repair(1, description = "Lokal", updatedAt = "2026-01-01T00:00:00Z").copy(vehicleId = vehicleId).toEntity(),
        )

        val result = importer.import(
            backup(
                tours = emptyList(),
                vehicles = listOf(
                    BackupVehicle(
                        vehicle = Vehicle(uuid = "vehicle-1", createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH),
                        repairs = listOf(
                            repair(1, description = "Import neu", updatedAt = "2026-02-01T00:00:00Z"),
                            repair(2, description = "Import zusätzlich"),
                        ),
                        logEntries = emptyList(),
                    ),
                ),
            ),
            ImportMode.MERGE,
        )

        assertEquals(1, result.addedRepairs)
        assertEquals(1, result.updatedRepairs)
        val stored = vehicles.allRepairs().associateBy { it.uuid }
        assertEquals("Import neu", stored.getValue(repairUuid(1)).description)
        assertTrue(stored.containsKey(repairUuid(2)))
    }

    @Test
    fun merge_logEntries_insertsUnknownAndSkipsKnown() = runTest {
        db.logDao().insert(
            LogEntry(uuid = logEntryUuid(1), vehicleId = vehicleId, type = LogType.CASSETTE_EMPTIED, date = LocalDate.of(2026, 5, 1), createdAt = Instant.EPOCH)
                .toEntity(),
        )

        val result = importer.import(
            backup(
                tours = emptyList(),
                vehicles = listOf(
                    BackupVehicle(
                        vehicle = Vehicle(uuid = "vehicle-1", createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH),
                        repairs = emptyList(),
                        logEntries = listOf(logEntry(1), logEntry(2)),
                    ),
                ),
            ),
            ImportMode.MERGE,
        )

        assertEquals(1, result.addedLogEntries)
        val stored = logs.allEntries().associateBy { it.uuid }
        assertEquals(LocalDate.of(2026, 5, 1), stored.getValue(logEntryUuid(1)).date)
        assertTrue(stored.containsKey(logEntryUuid(2)))
    }

    @Test
    fun merge_mapsTourToItsVehicleByUuid() = runTest {
        val result = importer.import(
            backup(
                tours = listOf(tour(10).copy(vehicleId = 0)),
                vehicles = listOf(BackupVehicle(vehicle(10), emptyList(), emptyList())),
                tourVehicleUuid = mapOf(uuid(10) to vehicleUuid(10)),
            ),
            ImportMode.MERGE,
        )

        assertEquals(1, result.addedVehicles)
        assertEquals(1, result.addedTours)
        val localVehicleId = vehicles.allVehicles().single { it.uuid == vehicleUuid(10) }.id
        assertEquals(localVehicleId, tours.allTours().single { it.uuid == uuid(10) }.vehicleId)
    }

    @Test
    fun merge_replacesUntouchedPlaceholderVehicleOfAFreshInstall() = runTest {
        val result = importer.import(
            backup(
                tours = listOf(tour(10).copy(vehicleId = 0)),
                vehicles = listOf(BackupVehicle(vehicle(10), emptyList(), emptyList()), BackupVehicle(vehicle(11), emptyList(), emptyList())),
                tourVehicleUuid = mapOf(uuid(10) to vehicleUuid(10)),
                currentVehicleUuid = vehicleUuid(11),
            ),
            ImportMode.MERGE,
        )

        assertEquals(2, result.addedVehicles)
        assertEquals(listOf(vehicleUuid(10), vehicleUuid(11)), vehicles.allVehicles().map { it.uuid }.sorted())
        assertEquals(vehicleUuid(11), vehicles.observeCurrentVehicle().first().uuid)
    }

    @Test
    fun merge_keepsLocalVehicleThatHasTours() = runTest {
        seed(tour(1))

        importer.import(backup(tours = emptyList(), vehicles = listOf(BackupVehicle(vehicle(10), emptyList(), emptyList()))), ImportMode.MERGE)

        assertEquals(2, vehicles.allVehicles().size)
    }

    @Test
    fun merge_keepsLocalVehicleWithDetails() = runTest {
        vehicles.save(vehicles.allVehicles().single().copy(licensePlate = "M-CL 1"))

        importer.import(backup(tours = emptyList(), vehicles = listOf(BackupVehicle(vehicle(10), emptyList(), emptyList()))), ImportMode.MERGE)

        assertEquals(2, vehicles.allVehicles().size)
    }

    @Test
    fun merge_keepsPlaceholderWhenTheBackupContainsIt() = runTest {
        val local = vehicles.allVehicles().single()

        importer.import(backup(tours = emptyList(), vehicles = listOf(BackupVehicle(local, emptyList(), emptyList()))), ImportMode.MERGE)

        assertEquals(listOf(local.id), vehicles.allVehicles().map { it.id })
    }

    @Test
    fun merge_doesNotChangeCurrentVehicle() = runTest {
        vehicles.save(vehicles.allVehicles().single().copy(name = "Eigenes"))
        db.vehicleDao().setCurrentVehicleId(vehicleId)

        importer.import(
            backup(
                tours = emptyList(),
                vehicles = listOf(BackupVehicle(vehicle(9), emptyList(), emptyList())),
                currentVehicleUuid = vehicleUuid(9),
            ),
            ImportMode.MERGE,
        )

        assertEquals(vehicleId, db.vehicleDao().getCurrentVehicleId())
    }

    @Test
    fun replace_removesEverythingNotInBackup() = runTest {
        seed(tour(1, "Lokal"), tour(2))
        rates.setMainCurrency(nok)
        rates.saveRate(rate(nok, "11.5", "2026-09-01"))
        val imported = listOf(tour(2, "Import", updatedAt = "2026-01-01T00:00:00Z"), tour(5))

        val result = importer.import(backup(imported, rates = listOf(rate(sek, "11.2", "2026-01-01"))), ImportMode.REPLACE)

        assertEquals(ImportResult(addedTours = 2, updatedTours = 0, unchangedTours = 0, importedRates = 1), result)
        val newVehicleId = vehicles.allVehicles().single().id
        assertEquals(imported.map { it.copy(vehicleId = newVehicleId) }, storedTours())
        assertEquals(listOf(sek), rates.observeRates().first().map { it.currency })
        assertEquals(sek, rates.observeMainCurrency().first())
    }

    @Test
    fun replace_v1Backup_keepsExactlyOneVehicleAndAssignsAllToursToIt() = runTest {
        val result = importer.import(backup(listOf(tour(1).copy(vehicleId = 0), tour(2).copy(vehicleId = 0))), ImportMode.REPLACE)

        assertEquals(2, result.addedTours)
        val allVehicles = vehicles.allVehicles()
        assertEquals(1, allVehicles.size)
        val onlyVehicleId = allVehicles.single().id
        assertTrue(tours.allTours().all { it.vehicleId == onlyVehicleId })
        assertEquals(onlyVehicleId, db.vehicleDao().getCurrentVehicleId())
    }

    @Test
    fun replace_v2Backup_replacesVehiclesRepairsLogEntriesAndSetsCurrentVehicle() = runTest {
        db.vehicleDao().insertRepair(
            Repair(uuid = "old-repair", vehicleId = vehicleId, date = LocalDate.of(2020, 1, 1), description = "Alt", createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH)
                .toEntity(),
        )
        db.logDao().insert(
            LogEntry(uuid = "old-log", vehicleId = vehicleId, type = LogType.GREY_WATER_EMPTIED, date = LocalDate.of(2020, 1, 1), createdAt = Instant.EPOCH)
                .toEntity(),
        )

        val result = importer.import(
            backup(
                tours = listOf(tour(1).copy(vehicleId = 0)),
                vehicles = listOf(
                    BackupVehicle(vehicle(1, name = "Erstes"), listOf(repair(1)), listOf(logEntry(1))),
                    BackupVehicle(vehicle(2, name = "Zweites"), emptyList(), emptyList()),
                ),
                tourVehicleUuid = mapOf(uuid(1) to vehicleUuid(2)),
                currentVehicleUuid = vehicleUuid(2),
            ),
            ImportMode.REPLACE,
        )

        assertEquals(2, result.addedVehicles)
        assertEquals(1, result.addedRepairs)
        assertEquals(1, result.addedLogEntries)
        val allVehicles = vehicles.allVehicles()
        assertEquals(setOf(vehicleUuid(1), vehicleUuid(2)), allVehicles.map { it.uuid }.toSet())
        val vehicle2Id = allVehicles.single { it.uuid == vehicleUuid(2) }.id
        assertEquals(vehicle2Id, db.vehicleDao().getCurrentVehicleId())
        assertEquals(vehicle2Id, tours.allTours().single().vehicleId)
        assertEquals(1, vehicles.allRepairs().size)
        assertEquals(1, logs.allEntries().size)
    }

    @Test
    fun failure_rollsBackEverything() = runTest {
        seed(tour(1, "Lokal"))
        rates.saveRate(rate(nok, "11.5", "2026-09-01"))
        // Gleiche UUID zweimal verletzt den eindeutigen Index; decodeBackup würde das vorher ablehnen.
        val broken = backup(listOf(tour(7), tour(7)), rates = listOf(rate(sek, "11.2", "2026-01-01")))

        val failed = runCatching { importer.import(broken, ImportMode.REPLACE) }

        assertTrue(failed.isFailure)
        assertEquals(listOf("Lokal"), storedTours().map { it.destination })
        assertEquals(listOf(nok), rates.observeRates().first().map { it.currency })
    }

    @Test
    fun failure_rollsBackEverything_leavesVehiclesIntact() = runTest {
        seed(tour(1, "Lokal"))
        db.vehicleDao().insert(vehicle(1, name = "Behalten").toEntity())
        // Zwei Fahrzeuge mit derselben UUID verletzen den eindeutigen Index; decodeBackup würde das vorher ablehnen.
        val broken = backup(
            listOf(tour(7)),
            vehicles = listOf(
                BackupVehicle(vehicle(9), emptyList(), emptyList()),
                BackupVehicle(vehicle(9), emptyList(), emptyList()),
            ),
        )

        val failed = runCatching { importer.import(broken, ImportMode.MERGE) }

        assertTrue(failed.isFailure)
        assertEquals(listOf("Lokal"), storedTours().map { it.destination })
        assertEquals(setOf("vehicle-1", vehicleUuid(1)), vehicles.allVehicles().map { it.uuid }.toSet())
    }

    @Test
    fun futureTimestampsAndRateDates_areCappedAtImportTime() = runTest {
        val future = tour(1, "Zukunft", updatedAt = "2150-01-01T00:00:00Z").copy(createdAt = Instant.parse("2150-01-01T00:00:00Z"))

        importer.import(backup(listOf(future), rates = listOf(rate(nok, "11.5", "2150-01-01"))), ImportMode.MERGE)

        val stored = storedTours().single()
        assertEquals(Instant.parse("2026-10-04T12:00:00Z"), stored.updatedAt)
        assertEquals(Instant.parse("2026-10-04T12:00:00Z"), stored.createdAt)
        assertEquals(LocalDate.of(2026, 10, 4), rates.observeRates().first().single().date)

        // Eine spätere lokale Änderung gewinnt beim erneuten Zusammenführen.
        val local = tours.allTours().single()
        tours.delete(local.id)
        tours.restore(local.copy(destination = "Lokal", updatedAt = Instant.parse("2026-10-05T00:00:00Z")))
        importer.import(backup(listOf(future)), ImportMode.MERGE)
        assertEquals(listOf("Lokal"), storedTours().map { it.destination })
    }

    @Test
    fun futureVehicleRepairAndLogEntryDates_areCappedAtImportTime() = runTest {
        val futureVehicle = vehicle(1, updatedAt = "2150-01-01T00:00:00Z").copy(createdAt = Instant.parse("2150-01-01T00:00:00Z"))
        val futureRepair = repair(1, updatedAt = "2150-01-01T00:00:00Z").copy(
            date = LocalDate.of(2150, 1, 1),
            createdAt = Instant.parse("2150-01-01T00:00:00Z"),
        )
        val futureLogEntry = logEntry(1).copy(date = LocalDate.of(2150, 1, 1), createdAt = Instant.parse("2150-01-01T00:00:00Z"))

        importer.import(
            backup(
                tours = emptyList(),
                vehicles = listOf(BackupVehicle(futureVehicle, listOf(futureRepair), listOf(futureLogEntry))),
            ),
            ImportMode.MERGE,
        )

        val storedVehicle = vehicles.allVehicles().single { it.uuid == vehicleUuid(1) }
        assertEquals(Instant.parse("2026-10-04T12:00:00Z"), storedVehicle.createdAt)
        assertEquals(Instant.parse("2026-10-04T12:00:00Z"), storedVehicle.updatedAt)
        val storedRepair = vehicles.allRepairs().single()
        assertEquals(LocalDate.of(2026, 10, 4), storedRepair.date)
        assertEquals(Instant.parse("2026-10-04T12:00:00Z"), storedRepair.createdAt)
        assertEquals(Instant.parse("2026-10-04T12:00:00Z"), storedRepair.updatedAt)
        val storedLogEntry = logs.allEntries().single()
        assertEquals(LocalDate.of(2026, 10, 4), storedLogEntry.date)
        assertEquals(Instant.parse("2026-10-04T12:00:00Z"), storedLogEntry.createdAt)
    }

    @Test
    fun overflowingCostSum_isRejectedAndRolledBack() = runTest {
        seed(tour(1, "Lokal").copy(costs = listOf(Money(Long.MAX_VALUE - 10, sek))))

        val failed = runCatching {
            importer.import(backup(listOf(tour(2).copy(costs = listOf(Money(100, sek))))), ImportMode.MERGE)
        }

        assertTrue(failed.exceptionOrNull() is SQLException)
        assertEquals(listOf("Lokal"), storedTours().map { it.destination })
    }

    @Test
    fun merge_stations_addsNewUpdatesNewerKeepsOlderOrEqualUnchanged() = runTest {
        val local = RoomStationRepository(db, RoomLogRepository(db))
        local.restore(station(1, name = "Lokal alt", updatedAt = "2026-07-10T10:00:00Z").copy(vehicleId = vehicleId))
        local.restore(station(2, name = "Lokal neu", updatedAt = "2026-07-20T10:00:00Z").copy(vehicleId = vehicleId))

        val result = importer.import(
            backup(
                tours = emptyList(),
                vehicles = listOf(BackupVehicle(vehicle(1), emptyList(), emptyList())),
                stations = listOf(
                    station(1, name = "Import neu", updatedAt = "2026-07-15T10:00:00Z"),
                    station(2, name = "Import alt", updatedAt = "2026-07-15T10:00:00Z"),
                    station(3, name = "Import zusätzlich"),
                ),
                stationVehicleUuid = mapOf(
                    stationUuid(1) to vehicleUuid(1),
                    stationUuid(2) to vehicleUuid(1),
                    stationUuid(3) to vehicleUuid(1),
                ),
            ),
            ImportMode.MERGE,
        )

        assertEquals(1, result.addedStations)
        assertEquals(1, result.updatedStations)
        assertEquals(
            setOf("Import neu", "Lokal neu", "Import zusätzlich"),
            storedStations().map { it.name }.toSet(),
        )
    }

    private fun stationAttachment(
        n: Int,
        caption: String = "Beschriftung $n",
        latitude: Double? = null,
        longitude: Double? = null,
        updatedAt: String = "2026-07-01T10:00:00Z",
        sizeBytes: Long = 1000L + n,
    ) = Attachment(
        uuid = attachmentUuid(n),
        ownerType = AttachmentOwnerType.STATION,
        ownerId = 0,
        fileName = "aaaaaaaa-bbbb-4ccc-8ddd-%012d.jpg".format(n),
        mimeType = "image/jpeg",
        sizeBytes = sizeBytes,
        width = 800,
        height = 600,
        latitude = latitude,
        longitude = longitude,
        caption = caption,
        createdAt = Instant.parse("2026-07-01T10:00:00Z"),
        updatedAt = Instant.parse(updatedAt),
    )

    /** Legt Station 1 samt [local] als lokalen Anhang an; liefert die lokale Stations-id. */
    private suspend fun seedStationWithAttachment(local: Attachment): Long {
        RoomStationRepository(db, logs).restore(station(1).copy(vehicleId = vehicleId))
        val stationId = RoomStationRepository(db, logs).allStations().single().id
        db.attachmentDao().insert(local.copy(ownerId = stationId).toEntity())
        return stationId
    }

    private fun attachmentBackup(vararg incoming: Attachment) = backup(
        tours = emptyList(),
        vehicles = listOf(BackupVehicle(vehicle(1), emptyList(), emptyList())),
        stations = listOf(station(1)),
        stationVehicleUuid = mapOf(stationUuid(1) to vehicleUuid(1)),
        attachments = incoming.map { BackupAttachment(it, stationUuid(1)) },
    )

    private suspend fun storedAttachments() = db.attachmentDao().getAll().map { it.toDomain() }

    @Test
    fun merge_attachments_newerIncomingUpdatesCaptionAndLocationButNotIdentityOwnerOrCreation() = runTest {
        val stationId = seedStationWithAttachment(stationAttachment(1, caption = "Alt", updatedAt = "2026-07-10T10:00:00Z"))
        val before = storedAttachments().single()

        val incoming = stationAttachment(1, caption = "Neu", latitude = 47.5, longitude = 11.0, updatedAt = "2026-07-15T10:00:00Z", sizeBytes = 2222)

        val result = importer.import(attachmentBackup(incoming), ImportMode.MERGE, setOf(incoming.fileName))

        assertEquals(1, result.updatedAttachments)
        assertEquals(0, result.addedAttachments)
        assertEquals(setOf(incoming.fileName), result.importedAttachmentFileNames)
        val after = storedAttachments().single()
        assertEquals(2222L, after.sizeBytes)
        assertEquals("Neu", after.caption)
        assertEquals(47.5, after.latitude)
        assertEquals(11.0, after.longitude)
        assertEquals(Instant.parse("2026-07-15T10:00:00Z"), after.updatedAt)
        assertEquals(before.id, after.id)
        assertEquals(before.uuid, after.uuid)
        assertEquals(before.createdAt, after.createdAt)
        assertEquals(stationId, after.ownerId)
        assertEquals(AttachmentOwnerType.STATION, after.ownerType)
    }

    @Test
    fun merge_attachments_incomingCanRemoveALocationAndEmptyACaption() = runTest {
        seedStationWithAttachment(
            stationAttachment(1, caption = "Alt", latitude = 47.5, longitude = 11.0, updatedAt = "2026-07-10T10:00:00Z"),
        )

        val incoming = stationAttachment(1, caption = "", updatedAt = "2026-07-15T10:00:00Z")

        importer.import(attachmentBackup(incoming), ImportMode.MERGE, setOf(incoming.fileName))

        val after = storedAttachments().single()
        assertEquals("", after.caption)
        assertNull(after.latitude)
        assertNull(after.longitude)
    }

    @Test
    fun merge_attachments_newerWithoutFileAndSameLocationUpdatesCaptionAndTimeButKeepsSize() = runTest {
        seedStationWithAttachment(
            stationAttachment(1, caption = "Alt", latitude = 47.5, longitude = 11.0, updatedAt = "2026-07-10T10:00:00Z", sizeBytes = 1111),
        )
        val incoming = stationAttachment(
            1, caption = "Neu", latitude = 47.5, longitude = 11.0, updatedAt = "2026-07-15T10:00:00Z", sizeBytes = 2222,
        )

        val result = importer.import(attachmentBackup(incoming), ImportMode.MERGE, emptySet())

        assertEquals(1, result.updatedAttachments)
        assertEquals(emptySet<String>(), result.importedAttachmentFileNames)
        val after = storedAttachments().single()
        assertEquals("Neu", after.caption)
        assertEquals(Instant.parse("2026-07-15T10:00:00Z"), after.updatedAt)
        assertEquals(1111L, after.sizeBytes)
        assertEquals(47.5, after.latitude)
        assertEquals(11.0, after.longitude)
    }

    @Test
    fun merge_attachments_newerWithoutFileAndChangedLocationLeavesTheAttachmentUntouchedUntilTheFileComes() = runTest {
        seedStationWithAttachment(stationAttachment(1, caption = "Alt", updatedAt = "2026-07-10T10:00:00Z", sizeBytes = 1111))
        val before = storedAttachments()
        val incoming = stationAttachment(
            1, caption = "Neu", latitude = 47.5, longitude = 11.0, updatedAt = "2026-07-15T10:00:00Z", sizeBytes = 2222,
        )

        val withoutFile = importer.import(attachmentBackup(incoming), ImportMode.MERGE, emptySet())

        assertEquals(0, withoutFile.updatedAttachments)
        assertEquals(emptySet<String>(), withoutFile.importedAttachmentFileNames)
        assertEquals(before, storedAttachments())

        val withFile = importer.import(attachmentBackup(incoming), ImportMode.MERGE, setOf(incoming.fileName))

        assertEquals(1, withFile.updatedAttachments)
        assertEquals(setOf(incoming.fileName), withFile.importedAttachmentFileNames)
        val after = storedAttachments().single()
        assertEquals("Neu", after.caption)
        assertEquals(47.5, after.latitude)
        assertEquals(2222L, after.sizeBytes)
    }

    @Test
    fun merge_attachments_newerWithFileThatOnlyChangesTheCaptionStillTakesTheFile() = runTest {
        seedStationWithAttachment(stationAttachment(1, caption = "Alt", updatedAt = "2026-07-10T10:00:00Z", sizeBytes = 1111))
        val incoming = stationAttachment(1, caption = "Neu", updatedAt = "2026-07-15T10:00:00Z", sizeBytes = 2222)

        val result = importer.import(attachmentBackup(incoming), ImportMode.MERGE, setOf(incoming.fileName))

        assertEquals(setOf(incoming.fileName), result.importedAttachmentFileNames)
        assertEquals(2222L, storedAttachments().single().sizeBytes)
    }

    @Test
    fun merge_attachments_equalIncomingLeavesTheLocalAttachmentUntouched() = runTest {
        seedStationWithAttachment(stationAttachment(1, caption = "Lokal", updatedAt = "2026-07-10T10:00:00Z"))
        val before = storedAttachments()

        val result = importer.import(
            attachmentBackup(stationAttachment(1, caption = "Import", latitude = 47.5, longitude = 11.0, updatedAt = "2026-07-10T10:00:00Z")),
            ImportMode.MERGE,
        )

        assertEquals(0, result.updatedAttachments)
        assertEquals(0, result.addedAttachments)
        assertEquals(emptySet<String>(), result.importedAttachmentFileNames)
        assertEquals(before, storedAttachments())
    }

    @Test
    fun merge_attachments_olderIncomingLeavesTheLocalAttachmentUntouched() = runTest {
        seedStationWithAttachment(stationAttachment(1, caption = "Lokal", updatedAt = "2026-07-10T10:00:00Z"))
        val before = storedAttachments()

        val result = importer.import(
            attachmentBackup(stationAttachment(1, caption = "Import", latitude = 47.5, longitude = 11.0, updatedAt = "2026-07-05T10:00:00Z")),
            ImportMode.MERGE,
        )

        assertEquals(0, result.updatedAttachments)
        assertEquals(emptySet<String>(), result.importedAttachmentFileNames)
        assertEquals(before, storedAttachments())
    }

    @Test
    fun merge_attachments_unknownUuidIsAddedWithItsFileName() = runTest {
        seedStationWithAttachment(stationAttachment(1))

        val result = importer.import(attachmentBackup(stationAttachment(1), stationAttachment(2, caption = "Zusätzlich")), ImportMode.MERGE)

        assertEquals(1, result.addedAttachments)
        assertEquals(0, result.updatedAttachments)
        assertEquals(setOf(stationAttachment(2).fileName), result.importedAttachmentFileNames)
        assertEquals(setOf("Beschriftung 1", "Zusätzlich"), storedAttachments().map { it.caption }.toSet())
    }

    @Test
    fun merge_attachments_futureUpdatedAtIsCappedAtImportTimeAndDoesNotWinAgain() = runTest {
        seedStationWithAttachment(stationAttachment(1, caption = "Alt", updatedAt = "2026-07-10T10:00:00Z"))
        val future = stationAttachment(1, caption = "Zukunft", updatedAt = "2150-01-01T00:00:00Z")

        val first = importer.import(attachmentBackup(future), ImportMode.MERGE)
        val second = importer.import(attachmentBackup(future), ImportMode.MERGE)

        assertEquals(1, first.updatedAttachments)
        assertEquals(0, second.updatedAttachments)
        assertEquals(Instant.parse("2026-10-04T12:00:00Z"), storedAttachments().single().updatedAt)
    }

    @Test
    fun replace_attachments_keepsTheIncomingUpdatedAtAndNeverCountsUpdates() = runTest {
        seedStationWithAttachment(stationAttachment(1, caption = "Lokal", updatedAt = "2026-07-10T10:00:00Z"))

        val result = importer.import(
            attachmentBackup(stationAttachment(1, caption = "Import", updatedAt = "2026-07-05T10:00:00Z")),
            ImportMode.REPLACE,
        )

        assertEquals(1, result.addedAttachments)
        assertEquals(0, result.updatedAttachments)
        assertEquals(setOf(stationAttachment(1).fileName), result.importedAttachmentFileNames)
        val stored = storedAttachments().single()
        assertEquals("Import", stored.caption)
        assertEquals(Instant.parse("2026-07-05T10:00:00Z"), stored.updatedAt)
    }

    @Test
    fun replacingDataClearsLocalDraftsButMergingKeepsThem() = runTest {
        db.formDraftDao().put(FormDraftEntity("TOUR", 1, "raw draft", 1))
        val empty = backup(tours = emptyList(), vehicles = emptyList())
        importer.import(empty, ImportMode.MERGE)
        assertEquals("raw draft", db.formDraftDao().get("TOUR", 1))
        importer.import(empty, ImportMode.REPLACE)
        assertEquals(null, db.formDraftDao().get("TOUR", 1))
    }

    @Test
    fun mergeAndReplace_preserveWifiExpenseChoice() = runTest {
        val importedStation = station(1).copy(wifiCost = Money(500, EUR), wifiCostIsExpense = true)
        val importedVehicle = BackupVehicle(vehicle(1), emptyList(), emptyList())
        val stationBackup = backup(
            tours = emptyList(),
            vehicles = listOf(importedVehicle),
            stations = listOf(importedStation),
            stationVehicleUuid = mapOf(stationUuid(1) to vehicleUuid(1)),
        )

        importer.import(stationBackup, ImportMode.MERGE)
        assertEquals(true, storedStations().single().wifiCostIsExpense)

        val priceInfoBackup = stationBackup.copy(stations = listOf(importedStation.copy(wifiCostIsExpense = false)))
        importer.import(priceInfoBackup, ImportMode.REPLACE)
        val replaced = storedStations().single()
        assertEquals(Money(500, EUR), replaced.wifiCost)
        assertFalse(replaced.wifiCostIsExpense)
    }

    @Test
    fun merge_diaryEntries_addsNewUpdatesNewerKeepsOlderOrEqualUnchanged() = runTest {
        val localTourId = db.tourDao().insert(tour(1).toEntity())
        db.diaryEntryDao().insert(diaryEntry(1, text = "Lokal alt", updatedAt = "2026-07-10T10:00:00Z").copy(tourId = localTourId).toEntity())
        db.diaryEntryDao().insert(
            diaryEntry(2, text = "Lokal neu", updatedAt = "2026-07-20T10:00:00Z").copy(tourId = localTourId, date = LocalDate.of(2026, 7, 2)).toEntity(),
        )

        val result = importer.import(
            backup(
                tours = listOf(tour(1)),
                diaryEntries = listOf(
                    BackupDiaryEntry(diaryEntry(1, text = "Import neu", updatedAt = "2026-07-15T10:00:00Z"), uuid(1)),
                    BackupDiaryEntry(diaryEntry(2, text = "Import alt", updatedAt = "2026-07-15T10:00:00Z").copy(date = LocalDate.of(2026, 7, 2)), uuid(1)),
                    BackupDiaryEntry(diaryEntry(3, text = "Import zusätzlich").copy(date = LocalDate.of(2026, 7, 3)), uuid(1)),
                ),
            ),
            ImportMode.MERGE,
        )

        assertEquals(1, result.addedDiaryEntries)
        assertEquals(1, result.updatedDiaryEntries)
        assertEquals(
            setOf("Import neu", "Lokal neu", "Import zusätzlich"),
            db.diaryEntryDao().getAll().map { it.text }.toSet(),
        )
    }

    @Test
    fun merge_resolvesStationVehicleAndTourFromTheirUuids() = runTest {
        val result = importer.import(
            backup(
                tours = listOf(tour(1).copy(vehicleId = 0)),
                vehicles = listOf(BackupVehicle(vehicle(1), emptyList(), emptyList())),
                tourVehicleUuid = mapOf(uuid(1) to vehicleUuid(1)),
                stations = listOf(station(1)),
                stationVehicleUuid = mapOf(stationUuid(1) to vehicleUuid(1)),
                stationTourUuid = mapOf(stationUuid(1) to uuid(1)),
            ),
            ImportMode.MERGE,
        )

        assertEquals(1, result.addedStations)
        val storedStation = storedStations().single()
        val importedVehicleId = vehicles.allVehicles().single { it.uuid == vehicleUuid(1) }.id
        assertEquals(importedVehicleId, storedStation.vehicleId)
        assertEquals(tours.allTours().single().id, storedStation.tourId)
    }

    @Test
    fun merge_resolvesLegacyStationVehicleFromItsTourWhenVehicleUuidIsAbsent() = runTest {
        // Aus alten Stellplatz-Feldern abgeleitete Stationen tragen keine eigene Fahrzeug-UUID.
        val result = importer.import(
            backup(
                tours = listOf(tour(1)),
                stations = listOf(station(1)),
                stationTourUuid = mapOf(stationUuid(1) to uuid(1)),
            ),
            ImportMode.MERGE,
        )

        assertEquals(1, result.addedStations)
        val storedStation = storedStations().single()
        assertEquals(vehicleId, storedStation.vehicleId)
        assertEquals(tours.allTours().single().id, storedStation.tourId)
    }

    @Test
    fun merge_resolvesLogEntryStationLinkByUuid() = runTest {
        val result = importer.import(
            backup(
                tours = emptyList(),
                vehicles = listOf(BackupVehicle(vehicle(1), emptyList(), listOf(logEntry(1)))),
                stations = listOf(station(1)),
                stationVehicleUuid = mapOf(stationUuid(1) to vehicleUuid(1)),
                logEntryStationUuid = mapOf(logEntryUuid(1) to stationUuid(1)),
            ),
            ImportMode.MERGE,
        )

        assertEquals(1, result.addedStations)
        assertEquals(1, result.addedLogEntries)
        val storedStation = RoomStationRepository(db, logs).allStations().single()
        val importedEntry = logs.allEntries().single { it.uuid == logEntryUuid(1) }
        assertEquals(storedStation.id, importedEntry.stationId)
    }

    @Test
    fun merge_logEntryWithoutAStationLink_staysUnlinked() = runTest {
        importer.import(
            backup(
                tours = emptyList(),
                vehicles = listOf(BackupVehicle(vehicle(1), emptyList(), listOf(logEntry(1)))),
            ),
            ImportMode.MERGE,
        )

        assertEquals(null, logs.allEntries().single { it.uuid == logEntryUuid(1) }.stationId)
    }

    @Test
    fun replace_resolvesLogEntryStationLinkByUuid() = runTest {
        val result = importer.import(
            backup(
                tours = emptyList(),
                vehicles = listOf(BackupVehicle(vehicle(1), emptyList(), listOf(logEntry(1)))),
                stations = listOf(station(1)),
                stationVehicleUuid = mapOf(stationUuid(1) to vehicleUuid(1)),
                logEntryStationUuid = mapOf(logEntryUuid(1) to stationUuid(1)),
            ),
            ImportMode.REPLACE,
        )

        assertEquals(1, result.addedStations)
        val storedStation = RoomStationRepository(db, logs).allStations().single()
        val importedEntry = logs.allEntries().single { it.uuid == logEntryUuid(1) }
        assertEquals(storedStation.id, importedEntry.stationId)
    }

    @Test
    fun replace_stations_removesEverythingNotInBackup() = runTest {
        RoomStationRepository(db, RoomLogRepository(db)).restore(station(1, name = "Lokal").copy(vehicleId = vehicleId))

        val result = importer.import(
            backup(
                tours = emptyList(),
                vehicles = listOf(BackupVehicle(vehicle(1), emptyList(), emptyList())),
                stations = listOf(station(2, name = "Import")),
                stationVehicleUuid = mapOf(stationUuid(2) to vehicleUuid(1)),
            ),
            ImportMode.REPLACE,
        )

        assertEquals(1, result.addedStations)
        assertEquals(listOf("Import"), storedStations().map { it.name })
    }

    @Test
    fun replace_diaryEntries_removesEverythingNotInBackup() = runTest {
        val localTourId = db.tourDao().insert(tour(1).toEntity())
        db.diaryEntryDao().insert(diaryEntry(1, text = "Lokal").copy(tourId = localTourId).toEntity())

        val result = importer.import(
            backup(
                tours = listOf(tour(2)),
                diaryEntries = listOf(BackupDiaryEntry(diaryEntry(2, text = "Import"), uuid(2))),
            ),
            ImportMode.REPLACE,
        )

        assertEquals(1, result.addedDiaryEntries)
        assertEquals(listOf("Import"), db.diaryEntryDao().getAll().map { it.text })
    }

    @Test
    fun merge_checklistTemplates_addsNewUpdatesNewerKeepsOlderOrEqualUnchanged() = runTest {
        db.checklistTemplateDao().insertWithItems(
            checklistTemplate(1, name = "Lokal alt", updatedAt = "2026-07-10T10:00:00Z").toEntity(),
            emptyList(),
        )
        db.checklistTemplateDao().insertWithItems(
            checklistTemplate(2, name = "Lokal neu", updatedAt = "2026-07-20T10:00:00Z").toEntity(),
            emptyList(),
        )

        val result = importer.import(
            backup(
                tours = emptyList(),
                checklistTemplates = listOf(
                    checklistTemplate(1, name = "Import neu", updatedAt = "2026-07-15T10:00:00Z"),
                    checklistTemplate(2, name = "Import alt", updatedAt = "2026-07-15T10:00:00Z"),
                    checklistTemplate(3, name = "Import zusätzlich"),
                ),
            ),
            ImportMode.MERGE,
        )

        assertEquals(1, result.addedChecklistTemplates)
        assertEquals(1, result.updatedChecklistTemplates)
        assertEquals(
            setOf("Import neu", "Lokal neu", "Import zusätzlich"),
            RoomChecklistTemplateRepository(db).observeAll().first().map { it.name }.toSet(),
        )
    }

    @Test
    fun replace_checklistTemplates_removesEverythingNotInBackup() = runTest {
        db.checklistTemplateDao().insertWithItems(checklistTemplate(1, name = "Lokal").toEntity(), emptyList())

        val result = importer.import(
            backup(tours = emptyList(), checklistTemplates = listOf(checklistTemplate(2, name = "Import"))),
            ImportMode.REPLACE,
        )

        assertEquals(1, result.addedChecklistTemplates)
        assertEquals(listOf("Import"), RoomChecklistTemplateRepository(db).observeAll().first().map { it.name })
    }

    private fun importerWith(paymentMethods: FakePaymentMethodRepository) =
        RoomBackupImporter(db, Clock.fixed(Instant.parse("2026-10-04T12:00:00Z"), ZoneOffset.UTC), paymentMethods = paymentMethods)

    @Test
    fun merge_paymentMethods_appendsMissingEntriesAndKeepsLocalOnes() = runTest {
        val repository = FakePaymentMethodRepository(listOf("Bar", "PayPal"))

        val result = importerWith(repository).import(
            backup(tours = emptyList()).copy(paymentMethods = listOf("paypal", "Apple Pay")),
            ImportMode.MERGE,
        )

        assertEquals(listOf("Bar", "PayPal", "Apple Pay"), repository.methods.value)
        assertEquals(3, result.importedPaymentMethods)
    }

    @Test
    fun merge_paymentMethods_reportsEntriesThatDoNotFitIntoAFullList() = runTest {
        val local = (1..29).map { "Local $it" }
        val repository = FakePaymentMethodRepository(local)

        val result = importerWith(repository).import(
            backup(tours = emptyList()).copy(paymentMethods = listOf("Local 1", "New A", "New B")),
            ImportMode.MERGE,
        )

        assertEquals(local + "New A", repository.methods.value)
        assertEquals(30, result.importedPaymentMethods)
        assertEquals(1, result.skippedPaymentMethods)
    }

    @Test
    fun replace_paymentMethods_replacesTheLocalList() = runTest {
        val repository = FakePaymentMethodRepository(listOf("Bar", "PayPal"))

        importerWith(repository).import(backup(tours = emptyList()).copy(paymentMethods = listOf("Apple Pay")), ImportMode.REPLACE)

        assertEquals(listOf("Apple Pay"), repository.methods.value)
    }

    @Test
    fun import_withoutPaymentMethodsInTheBackup_leavesTheLocalListUntouched() = runTest {
        val repository = FakePaymentMethodRepository(listOf("Bar"))

        val result = importerWith(repository).import(backup(tours = emptyList()), ImportMode.REPLACE)

        assertEquals(listOf("Bar"), repository.methods.value)
        assertEquals(0, result.importedPaymentMethods)
    }

    @Test
    fun merge_homeLocations_addsNewUpdatesNewerKeepsOlderOrEqualUnchanged() = runTest {
        db.homeLocationDao().insert(homeLocation(1, name = "Lokal alt", updatedAt = "2026-07-10T10:00:00Z").toEntity())
        db.homeLocationDao().insert(homeLocation(2, name = "Lokal neu", updatedAt = "2026-07-20T10:00:00Z").toEntity())

        val result = importer.import(
            backup(
                tours = emptyList(),
                homeLocations = listOf(
                    homeLocation(1, name = "Import neu", updatedAt = "2026-07-15T10:00:00Z"),
                    homeLocation(2, name = "Import alt", updatedAt = "2026-07-15T10:00:00Z"),
                    homeLocation(3, name = "Import zusätzlich"),
                ),
            ),
            ImportMode.MERGE,
        )

        assertEquals(1, result.addedHomeLocations)
        assertEquals(1, result.updatedHomeLocations)
        assertEquals(
            setOf("Import neu", "Lokal neu", "Import zusätzlich"),
            RoomHomeLocationRepository(db).observeAll().first().map { it.name }.toSet(),
        )
    }

    @Test
    fun replace_homeLocations_removesEverythingNotInBackup() = runTest {
        db.homeLocationDao().insert(homeLocation(1, name = "Lokal").toEntity())

        val result = importer.import(
            backup(tours = emptyList(), homeLocations = listOf(homeLocation(2, name = "Import"))),
            ImportMode.REPLACE,
        )

        assertEquals(1, result.addedHomeLocations)
        assertEquals(listOf("Import"), RoomHomeLocationRepository(db).observeAll().first().map { it.name })
    }

    @Test
    fun merge_checklists_addsNewUpdatesNewerKeepsOlderOrEqualUnchanged() = runTest {
        val localTourId = db.tourDao().insert(tour(1).toEntity())
        db.checklistDao().insertWithItems(
            checklist(1, tourUuid = null).checklist.copy(title = "Lokal alt", updatedAt = Instant.parse("2026-07-10T10:00:00Z"), vehicleId = vehicleId).toEntity(),
            emptyList(),
        )
        db.checklistDao().insertWithItems(
            checklist(2, tourUuid = null).checklist.copy(title = "Lokal neu", updatedAt = Instant.parse("2026-07-20T10:00:00Z"), vehicleId = vehicleId).toEntity(),
            emptyList(),
        )

        val result = importer.import(
            backup(
                tours = listOf(tour(1)),
                vehicles = listOf(BackupVehicle(vehicle(1), emptyList(), emptyList())),
                tourVehicleUuid = mapOf(uuid(1) to vehicleUuid(1)),
                checklists = listOf(
                    checklist(1, tourUuid = null, title = "Import neu", updatedAt = "2026-07-15T10:00:00Z"),
                    checklist(2, tourUuid = null, title = "Import alt", updatedAt = "2026-07-15T10:00:00Z"),
                    checklist(3, tourUuid = null, title = "Import zusätzlich"),
                ),
            ),
            ImportMode.MERGE,
        )

        assertEquals(1, result.addedChecklists)
        assertEquals(1, result.updatedChecklists)
        assertEquals(
            setOf("Import neu", "Lokal neu", "Import zusätzlich"),
            RoomChecklistRepository(db).allChecklists().map { it.title }.toSet(),
        )
    }

    @Test
    fun merge_resolvesChecklistVehicleAndTourFromTheirUuids() = runTest {
        val result = importer.import(
            backup(
                tours = listOf(tour(1).copy(vehicleId = 0)),
                vehicles = listOf(BackupVehicle(vehicle(1), emptyList(), emptyList())),
                tourVehicleUuid = mapOf(uuid(1) to vehicleUuid(1)),
                checklists = listOf(checklist(1, tourUuid = uuid(1))),
            ),
            ImportMode.MERGE,
        )

        assertEquals(1, result.addedChecklists)
        val storedChecklist = RoomChecklistRepository(db).allChecklists().single()
        val importedVehicleId = vehicles.allVehicles().single { it.uuid == vehicleUuid(1) }.id
        assertEquals(importedVehicleId, storedChecklist.vehicleId)
        assertEquals(tours.allTours().single().id, storedChecklist.tourId)
    }

    @Test
    fun merge_checklistWithoutATour_staysWithoutATour() = runTest {
        val result = importer.import(
            backup(
                tours = emptyList(),
                vehicles = listOf(BackupVehicle(vehicle(1), emptyList(), emptyList())),
                checklists = listOf(checklist(1, tourUuid = null)),
            ),
            ImportMode.MERGE,
        )

        assertEquals(1, result.addedChecklists)
        assertEquals(null, RoomChecklistRepository(db).allChecklists().single().tourId)
    }

    @Test
    fun replace_checklists_removesEverythingNotInBackup() = runTest {
        db.checklistDao().insertWithItems(
            checklist(1, tourUuid = null).checklist.copy(title = "Lokal", vehicleId = vehicleId).toEntity(),
            emptyList(),
        )

        val result = importer.import(
            backup(
                tours = emptyList(),
                vehicles = listOf(BackupVehicle(vehicle(1), emptyList(), emptyList())),
                checklists = listOf(checklist(2, tourUuid = null, title = "Import")),
            ),
            ImportMode.REPLACE,
        )

        assertEquals(1, result.addedChecklists)
        assertEquals(listOf("Import"), RoomChecklistRepository(db).allChecklists().map { it.title })
    }

    @Test
    fun legacyFormat8Backup_importsWithoutChecklistTemplatesOrChecklists() = runTest {
        val text = """
            {
              "format": "camperlog-backup",
              "schemaVersion": 8,
              "exportedAt": "2026-10-04T12:00:00Z",
              "mainCurrency": "SEK",
              "exchangeRates": [],
              "tours": []
            }
        """.trimIndent()
        val decoded = (decodeBackup(text) as BackupReadResult.Success).backup

        val result = importer.import(decoded, ImportMode.MERGE)

        assertEquals(0, result.addedChecklistTemplates)
        assertEquals(0, result.addedChecklists)
        assertEquals(emptyList<ChecklistTemplate>(), RoomChecklistTemplateRepository(db).observeAll().first())
        assertEquals(emptyList<Checklist>(), RoomChecklistRepository(db).allChecklists())
    }

    @Test
    fun legacyFormat11Backup_importsTourWithoutNameOrSlug() = runTest {
        val text = """
            {
              "format": "camperlog-backup",
              "schemaVersion": 11,
              "exportedAt": "2026-10-04T12:00:00Z",
              "mainCurrency": "SEK",
              "exchangeRates": [],
              "tours": [
                {
                  "uuid": "6b6f5e2a-6c1d-4e8a-9f3b-2d7c1a4e5f60",
                  "startDate": "2026-07-04",
                  "endDate": "2026-07-05",
                  "destination": "Lofoten",
                  "tourType": "WEEKEND",
                  "travelDays": 2,
                  "overnightStays": 1,
                  "distanceKm": 100,
                  "notes": "",
                  "createdAt": "2026-07-04T10:00:00Z",
                  "updatedAt": "2026-07-04T10:00:00Z"
                }
              ]
            }
        """.trimIndent()
        val decoded = (decodeBackup(text) as BackupReadResult.Success).backup

        val result = importer.import(decoded, ImportMode.MERGE)

        assertEquals(1, result.addedTours)
        val imported = tours.allTours().single()
        assertEquals("Lofoten", imported.destination)
        assertEquals("", imported.name)
        assertEquals("", imported.slug)
    }

    @Test
    fun legacyPitchFromAnOldTour_isImportedAsOneOvernightStation() = runTest {
        val text = """
            {
              "format": "camperlog-backup",
              "schemaVersion": 1,
              "exportedAt": "2026-10-04T12:00:00Z",
              "mainCurrency": "SEK",
              "exchangeRates": [],
              "tours": [
                {
                  "uuid": "${uuid(9)}",
                  "startDate": "2026-07-09",
                  "endDate": "2026-07-22",
                  "destination": "Lofoten",
                  "tourType": "VACATION",
                  "travelDays": 14,
                  "overnightStays": 13,
                  "distanceKm": 3420,
                  "costs": [],
                  "pitchAssigned": true,
                  "electricityFlatRate": "YES",
                  "lteQuality": "GOOD",
                  "pitchSlope": "LEVEL",
                  "levelingBlocksUsed": false,
                  "notes": "",
                  "mapLink": null,
                  "createdAt": "2026-07-23T08:00:00Z",
                  "updatedAt": "2026-07-23T08:00:00Z"
                }
              ]
            }
        """.trimIndent()
        val decoded = (decodeBackup(text) as BackupReadResult.Success).backup

        val result = importer.import(decoded, ImportMode.MERGE)

        assertEquals(1, result.addedTours)
        assertEquals(1, result.addedStations)
        val storedTour = tours.allTours().single()
        val storedStation = storedStations().single()
        assertEquals(storedTour.id, storedStation.tourId)
        assertEquals(storedTour.vehicleId, storedStation.vehicleId)
        assertEquals(13, storedStation.nights)
        assertEquals("Lofoten", storedStation.name)
        assertEquals(ElectricityBilling.FLAT_PER_STAY, storedStation.electricityBilling)
    }

    @Test
    fun legacyPitchWithOnlySomeFieldsSet_isImportedWithTheRestNull() = runTest {
        // Ein beschädigtes oder handgebautes altes Format kann einzelne der fünf Felder auslassen;
        // der Import darf deswegen nicht an der ganzen Tour scheitern.
        val text = """
            {
              "format": "camperlog-backup",
              "schemaVersion": 1,
              "exportedAt": "2026-10-04T12:00:00Z",
              "mainCurrency": "SEK",
              "exchangeRates": [],
              "tours": [
                {
                  "uuid": "${uuid(10)}",
                  "startDate": "2026-07-09",
                  "endDate": "2026-07-22",
                  "destination": "Lofoten",
                  "tourType": "VACATION",
                  "travelDays": 14,
                  "overnightStays": 13,
                  "distanceKm": 3420,
                  "costs": [],
                  "pitchAssigned": true,
                  "notes": "",
                  "mapLink": null,
                  "createdAt": "2026-07-23T08:00:00Z",
                  "updatedAt": "2026-07-23T08:00:00Z"
                }
              ]
            }
        """.trimIndent()

        val result = importer.import(decodedBackup(text), ImportMode.MERGE)

        assertEquals(1, result.addedTours)
        assertEquals(1, result.addedStations)
        val storedStation = storedStations().single()
        assertEquals(true, storedStation.pitchAssigned)
        assertEquals(null, storedStation.electricityBilling)
        assertEquals(null, storedStation.lteQuality)
        assertEquals(null, storedStation.pitchSlope)
        assertEquals(null, storedStation.levelingBlocksUsed)
    }

    @Test
    fun merge_importsStationCostsAndReplacesThemOnUpdate() = runTest {
        val costs = listOf(StationCost(CostCategory.SUPPLY, Money(500, EUR)))
        importer.import(
            backup(
                tours = emptyList(),
                vehicles = listOf(BackupVehicle(vehicle(1), emptyList(), emptyList())),
                stations = listOf(station(1).copy(costs = costs)),
                stationVehicleUuid = mapOf(stationUuid(1) to vehicleUuid(1)),
            ),
            ImportMode.MERGE,
        )
        assertEquals(costs, storedStations().single().costs)

        val newerCosts = listOf(StationCost(CostCategory.FUEL, Money(3000, nok)))
        val result = importer.import(
            backup(
                tours = emptyList(),
                vehicles = listOf(BackupVehicle(vehicle(1), emptyList(), emptyList())),
                stations = listOf(station(1, updatedAt = "2026-07-02T10:00:00Z").copy(costs = newerCosts)),
                stationVehicleUuid = mapOf(stationUuid(1) to vehicleUuid(1)),
            ),
            ImportMode.MERGE,
        )

        assertEquals(1, result.updatedStations)
        assertEquals(newerCosts, storedStations().single().costs)
    }

    /** Minimale, von Hand gebaute Sicherungen jeder historischen Formatversion mit nur ihren eigenen Feldern. */
    private fun decodedBackup(text: String) = (decodeBackup(text) as BackupReadResult.Success).backup

    @Test
    fun importsMinimalVersion1Backup() = runTest {
        val text = """
            {
              "format": "camperlog-backup",
              "schemaVersion": 1,
              "exportedAt": "2026-10-04T12:00:00Z",
              "mainCurrency": "SEK",
              "exchangeRates": [],
              "tours": [
                {
                  "uuid": "${uuid(201)}",
                  "startDate": "2026-07-01",
                  "endDate": "2026-07-02",
                  "destination": "Minimal v1",
                  "tourType": "VACATION",
                  "travelDays": 1,
                  "overnightStays": 0,
                  "distanceKm": 10,
                  "createdAt": "2026-07-01T10:00:00Z",
                  "updatedAt": "2026-07-01T10:00:00Z"
                }
              ]
            }
        """.trimIndent()

        val result = importer.import(decodedBackup(text), ImportMode.MERGE)

        assertEquals(1, result.addedTours)
        assertEquals(0, result.addedStations)
        assertEquals("Minimal v1", storedTours().single().destination)
    }

    @Test
    fun importsMinimalVersion2Backup() = runTest {
        val text = """
            {
              "format": "camperlog-backup",
              "schemaVersion": 2,
              "exportedAt": "2026-10-04T12:00:00Z",
              "mainCurrency": "SEK",
              "exchangeRates": [],
              "tours": [
                {
                  "uuid": "${uuid(202)}",
                  "startDate": "2026-07-01",
                  "endDate": "2026-07-02",
                  "destination": "Minimal v2",
                  "tourType": "VACATION",
                  "travelDays": 1,
                  "overnightStays": 0,
                  "distanceKm": 10,
                  "createdAt": "2026-07-01T10:00:00Z",
                  "updatedAt": "2026-07-01T10:00:00Z",
                  "vehicleUuid": "${vehicleUuid(202)}"
                }
              ],
              "vehicles": [
                {
                  "uuid": "${vehicleUuid(202)}",
                  "createdAt": "2026-01-01T00:00:00Z",
                  "updatedAt": "2026-01-01T00:00:00Z"
                }
              ],
              "currentVehicle": "${vehicleUuid(202)}"
            }
        """.trimIndent()

        val result = importer.import(decodedBackup(text), ImportMode.MERGE)

        assertEquals(1, result.addedTours)
        assertEquals(1, result.addedVehicles)
        val storedVehicleId = vehicles.allVehicles().single { it.uuid == vehicleUuid(202) }.id
        assertEquals(storedVehicleId, tours.allTours().single().vehicleId)
    }

    @Test
    fun importsMinimalVersion3Backup() = runTest {
        val text = """
            {
              "format": "camperlog-backup",
              "schemaVersion": 3,
              "exportedAt": "2026-10-04T12:00:00Z",
              "mainCurrency": "SEK",
              "exchangeRates": [],
              "tours": [],
              "vehicles": [
                {
                  "uuid": "${vehicleUuid(203)}",
                  "createdAt": "2026-01-01T00:00:00Z",
                  "updatedAt": "2026-01-01T00:00:00Z"
                }
              ],
              "currentVehicle": "${vehicleUuid(203)}",
              "stations": [
                {
                  "uuid": "${stationUuid(203)}",
                  "type": "SIGHT",
                  "date": "2026-07-01",
                  "createdAt": "2026-07-01T10:00:00Z",
                  "updatedAt": "2026-07-01T10:00:00Z",
                  "vehicleUuid": "${vehicleUuid(203)}"
                }
              ]
            }
        """.trimIndent()

        val result = importer.import(decodedBackup(text), ImportMode.MERGE)

        assertEquals(1, result.addedVehicles)
        assertEquals(1, result.addedStations)
        assertEquals(StationType.SIGHT, storedStations().single().type)
    }

    @Test
    fun importsMinimalVersion4Backup() = runTest {
        val text = """
            {
              "format": "camperlog-backup",
              "schemaVersion": 4,
              "exportedAt": "2026-10-04T12:00:00Z",
              "mainCurrency": "SEK",
              "exchangeRates": [],
              "tours": [],
              "vehicles": [
                {
                  "uuid": "${vehicleUuid(204)}",
                  "createdAt": "2026-01-01T00:00:00Z",
                  "updatedAt": "2026-01-01T00:00:00Z",
                  "logEntries": [
                    {
                      "uuid": "${logEntryUuid(204)}",
                      "type": "CASSETTE_EMPTIED",
                      "date": "2026-06-01",
                      "createdAt": "2026-06-01T00:00:00Z",
                      "stationUuid": "${stationUuid(204)}"
                    }
                  ]
                }
              ],
              "currentVehicle": "${vehicleUuid(204)}",
              "stations": [
                {
                  "uuid": "${stationUuid(204)}",
                  "type": "SIGHT",
                  "date": "2026-07-01",
                  "createdAt": "2026-07-01T10:00:00Z",
                  "updatedAt": "2026-07-01T10:00:00Z",
                  "vehicleUuid": "${vehicleUuid(204)}"
                }
              ]
            }
        """.trimIndent()

        val result = importer.import(decodedBackup(text), ImportMode.MERGE)

        assertEquals(1, result.addedStations)
        assertEquals(1, result.addedLogEntries)
        val storedStation = RoomStationRepository(db, logs).allStations().single()
        val storedEntry = logs.allEntries().single()
        assertEquals(storedStation.id, storedEntry.stationId)
    }

    @Test
    fun importsMinimalVersion5Backup() = runTest {
        val text = """
            {
              "format": "camperlog-backup",
              "schemaVersion": 5,
              "exportedAt": "2026-10-04T12:00:00Z",
              "mainCurrency": "SEK",
              "exchangeRates": [],
              "tours": [],
              "vehicles": [
                {
                  "uuid": "${vehicleUuid(205)}",
                  "createdAt": "2026-01-01T00:00:00Z",
                  "updatedAt": "2026-01-01T00:00:00Z"
                }
              ],
              "currentVehicle": "${vehicleUuid(205)}",
              "stations": [
                {
                  "uuid": "${stationUuid(205)}",
                  "type": "OVERNIGHT",
                  "date": "2026-07-01",
                  "nights": 2,
                  "createdAt": "2026-07-01T10:00:00Z",
                  "updatedAt": "2026-07-01T10:00:00Z",
                  "vehicleUuid": "${vehicleUuid(205)}",
                  "electricityBilling": "INCLUDED",
                  "electricityCurrency": "EUR"
                }
              ]
            }
        """.trimIndent()

        val result = importer.import(decodedBackup(text), ImportMode.MERGE)

        assertEquals(1, result.addedStations)
        assertEquals(ElectricityBilling.INCLUDED, storedStations().single().electricityBilling)
    }

    @Test
    fun importsMinimalVersion6Backup() = runTest {
        val text = """
            {
              "format": "camperlog-backup",
              "schemaVersion": 6,
              "exportedAt": "2026-10-04T12:00:00Z",
              "mainCurrency": "SEK",
              "exchangeRates": [],
              "tours": [],
              "vehicles": [
                {
                  "uuid": "${vehicleUuid(206)}",
                  "createdAt": "2026-01-01T00:00:00Z",
                  "updatedAt": "2026-01-01T00:00:00Z"
                }
              ],
              "currentVehicle": "${vehicleUuid(206)}",
              "vehicleDocuments": [
                {
                  "uuid": "${uuid(206)}",
                  "vehicleUuid": "${vehicleUuid(206)}",
                  "kind": "REGISTRATION",
                  "createdAt": "2026-07-01T10:00:00Z",
                  "updatedAt": "2026-07-01T10:00:00Z"
                }
              ],
              "attachments": [
                {
                  "uuid": "${repairUuid(206)}",
                  "ownerType": "VEHICLE_DOCUMENT",
                  "ownerUuid": "${uuid(206)}",
                  "fileName": "aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee.jpg",
                  "mimeType": "image/jpeg",
                  "sizeBytes": 1024,
                  "width": 800,
                  "height": 600,
                  "createdAt": "2026-07-01T10:00:00Z",
                  "zipPath": "Documents/Minimal/Fahrzeugschein.jpg"
                }
              ]
            }
        """.trimIndent()

        val result = importer.import(decodedBackup(text), ImportMode.MERGE)

        assertEquals(1, result.addedDocuments)
        assertEquals(1, result.addedAttachments)
    }

    private fun trackPoint(minutes: Long, tourId: Long = 0) = TrackPoint(
        tourId = tourId,
        segment = 1,
        recordedAt = Instant.parse("2026-07-01T08:00:00Z").plusSeconds(minutes * 60),
        latitude = 68.0,
        longitude = 14.0,
    )

    @Test
    fun merge_trackPoints_addsOnlyNewTimestamps() = runTest {
        val localTourId = db.tourDao().insert(tour(1).toEntity())
        db.trackPointDao().insertAll(listOf(trackPoint(0, localTourId).toEntity()))

        val result = importer.import(
            backup(tours = listOf(tour(1)), tracks = listOf(BackupTrack(uuid(1), listOf(trackPoint(0), trackPoint(15))))),
            ImportMode.MERGE,
        )

        assertEquals(1, result.addedTrackPoints)
        assertEquals(2, db.trackPointDao().getAll().count { it.tourId == localTourId })
    }

    @Test
    fun replace_trackPoints_removesLocalTrack() = runTest {
        val localTourId = db.tourDao().insert(tour(1).toEntity())
        db.trackPointDao().insertAll(listOf(trackPoint(0, localTourId).toEntity(), trackPoint(5, localTourId).toEntity()))

        val result = importer.import(
            backup(tours = listOf(tour(2)), tracks = listOf(BackupTrack(uuid(2), listOf(trackPoint(30))))),
            ImportMode.REPLACE,
        )

        assertEquals(1, result.addedTrackPoints)
        assertEquals(1, db.trackPointDao().getAll().size)
    }

    private fun loadProfileUuid(n: Int) = "a0000000-0000-4000-8000-%012d".format(n)
    private fun checkWeighingUuid(n: Int) = "90000000-0000-4000-8000-%012d".format(n)

    private fun checkWeighing(n: Int, total: Int = 1800 + n, updatedAt: String = "2026-07-01T10:00:00Z") = LoadCheckWeighing(
        uuid = checkWeighingUuid(n),
        vehicleId = 0,
        profileId = null,
        profileName = "Reise",
        weighedOn = LocalDate.of(2026, 6, n.coerceIn(1, 28)),
        measuredTotalKg = total,
        forecastTotalKg = 1750.0,
        note = "Notiz $n",
        createdAt = Instant.parse("2026-07-01T10:00:00Z"),
        updatedAt = Instant.parse(updatedAt),
    )

    private fun vehicleWithWeighings(
        profiles: List<LoadProfile>,
        vararg weighings: BackupLoadCheckWeighing,
        name: String = "Fahrzeug 1",
    ) = BackupVehicle(vehicle(1, name = name), emptyList(), emptyList(), loadProfiles = profiles, loadCheckWeighings = weighings.toList())

    private val reiseProfile = LoadProfile(uuid = loadProfileUuid(1), vehicleId = 0, name = "Reise")

    private suspend fun storedCheckWeighings(vehicleUuid: String): List<LoadCheckWeighing> {
        val id = vehicles.allVehicles().single { it.uuid == vehicleUuid }.id
        return RoomLoadPlanRepository(db).observePlan(id).first().checkWeighings
    }

    @Test
    fun merge_checkWeighings_addsNewUpdatesNewerKeepsOlderOrEqualAndLinksTheProfile() = runTest {
        val localVehicleId = db.vehicleDao().insert(vehicle(1).toEntity())
        val localProfileId = db.loadDao().insertProfile(LoadProfileEntity(uuid = loadProfileUuid(1), vehicleId = localVehicleId, name = "Reise"))
        suspend fun seed(n: Int, total: Int, updatedAt: String) = db.loadDao().insertCheckWeighing(
            checkWeighing(n, total, updatedAt).copy(vehicleId = localVehicleId, profileId = null).toEntity(),
        )
        seed(1, total = 1000, updatedAt = "2026-01-01T00:00:00Z")
        seed(2, total = 2000, updatedAt = "2026-09-01T00:00:00Z")

        val result = importer.import(
            backup(
                tours = emptyList(),
                vehicles = listOf(
                    vehicleWithWeighings(
                        listOf(reiseProfile),
                        BackupLoadCheckWeighing(checkWeighing(1, total = 1100, updatedAt = "2026-02-01T00:00:00Z"), loadProfileUuid(1)),
                        BackupLoadCheckWeighing(checkWeighing(2, total = 2100, updatedAt = "2026-01-01T00:00:00Z"), loadProfileUuid(1)),
                        BackupLoadCheckWeighing(checkWeighing(3, total = 1903), loadProfileUuid(1)),
                    ),
                ),
            ),
            ImportMode.MERGE,
        )

        assertEquals(1, result.addedLoadCheckWeighings)
        assertEquals(1, result.updatedLoadCheckWeighings)
        val stored = storedCheckWeighings(vehicleUuid(1)).associateBy { it.uuid }
        assertEquals(3, stored.size)
        assertEquals(1100, stored.getValue(checkWeighingUuid(1)).measuredTotalKg)
        assertEquals(localProfileId, stored.getValue(checkWeighingUuid(1)).profileId)
        assertEquals(2000, stored.getValue(checkWeighingUuid(2)).measuredTotalKg)
        assertEquals(1903, stored.getValue(checkWeighingUuid(3)).measuredTotalKg)
        assertEquals(localProfileId, stored.getValue(checkWeighingUuid(3)).profileId)
        assertEquals(localVehicleId, stored.getValue(checkWeighingUuid(3)).vehicleId)
    }

    @Test
    fun merge_checkWeighing_withAProfileThatOnlyExistsLocally_linksToTheLocalProfile() = runTest {
        val localVehicleId = db.vehicleDao().insert(vehicle(1).toEntity())
        val localProfileId = db.loadDao().insertProfile(LoadProfileEntity(uuid = loadProfileUuid(1), vehicleId = localVehicleId, name = "Reise"))

        importer.import(
            backup(
                tours = emptyList(),
                vehicles = listOf(vehicleWithWeighings(emptyList(), BackupLoadCheckWeighing(checkWeighing(1), loadProfileUuid(1)))),
            ),
            ImportMode.MERGE,
        )

        assertEquals(localProfileId, storedCheckWeighings(vehicleUuid(1)).single().profileId)
    }

    @Test
    fun merge_checkWeighing_withAnUnresolvedProfileUuid_keepsTheNameAndHasNoProfile() = runTest {
        importer.import(
            backup(
                tours = emptyList(),
                vehicles = listOf(vehicleWithWeighings(listOf(reiseProfile), BackupLoadCheckWeighing(checkWeighing(1), loadProfileUuid(9)))),
            ),
            ImportMode.MERGE,
        )

        val stored = storedCheckWeighings(vehicleUuid(1)).single()
        assertNull(stored.profileId)
        assertEquals("Reise", stored.profileName)
    }

    @Test
    fun merge_checkWeighing_withoutAProfileUuid_staysWithoutAProfile() = runTest {
        importer.import(
            backup(
                tours = emptyList(),
                vehicles = listOf(vehicleWithWeighings(listOf(reiseProfile), BackupLoadCheckWeighing(checkWeighing(1), profileUuid = null))),
            ),
            ImportMode.MERGE,
        )

        assertNull(storedCheckWeighings(vehicleUuid(1)).single().profileId)
    }

    @Test
    fun replace_checkWeighings_removesEverythingNotInBackupAndLinksTheBackupProfile() = runTest {
        val localVehicleId = db.vehicleDao().insert(vehicle(1).toEntity())
        db.loadDao().insertCheckWeighing(checkWeighing(7).copy(vehicleId = localVehicleId).toEntity())

        val result = importer.import(
            backup(
                tours = emptyList(),
                vehicles = listOf(
                    vehicleWithWeighings(
                        listOf(reiseProfile),
                        BackupLoadCheckWeighing(checkWeighing(1), loadProfileUuid(1)),
                        BackupLoadCheckWeighing(checkWeighing(2), null),
                    ),
                ),
            ),
            ImportMode.REPLACE,
        )

        assertEquals(2, result.addedLoadCheckWeighings)
        val stored = storedCheckWeighings(vehicleUuid(1)).associateBy { it.uuid }
        assertEquals(setOf(checkWeighingUuid(1), checkWeighingUuid(2)), stored.keys)
        val newProfileId = RoomLoadPlanRepository(db).observePlan(vehicles.allVehicles().single { it.uuid == vehicleUuid(1) }.id).first().profiles.single().id
        assertEquals(newProfileId, stored.getValue(checkWeighingUuid(1)).profileId)
        assertNull(stored.getValue(checkWeighingUuid(2)).profileId)
    }

    @Test
    fun futureCheckWeighingDatesAndTimestamps_areCappedAtImportTime() = runTest {
        val future = checkWeighing(1, updatedAt = "2150-01-01T00:00:00Z").copy(
            weighedOn = LocalDate.of(2150, 1, 1),
            createdAt = Instant.parse("2150-01-01T00:00:00Z"),
        )

        importer.import(
            backup(tours = emptyList(), vehicles = listOf(vehicleWithWeighings(emptyList(), BackupLoadCheckWeighing(future, null)))),
            ImportMode.MERGE,
        )

        val stored = storedCheckWeighings(vehicleUuid(1)).single()
        assertEquals(LocalDate.of(2026, 10, 4), stored.weighedOn)
        assertEquals(Instant.parse("2026-10-04T12:00:00Z"), stored.createdAt)
        assertEquals(Instant.parse("2026-10-04T12:00:00Z"), stored.updatedAt)
    }
}
