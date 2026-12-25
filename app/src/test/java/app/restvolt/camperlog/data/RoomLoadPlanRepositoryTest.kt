package app.restvolt.camperlog.data

import android.content.Context
import android.database.SQLException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.restvolt.camperlog.domain.LoadCategory
import app.restvolt.camperlog.domain.LoadCheckWeighing
import app.restvolt.camperlog.domain.LoadItem
import app.restvolt.camperlog.domain.LoadProfile
import app.restvolt.camperlog.domain.LoadProfileItemState
import app.restvolt.camperlog.domain.LoadTankKind
import app.restvolt.camperlog.domain.LoadTankSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RoomLoadPlanRepositoryTest {

    private lateinit var db: CamperLogDatabase
    private lateinit var repository: RoomLoadPlanRepository
    private var now = Instant.parse("2026-01-01T10:00:00Z")
    private var vehicleId = 0L

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), CamperLogDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = RoomLoadPlanRepository(db) { now }
        vehicleId = kotlinx.coroutines.runBlocking {
            db.vehicleDao().insert(VehicleEntity(uuid = "vehicle-1", createdAtMillis = 0, updatedAtMillis = 0))
        }
    }

    @After
    fun tearDown() = db.close()

    private fun item(name: String = "Fahrradträger") = LoadItem(
        vehicleId = vehicleId,
        name = name,
        category = LoadCategory.FIXTURE,
        massGrams = 15_000,
        quantity = 1,
        positionCm = 640,
        inWeighing = true,
        createdAt = Instant.EPOCH,
        updatedAt = Instant.EPOCH,
    )

    private fun weighing(profileId: Long?, weighedOn: LocalDate = LocalDate.of(2026, 6, 1), total: Int = 1865) = LoadCheckWeighing(
        vehicleId = vehicleId,
        profileId = profileId,
        profileName = "Reise",
        weighedOn = weighedOn,
        measuredTotalKg = total,
        forecastTotalKg = 1820.5,
        forecastFrontAxleKg = 900.25,
        note = "Waage Süd",
        createdAt = Instant.EPOCH,
        updatedAt = Instant.EPOCH,
    )

    @Test
    fun saveItemAssignsUuidAndTimestamps() = runTest {
        val id = repository.saveItem(item())

        val stored = repository.observePlan(vehicleId).first().items.single { it.id == id }
        assertEquals(now, stored.createdAt)
        assertEquals(now, stored.updatedAt)
        assertTrue(stored.uuid.isNotBlank())
    }

    @Test
    fun addItemsActivatesOnlyTheNotWeighedItemsInTheGivenProfile() = runTest {
        val profileId = repository.saveProfile(LoadProfile(vehicleId = vehicleId, name = "Reise"))
        val fixture = item("Markise")
        val equipment = item("Grill").copy(inWeighing = false)

        repository.addItems(listOf(fixture, equipment), activateInProfileId = profileId)

        val plan = repository.observePlan(vehicleId).first()
        val equipmentId = plan.items.single { it.name == "Grill" }.id
        assertEquals(2, plan.items.size)
        assertEquals(listOf(LoadProfileItemState(profileId, equipmentId, active = true)), plan.itemStates)
    }

    @Test
    fun addItemsWithoutAProfileActivatesNothing() = runTest {
        repository.addItems(listOf(item("Grill").copy(inWeighing = false)), activateInProfileId = 0)

        val plan = repository.observePlan(vehicleId).first()
        assertEquals(1, plan.items.size)
        assertTrue(plan.itemStates.isEmpty())
    }

    @Test
    fun addItemsStoresNoneWhenOneOfThemFails() = runTest {
        val failing = item("Grill").copy(vehicleId = vehicleId + 1000)

        val result = runCatching { repository.addItems(listOf(item("Markise"), failing), activateInProfileId = 0) }

        assertTrue(result.exceptionOrNull() is SQLException)
        assertTrue(repository.observePlan(vehicleId).first().items.isEmpty())
    }

    @Test
    fun deletingAnItemRemovesItsProfileStates() = runTest {
        val itemId = repository.saveItem(item())
        val profileId = repository.saveProfile(LoadProfile(vehicleId = vehicleId, name = "Reise"))
        repository.setItemActive(profileId, itemId, active = false)

        repository.deleteItem(itemId)

        val plan = repository.observePlan(vehicleId).first()
        assertEquals(emptyList<LoadItem>(), plan.items)
        assertTrue(plan.itemStates.isEmpty())
    }

    @Test
    fun restoreBringsBackADeletedItemWithItsOriginalIdAndUuid() = runTest {
        val id = repository.saveItem(item())
        val stored = repository.observePlan(vehicleId).first().items.single { it.id == id }
        repository.deleteItem(id)

        repository.restoreItem(stored)

        assertEquals(listOf(stored), repository.observePlan(vehicleId).first().items)
    }

    @Test
    fun duplicateProfileCopiesItsStatesAndTankLevels() = runTest {
        val itemId = repository.saveItem(item())
        val profileId = repository.saveProfile(LoadProfile(vehicleId = vehicleId, name = "Original"))
        repository.setItemActive(profileId, itemId, active = false)
        repository.setTankLevel(profileId, LoadTankKind.FRESH_WATER, levelDl = 500)

        val copyId = repository.duplicateProfile(profileId, "Kopie")

        val plan = repository.observePlan(vehicleId).first()
        assertEquals("Kopie", plan.profiles.single { it.id == copyId }.name)
        assertEquals(false, plan.itemStates.single { it.profileId == copyId }.active)
        assertEquals(500, plan.tankLevels.single { it.profileId == copyId }.levelDl)
    }

    @Test
    fun deletingAProfileRemovesItsStatesAndTankLevelsButKeepsItems() = runTest {
        val itemId = repository.saveItem(item())
        val profileId = repository.saveProfile(LoadProfile(vehicleId = vehicleId, name = "Reise"))
        repository.setItemActive(profileId, itemId, active = false)
        repository.setTankLevel(profileId, LoadTankKind.FRESH_WATER, levelDl = 500)

        repository.deleteProfile(profileId)

        val plan = repository.observePlan(vehicleId).first()
        assertEquals(1, plan.items.size)
        assertTrue(plan.itemStates.isEmpty())
        assertTrue(plan.tankLevels.isEmpty())
    }

    @Test
    fun ensureProfileCreatesOneOnlyWhenNoneExists() = runTest {
        val firstId = repository.ensureProfile(vehicleId, "Standard")
        val secondId = repository.ensureProfile(vehicleId, "Standard")

        assertEquals(firstId, secondId)
        assertEquals(1, repository.observePlan(vehicleId).first().profiles.size)
    }

    @Test
    fun saveTankSettingsReplacesExistingSettingsForTheSameKind() = runTest {
        repository.saveTankSettings(LoadTankSettings(vehicleId, LoadTankKind.FRESH_WATER, positionCm = 100, densityGramsPerLitre = 1000))
        repository.saveTankSettings(LoadTankSettings(vehicleId, LoadTankKind.FRESH_WATER, positionCm = 200, densityGramsPerLitre = 1000))

        val settings = repository.observePlan(vehicleId).first().tankSettings
        assertEquals(1, settings.size)
        assertEquals(200, settings.single().positionCm)
    }

    @Test
    fun deletingTheVehicleCascadesToItsLoadPlan() = runTest {
        repository.saveItem(item())
        repository.saveProfile(LoadProfile(vehicleId = vehicleId, name = "Reise"))
        repository.saveTankSettings(LoadTankSettings(vehicleId, LoadTankKind.FRESH_WATER, densityGramsPerLitre = 1000))

        db.vehicleDao().deleteById(vehicleId)

        val plan = repository.observePlan(vehicleId).first()
        assertEquals(emptyList<LoadItem>(), plan.items)
        assertEquals(emptyList<LoadProfile>(), plan.profiles)
        assertTrue(plan.tankSettings.isEmpty())
    }

    @Test
    fun freshPlanHasNoItemsOrProfiles() = runTest {
        val plan = repository.observePlan(vehicleId).first()
        assertTrue(plan.items.isEmpty())
        assertTrue(plan.profiles.isEmpty())
        assertNull(plan.tankSettings.firstOrNull())
    }

    @Test
    fun savingACheckWeighingAssignsUuidAndTimestampsAndKeepsEveryValue() = runTest {
        val profileId = repository.saveProfile(LoadProfile(vehicleId = vehicleId, name = "Reise"))

        val id = repository.saveCheckWeighing(weighing(profileId))

        val stored = repository.observePlan(vehicleId).first().checkWeighings.single()
        assertEquals(id, stored.id)
        assertTrue(stored.uuid.isNotBlank())
        assertEquals(now, stored.createdAt)
        assertEquals(now, stored.updatedAt)
        assertEquals(weighing(profileId).copy(id = id, uuid = stored.uuid, createdAt = now, updatedAt = now), stored)
    }

    @Test
    fun checkWeighingsAreListedNewestFirst() = runTest {
        val profileId = repository.saveProfile(LoadProfile(vehicleId = vehicleId, name = "Reise"))
        repository.saveCheckWeighing(weighing(profileId, LocalDate.of(2026, 5, 1), total = 1))
        repository.saveCheckWeighing(weighing(profileId, LocalDate.of(2026, 7, 1), total = 2))
        repository.saveCheckWeighing(weighing(profileId, LocalDate.of(2026, 6, 1), total = 3))
        repository.saveCheckWeighing(weighing(profileId, LocalDate.of(2026, 6, 1), total = 4))

        val totals = repository.observePlan(vehicleId).first().checkWeighings.map { it.measuredTotalKg }

        assertEquals(listOf(2, 4, 3, 1), totals)
    }

    @Test
    fun updatingACheckWeighingKeepsUuidCreationAndSnapshotButRefreshesTheUpdateTime() = runTest {
        val profileId = repository.saveProfile(LoadProfile(vehicleId = vehicleId, name = "Reise"))
        val id = repository.saveCheckWeighing(weighing(profileId))
        val created = repository.observePlan(vehicleId).first().checkWeighings.single()
        now = Instant.parse("2026-02-01T10:00:00Z")

        repository.saveCheckWeighing(created.copy(measuredTotalKg = 1900, note = "korrigiert"))

        val updated = repository.observePlan(vehicleId).first().checkWeighings.single()
        assertEquals(id, updated.id)
        assertEquals(created.uuid, updated.uuid)
        assertEquals(created.createdAt, updated.createdAt)
        assertEquals(now, updated.updatedAt)
        assertEquals(1900, updated.measuredTotalKg)
        assertEquals(created.forecastTotalKg, updated.forecastTotalKg)
        assertEquals(created.forecastFrontAxleKg, updated.forecastFrontAxleKg)
    }

    @Test
    fun deletingACheckWeighingRemovesOnlyThatOne() = runTest {
        val profileId = repository.saveProfile(LoadProfile(vehicleId = vehicleId, name = "Reise"))
        val first = repository.saveCheckWeighing(weighing(profileId, total = 1))
        repository.saveCheckWeighing(weighing(profileId, total = 2))

        repository.deleteCheckWeighing(first)

        assertEquals(listOf(2), repository.observePlan(vehicleId).first().checkWeighings.map { it.measuredTotalKg })
    }

    @Test
    fun restoreBringsBackADeletedCheckWeighingWithItsOriginalIdAndUuid() = runTest {
        val profileId = repository.saveProfile(LoadProfile(vehicleId = vehicleId, name = "Reise"))
        val id = repository.saveCheckWeighing(weighing(profileId))
        val stored = repository.observePlan(vehicleId).first().checkWeighings.single { it.id == id }
        repository.deleteCheckWeighing(id)

        repository.restoreCheckWeighing(stored)

        assertEquals(listOf(stored), repository.observePlan(vehicleId).first().checkWeighings)
    }

    @Test
    fun restoreAfterTheProfileWasDeletedKeepsTheWeighingWithoutAProfile() = runTest {
        val profileId = repository.saveProfile(LoadProfile(vehicleId = vehicleId, name = "Reise"))
        val id = repository.saveCheckWeighing(weighing(profileId))
        val stored = repository.observePlan(vehicleId).first().checkWeighings.single { it.id == id }
        repository.deleteCheckWeighing(id)
        repository.deleteProfile(profileId)

        repository.restoreCheckWeighing(stored)

        val restored = repository.observePlan(vehicleId).first().checkWeighings.single()
        assertNull(restored.profileId)
        assertEquals("Reise", restored.profileName)
    }

    @Test
    fun deletingTheProfileKeepsItsCheckWeighingsWithoutAProfileAndWithTheirName() = runTest {
        val profileId = repository.saveProfile(LoadProfile(vehicleId = vehicleId, name = "Reise"))
        repository.saveCheckWeighing(weighing(profileId))

        repository.deleteProfile(profileId)

        val stored = repository.observePlan(vehicleId).first().checkWeighings.single()
        assertNull(stored.profileId)
        assertEquals("Reise", stored.profileName)
        assertEquals(1865, stored.measuredTotalKg)
    }

    @Test
    fun deletingTheVehicleCascadesToItsCheckWeighings() = runTest {
        val profileId = repository.saveProfile(LoadProfile(vehicleId = vehicleId, name = "Reise"))
        repository.saveCheckWeighing(weighing(profileId))

        db.vehicleDao().deleteById(vehicleId)

        assertTrue(repository.observePlan(vehicleId).first().checkWeighings.isEmpty())
    }

    @Test
    fun savingACheckWeighingForAnUnknownVehicleFailsWithASqlException() = runTest {
        val result = runCatching { repository.saveCheckWeighing(weighing(profileId = null).copy(vehicleId = vehicleId + 1000)) }

        assertTrue(result.exceptionOrNull() is SQLException)
    }
}
