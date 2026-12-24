package app.restvolt.camperlog.ui.checklists

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.restvolt.camperlog.domain.Checklist
import app.restvolt.camperlog.domain.ChecklistItem
import app.restvolt.camperlog.domain.ChecklistTemplate
import app.restvolt.camperlog.domain.Tour
import app.restvolt.camperlog.domain.TourType
import app.restvolt.camperlog.ui.FakeChecklistRepository
import app.restvolt.camperlog.ui.FakeChecklistTemplateRepository
import app.restvolt.camperlog.ui.FakeTourRepository
import app.restvolt.camperlog.ui.FakeVehicleRepository
import app.restvolt.camperlog.ui.defaultVehicle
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ChecklistShortcutLaunchTest {

    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    private val abfahrt = ChecklistTemplate(id = 1, name = "Abfahrt", items = listOf("Gas zu", "Dach zu"), createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH)
    private val vehicles = FakeVehicleRepository(listOf(defaultVehicle(id = 1, name = "Hannes"), defaultVehicle(id = 2, name = "Audi")), currentVehicleId = 1)

    private fun tour(id: Long, vehicleId: Long, running: Boolean) = Tour(
        id = id,
        vehicleId = vehicleId,
        startDate = LocalDate.of(2026, 7, 1),
        endDate = if (running) null else LocalDate.of(2026, 7, 3),
        destination = "Ziel",
        tourType = TourType.WEEKEND,
        travelDays = 0,
        overnightStays = 0,
        distanceKm = 0,
        costs = emptyList(),
        notes = "",
        mapLink = null,
        createdAt = Instant.EPOCH,
        updatedAt = Instant.EPOCH,
    )

    private fun checklist(id: Long, tourId: Long?, vehicleId: Long = 1, title: String = "Abfahrt", checked: Boolean = false) = Checklist(
        id = id,
        vehicleId = vehicleId,
        tourId = tourId,
        title = title,
        items = listOf(ChecklistItem("Gas zu", checked)),
        createdAt = Instant.EPOCH,
        updatedAt = Instant.EPOCH,
    )

    private suspend fun launch(
        tours: FakeTourRepository,
        checklists: FakeChecklistRepository,
        settings: ChecklistShortcutSettings = ChecklistShortcutSettings(context),
        templates: FakeChecklistTemplateRepository = FakeChecklistTemplateRepository(listOf(abfahrt)),
        templateId: Long = 1,
    ) = openOrStartShortcutChecklist(templateId, vehicles, tours, templates, checklists, settings)

    @Test
    fun startsAChecklistOnTheRunningTourOfTheCurrentVehicleAndCountsAsLastUsed() = runTest {
        val checklists = FakeChecklistRepository()
        val settings = ChecklistShortcutSettings(context)

        val target = launch(FakeTourRepository(listOf(tour(5, vehicleId = 1, running = true), tour(6, vehicleId = 2, running = true))), checklists, settings)

        val started = checklists.checklists.single()
        assertEquals(ShortcutChecklist(started.id, vehicleId = 1, tourId = 5), target)
        assertEquals(5L, started.tourId)
        assertEquals(listOf("Gas zu", "Dach zu"), started.items.map { it.text })
        assertEquals(1L, settings.values.value.lastUsedTemplateId)
    }

    @Test
    fun startsAChecklistWithoutTourWhenNoTourIsRunning() = runTest {
        val checklists = FakeChecklistRepository()

        val target = launch(FakeTourRepository(listOf(tour(5, vehicleId = 1, running = false), tour(6, vehicleId = 2, running = true))), checklists)

        assertNull(target?.tourId)
        assertEquals(1L, target?.vehicleId)
        assertNull(checklists.checklists.single().tourId)
    }

    @Test
    fun opensTheIncompleteChecklistOfTheRunningTourInsteadOfCreatingADuplicate() = runTest {
        val checklists = FakeChecklistRepository(listOf(checklist(10, tourId = 5)))
        val tours = FakeTourRepository(listOf(tour(5, vehicleId = 1, running = true)))

        val first = launch(tours, checklists)
        val second = launch(tours, checklists)

        assertEquals(10L, first?.checklistId)
        assertEquals(10L, second?.checklistId)
        assertEquals(1, checklists.checklists.size)
    }

    @Test
    fun opensTheIncompleteChecklistWithoutTourInsteadOfCreatingADuplicate() = runTest {
        val checklists = FakeChecklistRepository(listOf(checklist(11, tourId = null)))

        val target = launch(FakeTourRepository(), checklists)

        assertEquals(ShortcutChecklist(11, vehicleId = 1, tourId = null), target)
        assertEquals(1, checklists.checklists.size)
    }

    @Test
    fun aSecondTapRightAfterTheFirstDoesNotCreateASecondChecklist() = runTest {
        val checklists = FakeChecklistRepository()
        val tours = FakeTourRepository()

        val first = launch(tours, checklists)
        val second = launch(tours, checklists)

        assertEquals(first?.checklistId, second?.checklistId)
        assertEquals(1, checklists.checklists.size)
    }

    @Test
    fun aCompletedOrOtherwiseNamedOrOtherScopeChecklistDoesNotCount() = runTest {
        val checklists = FakeChecklistRepository(
            listOf(
                checklist(10, tourId = 5, checked = true),
                checklist(11, tourId = 5, title = "Ankunft"),
                checklist(12, tourId = null),
                checklist(13, tourId = null, vehicleId = 2),
            ),
        )

        val target = launch(FakeTourRepository(listOf(tour(5, vehicleId = 1, running = true))), checklists)

        assertEquals(5, checklists.checklists.size)
        assertEquals(5L, target?.tourId)
        assertEquals(true, target?.checklistId !in listOf(10L, 11L, 12L, 13L))
    }

    @Test
    fun aMissingTemplateOpensNothingAndStartsNothing() = runTest {
        val checklists = FakeChecklistRepository()

        val target = launch(FakeTourRepository(), checklists, templateId = 99)

        assertNull(target)
        assertEquals(emptyList<Checklist>(), checklists.checklists)
    }

    @Test
    fun theScopeIsTheRunningTourOfTheCurrentVehicleOrNoTour() = runTest {
        val running = FakeTourRepository(listOf(tour(5, vehicleId = 1, running = true), tour(6, vehicleId = 2, running = true)))
        val finished = FakeTourRepository(listOf(tour(5, vehicleId = 1, running = false)))

        assertEquals(ChecklistScope(vehicleId = 1, tourId = 5), currentChecklistScope(vehicles, running))
        assertEquals(ChecklistScope(vehicleId = 1, tourId = null), currentChecklistScope(vehicles, finished))
    }

    @Test
    fun lookingUpTheChecklistInAScopeNeverWrites() = runTest {
        val checklists = FakeChecklistRepository(listOf(checklist(10, tourId = 5), checklist(11, tourId = null)))

        val inTour = checklists.observeInScope(ChecklistScope(1, 5)).first()
        val withoutTour = checklists.observeInScope(ChecklistScope(1, null)).first()

        assertEquals(listOf(10L), inTour.map { it.id })
        assertEquals(listOf(11L), withoutTour.map { it.id })
        assertEquals(2, checklists.checklists.size)
    }
}
