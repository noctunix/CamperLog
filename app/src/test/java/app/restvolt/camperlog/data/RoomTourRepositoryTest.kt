package app.restvolt.camperlog.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.restvolt.camperlog.domain.AttachmentOwnerType
import app.restvolt.camperlog.domain.CostCategory
import app.restvolt.camperlog.domain.EUR
import app.restvolt.camperlog.domain.ElectricityBilling
import app.restvolt.camperlog.domain.ElectricityFlatRate
import app.restvolt.camperlog.domain.LteQuality
import app.restvolt.camperlog.domain.Money
import app.restvolt.camperlog.domain.PitchSlope
import app.restvolt.camperlog.domain.Station
import app.restvolt.camperlog.domain.StationCost
import app.restvolt.camperlog.domain.StationType
import app.restvolt.camperlog.domain.Tour
import app.restvolt.camperlog.domain.RunningTourAlreadyExistsException
import app.restvolt.camperlog.domain.TourTotals
import app.restvolt.camperlog.domain.TourType
import app.restvolt.camperlog.domain.YearTotals
import java.time.Instant
import java.time.LocalDate
import java.util.Currency
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RoomTourRepositoryTest {

    private lateinit var db: CamperLogDatabase
    private lateinit var repository: RoomTourRepository
    private lateinit var stations: RoomStationRepository
    private var now = Instant.parse("2026-01-01T10:00:00Z")
    private var vehicleId = 0L

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), CamperLogDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = RoomTourRepository(db) { now }
        stations = RoomStationRepository(db, RoomLogRepository(db)) { now }
        vehicleId = runBlocking {
            db.vehicleDao().insert(VehicleEntity(uuid = "vehicle-1", createdAtMillis = 0, updatedAtMillis = 0))
        }
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun hasToursReflectsWhetherAnyTourIsStored() = runTest {
        assertFalse(repository.hasTours())

        repository.save(tour(start = "2026-05-01", destination = "Gardasee"))

        assertTrue(repository.hasTours())
    }

    @Test
    fun insertReadUpdateDelete() = runTest {
        val id = repository.save(tour(start = "2026-05-01", destination = "Gardasee"))
        val stored = checkNotNull(repository.observeTour(id).first())
        assertEquals("Gardasee", stored.destination)
        assertEquals(now, stored.createdAt)
        assertEquals(now, stored.updatedAt)
        assertEquals(4, UUID.fromString(stored.uuid).version())
        assertEquals(
            tour(start = "2026-05-01", destination = "Gardasee").copy(id = id, uuid = stored.uuid, createdAt = now, updatedAt = now),
            stored,
        )

        val created = now
        now = Instant.parse("2026-02-01T12:00:00Z")
        repository.save(stored.copy(destination = "Comer See", mapLink = null, distanceKm = 999))
        val updated = checkNotNull(repository.observeTour(id).first())
        assertEquals("Comer See", updated.destination)
        assertNull(updated.mapLink)
        assertEquals(999, updated.distanceKm)
        assertEquals(created, updated.createdAt)
        assertEquals(now, updated.updatedAt)
        assertEquals(stored.uuid, updated.uuid)

        repository.delete(id)
        assertNull(repository.observeTour(id).first())
        assertEquals(emptyList<Tour>(), repository.observeTours().first())
    }

    @Test
    fun deletingTourAlsoRemovesItsLocalWorkingCopy() = runTest {
        val id = repository.save(tour(start = "2026-05-01"))
        db.formDraftDao().put(FormDraftEntity("TOUR", id, "raw draft", 1))
        repository.delete(id)
        assertNull(db.formDraftDao().get("TOUR", id))
    }

    @Test
    fun newTourWithoutVehicleIdUsesCurrentVehicle() = runTest {
        val id = repository.save(tour(start = "2026-05-01").copy(vehicleId = 0))
        assertEquals(vehicleId, repository.observeTour(id).first()?.vehicleId)
    }

    @Test
    fun onlyOneRunningTourPerVehicleAndCompletedTourReleasesSlot() = runTest {
        val running = tour(start = "2026-05-01").copy(endDate = null)
        val id = repository.save(running)

        try {
            repository.save(tour(start = "2026-06-01").copy(endDate = null))
            throw AssertionError("Expected duplicate running tour to be rejected")
        } catch (expected: RunningTourAlreadyExistsException) {
            assertEquals(vehicleId, expected.vehicleId)
        }

        val stored = checkNotNull(repository.observeTour(id).first())
        repository.save(stored.copy(destination = "Weiter unterwegs"))
        repository.save(stored.copy(endDate = LocalDate.parse("2026-05-10")))
        val nextId = repository.save(tour(start = "2026-06-01").copy(endDate = null))
        assertNull(repository.observeTour(nextId).first()?.endDate)
    }

    @Test
    fun movingRunningTourToVehicleWithRunningTourIsRejected() = runTest {
        val otherVehicleId = db.vehicleDao().insert(VehicleEntity(uuid = "vehicle-2", createdAtMillis = 0, updatedAtMillis = 0))
        val movingId = repository.save(tour(start = "2026-05-01").copy(endDate = null))
        repository.save(tour(start = "2026-06-01").copy(vehicleId = otherVehicleId, endDate = null))

        try {
            repository.save(checkNotNull(repository.observeTour(movingId).first()).copy(vehicleId = otherVehicleId))
            throw AssertionError("Expected moving running tour to be rejected")
        } catch (expected: RunningTourAlreadyExistsException) {
            assertEquals(otherVehicleId, expected.vehicleId)
        }
        assertEquals(vehicleId, repository.observeTour(movingId).first()?.vehicleId)
    }

    @Test
    fun savingAnExistingTourNeverGuessesTheVehicleFromTheSentinelZero() = runTest {
        val otherVehicleId = db.vehicleDao().insert(VehicleEntity(uuid = "vehicle-2", createdAtMillis = 0, updatedAtMillis = 0))
        db.vehicleDao().setCurrentVehicleId(otherVehicleId)
        val id = repository.save(tour(start = "2026-05-01").copy(endDate = null))
        val stored = checkNotNull(repository.observeTour(id).first())

        try {
            repository.save(stored.copy(vehicleId = 0))
            throw AssertionError("Expected the sentinel vehicle id to be rejected for an existing tour")
        } catch (_: android.database.SQLException) {
            // erwartet: kein Fahrzeug mit id 0, statt einer stillen Umverteilung auf das aktuelle Fahrzeug
        }
        assertEquals(vehicleId, repository.observeTour(id).first()?.vehicleId)
    }

    @Test
    fun addingAVehicleAndFinishingARunningTourNeverMovesSiblingTours() = runTest {
        val first = repository.save(tour(start = "2025-05-01", destination = "Alt 1"))
        val second = repository.save(tour(start = "2025-07-01", destination = "Alt 2"))
        val running = repository.save(tour(start = "2026-06-01", destination = "Laufend").copy(endDate = null))

        // Entspricht dem gemeldeten Ablauf: ein neues Fahrzeug kommt dazu, während eine Tour des
        // bisherigen Fahrzeugs noch läuft, danach wird genau diese eine Tour beendet.
        val otherVehicleId = db.vehicleDao().insert(VehicleEntity(uuid = "vehicle-audi", createdAtMillis = 0, updatedAtMillis = 0))
        val runningTour = checkNotNull(repository.observeTour(running).first())
        repository.save(runningTour.copy(endDate = LocalDate.parse("2026-06-05")))

        assertEquals(vehicleId, repository.observeTour(first).first()?.vehicleId)
        assertEquals(vehicleId, repository.observeTour(second).first()?.vehicleId)
        assertEquals(vehicleId, repository.observeTour(running).first()?.vehicleId)
        assertEquals(3, repository.allTours().count { it.vehicleId == vehicleId })
        assertEquals(0, db.query("SELECT COUNT(*) FROM tours WHERE vehicle_id = $otherVehicleId", null).use { it.moveToFirst(); it.getInt(0) })
    }

    @Test
    fun restoreRejectsSecondRunningTour() = runTest {
        repository.save(tour(start = "2026-05-01").copy(endDate = null))
        val deletedId = repository.save(tour(start = "2026-06-01").copy(endDate = LocalDate.parse("2026-06-02")))
        val deleted = checkNotNull(repository.observeTour(deletedId).first())
        repository.delete(deletedId)

        try {
            repository.restore(deleted.copy(endDate = null))
            throw AssertionError("Expected restoring duplicate running tour to be rejected")
        } catch (expected: RunningTourAlreadyExistsException) {
            assertEquals(vehicleId, expected.vehicleId)
        }
        assertNull(repository.observeTour(deletedId).first())
    }

    @Test
    fun zeroVehicleIdIsResolvedBeforeRunningTourConflictCheck() = runTest {
        repository.save(tour(start = "2026-05-01").copy(endDate = null))

        try {
            repository.save(tour(start = "2026-06-01").copy(vehicleId = 0, endDate = null))
            throw AssertionError("Expected current vehicle's running tour to conflict")
        } catch (expected: RunningTourAlreadyExistsException) {
            assertEquals(vehicleId, expected.vehicleId)
        }
    }

    @Test
    fun keepsGivenUuidAndGeneratesDistinctOnes() = runTest {
        val given = repository.save(tour(start = "2026-05-01", destination = "A").copy(uuid = "fixed-uuid"))
        val first = repository.save(tour(start = "2026-05-02", destination = "B"))
        val second = repository.save(tour(start = "2026-05-03", destination = "C"))

        assertEquals("fixed-uuid", repository.observeTour(given).first()?.uuid)
        assertNotEquals(repository.observeTour(first).first()?.uuid, repository.observeTour(second).first()?.uuid)
    }

    @Test
    fun restoreBringsBackDeletedTourUnchanged() = runTest {
        val id = repository.save(tour(start = "2026-05-01", destination = "Gardasee"))
        val stored = checkNotNull(repository.observeTour(id).first())
        repository.delete(id)

        now = Instant.parse("2026-03-01T08:00:00Z")
        repository.restore(stored)

        assertEquals(stored, repository.observeTour(id).first())
    }

    @Test
    fun costsKeepOrderAndAreReplacedOnUpdate() = runTest {
        val costs = listOf(Money(145_050, NOK), Money(12_000, ISK), eur(2_000))
        val id = repository.save(tour(start = "2026-05-01", costs = costs))
        val stored = checkNotNull(repository.observeTour(id).first())
        assertEquals(costs, stored.costs)
        assertEquals(costs, repository.allTours().single().costs)

        repository.save(stored.copy(costs = listOf(eur(500))))
        assertEquals(listOf(eur(500)), repository.observeTour(id).first()?.costs)

        repository.save(stored.copy(costs = emptyList()))
        assertEquals(emptyList<Money>(), repository.observeTour(id).first()?.costs)
        assertEquals(0, costRows())
    }

    @Test
    fun manualCountriesKeepBothSetsAndAreReplacedOnUpdate() = runTest {
        val id = repository.save(tour(start = "2026-05-01").copy(manualCountriesAdded = setOf("CH"), manualCountriesRemoved = setOf("DE", "AT")))
        val stored = checkNotNull(repository.observeTour(id).first())
        assertEquals(setOf("CH"), stored.manualCountriesAdded)
        assertEquals(setOf("DE", "AT"), stored.manualCountriesRemoved)
        assertEquals(setOf("CH"), repository.allTours().single().manualCountriesAdded)

        repository.save(stored.copy(manualCountriesAdded = emptySet(), manualCountriesRemoved = setOf("DE")))
        val updated = checkNotNull(repository.observeTour(id).first())
        assertEquals(emptySet<String>(), updated.manualCountriesAdded)
        assertEquals(setOf("DE"), updated.manualCountriesRemoved)
    }

    @Test
    fun deletingTourRemovesItsManualCountries() = runTest {
        val id = repository.save(tour(start = "2026-05-01").copy(manualCountriesAdded = setOf("CH")))
        repository.delete(id)
        assertEquals(0, db.query("SELECT COUNT(*) FROM tour_countries", null).use { it.moveToFirst(); it.getInt(0) })
    }

    @Test
    fun deletingTourRemovesItsCosts() = runTest {
        val id = repository.save(tour(start = "2026-05-01", costs = listOf(eur(100), Money(200, NOK))))
        repository.save(tour(start = "2026-06-01", costs = listOf(eur(300))))
        repository.delete(id)
        assertEquals(1, costRows())
    }

    @Test
    fun deletingTourAlsoDeletesAttachmentsOfItsStations() = runTest {
        val tourId = repository.save(tour(start = "2026-05-01"))
        val stationId = stations.save(station(date = "2026-05-01").copy(tourId = tourId))
        db.attachmentDao().insert(
            AttachmentEntity(
                uuid = "att-1",
                ownerType = AttachmentOwnerType.STATION.name,
                ownerId = stationId,
                fileName = "att-1.jpg",
                mimeType = "image/jpeg",
                sizeBytes = 100,
                createdAtMillis = 0,
                updatedAtMillis = 0,
            ),
        )

        repository.delete(tourId)

        // Die Station selbst verschwindet über den Fremdschlüssel (CASCADE); ihr Anhang hat keinen und
        // wird von RoomTourRepository.delete eigens vorher entfernt.
        assertEquals(emptyList<Station>(), stations.allStations())
        assertEquals(0, db.attachmentDao().getAll().size)
    }

    @Test
    fun lastUsedCurrencyComesFromMostRecentlyChangedTour() = runTest {
        assertNull(repository.lastUsedCurrency())

        val first = repository.save(tour(start = "2026-05-01", costs = listOf(eur(100), Money(200, NOK))))
        assertEquals(NOK, repository.lastUsedCurrency())

        now = Instant.parse("2026-01-02T10:00:00Z")
        repository.save(tour(start = "2025-01-01", costs = listOf(Money(5_000, ISK))))
        assertEquals(ISK, repository.lastUsedCurrency())

        now = Instant.parse("2026-01-03T10:00:00Z")
        repository.save(checkNotNull(repository.observeTour(first).first()).copy(destination = "Neu"))
        assertEquals(NOK, repository.lastUsedCurrency())

        // Touren ohne Kosten zählen nicht.
        now = Instant.parse("2026-01-04T10:00:00Z")
        repository.save(tour(start = "2026-07-01", costs = emptyList()))
        assertEquals(NOK, repository.lastUsedCurrency())
    }

    private fun costRows(): Int = db.query("SELECT COUNT(*) FROM tour_costs", null).use { it.moveToFirst(); it.getInt(0) }

    @Test
    fun listIsNewestFirstAndExportOldestFirst() = runTest {
        repository.save(tour(start = "2025-08-01", destination = "B"))
        repository.save(tour(start = "2026-03-01", destination = "C"))
        repository.save(tour(start = "2024-06-01", destination = "A"))

        assertEquals(listOf("C", "B", "A"), repository.observeTours().first().map { it.destination })
        assertEquals(listOf("A", "B", "C"), repository.allTours().map { it.destination })
    }

    @Test
    fun totalsAndYearTotalsCanBeFilteredByVehicle() = runTest {
        val otherVehicleId = db.vehicleDao().insert(VehicleEntity(uuid = "vehicle-2", createdAtMillis = 0, updatedAtMillis = 0))
        repository.save(tour(start = "2025-07-01", km = 300, days = 3, nights = 2, costs = listOf(eur(10_050))))
        repository.save(
            tour(start = "2026-04-10", km = 150, days = 2, nights = 1, costs = listOf(eur(2_599))).copy(vehicleId = otherVehicleId),
        )

        assertEquals(TourTotals(1, 300, 3, 2, listOf(eur(10_050))), repository.observeTotals(vehicleId).first())
        assertEquals(TourTotals(1, 150, 2, 1, listOf(eur(2_599))), repository.observeTotals(otherVehicleId).first())
        assertEquals(TourTotals(2, 450, 5, 3, listOf(eur(12_649))), repository.observeTotals(null).first())

        assertEquals(
            listOf(YearTotals(2025, TourTotals(1, 300, 3, 2, listOf(eur(10_050))))),
            repository.observeYearTotals(vehicleId).first(),
        )
        assertEquals(
            listOf(YearTotals(2026, TourTotals(1, 150, 2, 1, listOf(eur(2_599))))),
            repository.observeYearTotals(otherVehicleId).first(),
        )
    }

    @Test
    fun totalsAreZeroWithoutTours() = runTest {
        assertEquals(TourTotals(0, 0, 0, 0, emptyList()), repository.observeTotals().first())
        assertEquals(emptyList<YearTotals>(), repository.observeYearTotals().first())
    }

    @Test
    fun aggregatesTotalsAndYearsDescending() = runTest {
        repository.save(tour(start = "2025-07-01", km = 300, days = 3, nights = 2, costs = listOf(eur(10_050), Money(30_000, NOK))))
        repository.save(tour(start = "2025-12-30", km = 200, days = 4, nights = 3, costs = listOf(eur(5_000))))
        repository.save(tour(start = "2026-04-10", km = 150, days = 2, nights = 1, costs = listOf(Money(1_500, NOK), eur(2_599))))
        repository.save(tour(start = "2023-01-01", km = 50, days = 1, nights = 0, costs = emptyList()))

        assertEquals(TourTotals(4, 700, 10, 6, listOf(eur(17_649), Money(31_500, NOK))), repository.observeTotals().first())
        assertEquals(
            listOf(
                YearTotals(2026, TourTotals(1, 150, 2, 1, listOf(eur(2_599), Money(1_500, NOK)))),
                YearTotals(2025, TourTotals(2, 500, 7, 5, listOf(eur(15_050), Money(30_000, NOK)))),
                YearTotals(2023, TourTotals(1, 50, 1, 0, emptyList())),
            ),
            repository.observeYearTotals().first(),
        )
    }

    @Test
    fun totalsKeepTheDemoTourApartFromRealTours() = runTest {
        val demoVehicleId = db.vehicleDao().insert(
            VehicleEntity(uuid = "demo-vehicle", createdAtMillis = 0, updatedAtMillis = 0, isDemo = true),
        )
        repository.save(tour(start = "2026-05-01", km = 100, costs = listOf(eur(1_000))))
        repository.save(tour(start = "2026-06-01", km = 500, costs = listOf(eur(7_000))).copy(vehicleId = demoVehicleId, isDemo = true))
        stations.save(station(date = "2026-05-02", costs = listOf(StationCost(CostCategory.SUPPLY, eur(500)))))
        stations.save(
            station(date = "2026-06-02", costs = listOf(StationCost(CostCategory.SUPPLY, eur(900)))).copy(vehicleId = demoVehicleId),
        )

        val real = repository.observeTotals(null).first()
        assertEquals(1, real.tours)
        assertEquals(100, real.distanceKm)
        assertEquals(listOf(eur(1_500)), real.costs)
        assertEquals(listOf(2026), repository.observeYearTotals(null).first().map { it.year })
        assertEquals(listOf(eur(1_500)), repository.observeYearTotals(null).first().single().totals.costs)

        val demo = repository.observeTotals(null, demo = true).first()
        assertEquals(1, demo.tours)
        assertEquals(500, demo.distanceKm)
        assertEquals(listOf(eur(7_900)), demo.costs)
        assertEquals(listOf(eur(7_900)), repository.observeYearTotals(null, demo = true).first().single().totals.costs)
    }

    @Test
    fun totalsIncludeManualStationCostsOfStationsWithoutATour() = runTest {
        repository.save(tour(start = "2026-05-01", costs = listOf(eur(1_000))))
        stations.save(station(date = "2026-05-02", costs = listOf(StationCost(CostCategory.SUPPLY, eur(500)))))

        assertEquals(listOf(eur(1_500)), repository.observeTotals(vehicleId).first().costs)
    }

    @Test
    fun totalsIncludeTheDerivedElectricityCostOfAStation() = runTest {
        val billed = station(date = "2026-05-02").copy(
            electricityBilling = ElectricityBilling.FLAT_PER_STAY,
            electricityCurrency = EUR,
            electricityFlatAmount = eur(400),
        )
        stations.save(billed)

        assertEquals(listOf(eur(400)), repository.observeTotals(vehicleId).first().costs)
    }

    @Test
    fun totalsOnlyCountStationsOfTheSelectedVehicle() = runTest {
        val otherVehicleId = db.vehicleDao().insert(VehicleEntity(uuid = "vehicle-2", createdAtMillis = 0, updatedAtMillis = 0))
        stations.save(station(date = "2026-05-02", costs = listOf(StationCost(CostCategory.SUPPLY, eur(500)))).copy(vehicleId = otherVehicleId))

        assertEquals(emptyList<Money>(), repository.observeTotals(vehicleId).first().costs)
        assertEquals(listOf(eur(500)), repository.observeTotals(otherVehicleId).first().costs)
        assertEquals(listOf(eur(500)), repository.observeTotals(null).first().costs)
    }

    @Test
    fun yearTotalsGroupStationCostsByTheStationsOwnDate() = runTest {
        repository.save(tour(start = "2025-12-30", costs = listOf(eur(1_000))))
        stations.save(station(date = "2026-01-02", costs = listOf(StationCost(CostCategory.SUPPLY, eur(500)))))

        val years = repository.observeYearTotals(vehicleId).first().associate { it.year to it.totals.costs }
        assertEquals(listOf(eur(1_000)), years[2025])
        assertEquals(listOf(eur(500)), years[2026])
    }

    @Test
    fun demoTourIdsReturnsOnlyToursMarkedAsDemo() = runTest {
        val real = repository.save(tour(start = "2026-05-01", destination = "Gardasee"))
        val demo = repository.save(tour(start = "2026-06-01", destination = "Alpen").copy(isDemo = true))

        assertEquals(listOf(demo), repository.demoTourIds())
        assertFalse(checkNotNull(repository.observeTour(real).first()).isDemo)
        assertTrue(checkNotNull(repository.observeTour(demo).first()).isDemo)
    }

    private fun station(date: String, costs: List<StationCost> = emptyList()) = Station(
        vehicleId = vehicleId,
        type = StationType.SUPPLY,
        date = LocalDate.parse(date),
        costs = costs,
        createdAt = Instant.EPOCH,
        updatedAt = Instant.EPOCH,
    )

    private fun tour(
        start: String,
        destination: String = "Ziel",
        km: Int = 100,
        days: Int = 2,
        nights: Int = 1,
        costs: List<Money> = listOf(eur(1_000)),
    ): Tour {
        val startDate = LocalDate.parse(start)
        return Tour(
            vehicleId = vehicleId,
            startDate = startDate,
            endDate = startDate.plusDays(days - 1L),
            destination = destination,
            tourType = TourType.VACATION,
            travelDays = days,
            overnightStays = nights,
            distanceKm = km,
            costs = costs,
            notes = "Notiz, mit \"Zeichen\"",
            mapLink = "https://maps.app.goo.gl/xyz",
            createdAt = Instant.EPOCH,
            updatedAt = Instant.EPOCH,
        )
    }
}

private val NOK: Currency = Currency.getInstance("NOK")
private val ISK: Currency = Currency.getInstance("ISK")

private fun eur(minor: Long) = Money(minor, EUR)
