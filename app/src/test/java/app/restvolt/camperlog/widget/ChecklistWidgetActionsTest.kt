package app.restvolt.camperlog.widget

import android.content.Context
import android.database.sqlite.SQLiteException
import androidx.test.core.app.ApplicationProvider
import app.restvolt.camperlog.domain.Checklist
import app.restvolt.camperlog.domain.ChecklistItem
import app.restvolt.camperlog.domain.ChecklistRepository
import app.restvolt.camperlog.domain.ChecklistTemplate
import app.restvolt.camperlog.domain.DiagnosticsLogSource
import app.restvolt.camperlog.domain.Tour
import app.restvolt.camperlog.domain.TourType
import app.restvolt.camperlog.ui.FakeChecklistRepository
import app.restvolt.camperlog.ui.FakeChecklistTemplateRepository
import app.restvolt.camperlog.ui.FakeDiagnosticsLogRepository
import app.restvolt.camperlog.ui.FakeTourRepository
import app.restvolt.camperlog.ui.FakeVehicleRepository
import app.restvolt.camperlog.ui.checklists.ChecklistShortcutSettings
import app.restvolt.camperlog.ui.defaultVehicle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ChecklistWidgetActionsTest {

    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val now = Instant.parse("2026-10-05T10:00:00Z")
    private val zone = ZoneId.of("UTC")
    private val diagnostics = FakeDiagnosticsLogRepository()
    private val settings by lazy { ChecklistShortcutSettings(context) }
    private val store by lazy { ChecklistWidgetFeedbackStore(context.getSharedPreferences("checklist-actions-test", Context.MODE_PRIVATE)) }
    private val abfahrt = ChecklistTemplate(id = 1, name = "Abfahrt", items = listOf("Gas zu", "Dach zu"), createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH)
    private val vehicles = FakeVehicleRepository(listOf(defaultVehicle(1, "Hannes"), defaultVehicle(2, "Audi")), currentVehicleId = 1)

    private fun checklist(id: Long, title: String = "Abfahrt", tourId: Long? = null) = Checklist(
        id = id,
        vehicleId = 1,
        tourId = tourId,
        title = title,
        items = listOf(ChecklistItem("Gas zu"), ChecklistItem("Dach zu")),
        createdAt = Instant.EPOCH,
        updatedAt = Instant.EPOCH,
    )

    private fun runningTour(id: Long) = Tour(
        id = id,
        vehicleId = 1,
        startDate = LocalDate.of(2026, 7, 1),
        endDate = null,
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

    private fun actions(
        checklists: ChecklistRepository,
        tours: FakeTourRepository = FakeTourRepository(),
        templates: FakeChecklistTemplateRepository = FakeChecklistTemplateRepository(listOf(abfahrt)),
    ) = ChecklistWidgetActions(vehicles, tours, templates, checklists, settings, store, diagnostics) { now }

    private fun failing(checklists: FakeChecklistRepository) = object : ChecklistRepository by checklists {
        override suspend fun setItemChecked(checklistId: Long, position: Int, text: String, checked: Boolean): Boolean =
            throw SQLiteException("disk full")

        override suspend fun save(checklist: Checklist): Long = throw SQLiteException("disk full")
    }

    @Test
    fun ticksOnlyTheTappedItem() = runTest {
        val checklists = FakeChecklistRepository(listOf(checklist(10)))

        val ok = actions(checklists).setChecked(10, 1, "Dach zu", true)

        assertEquals(true, ok)
        assertEquals(listOf(false, true), checklists.checklists.single().items.map { it.checked })
    }

    @Test
    fun anItemEditedMeanwhileIsLeftAloneWithoutAFailure() = runTest {
        val checklists = FakeChecklistRepository(listOf(checklist(10)))

        val ok = actions(checklists).setChecked(10, 1, "Fenster zu", true)

        assertEquals(true, ok)
        assertEquals(listOf(false, false), checklists.checklists.single().items.map { it.checked })
        assertEquals(false, store.hasActiveFailure(now, zone))
    }

    @Test
    fun aFailingTickIsLoggedAndMarkedInsteadOfThrowing() = runTest {
        val ok = actions(failing(FakeChecklistRepository(listOf(checklist(10))))).setChecked(10, 0, "Gas zu", true)

        assertEquals(false, ok)
        assertEquals(DiagnosticsLogSource.WIDGET, diagnostics.observeAll().first().single().source)
        assertEquals(true, store.hasActiveFailure(now, zone))
    }

    @Test
    fun aSuccessfulActionClearsAnEarlierFailure() = runTest {
        store.markFailed(now)

        actions(FakeChecklistRepository(listOf(checklist(10)))).setChecked(10, 0, "Gas zu", true)

        assertEquals(false, store.hasActiveFailure(now, zone))
    }

    @Test
    fun startingCreatesTheChecklistOnTheRunningTourAndRecordsTheTemplateAsLastUsed() = runTest {
        val checklists = FakeChecklistRepository()

        val ok = actions(checklists, FakeTourRepository(listOf(runningTour(5)))).start(templateId = 1, vehicleId = 1)

        assertEquals(true, ok)
        assertEquals(5L, checklists.checklists.single().tourId)
        assertEquals(listOf("Gas zu", "Dach zu"), checklists.checklists.single().items.map { it.text })
        assertEquals(1L, settings.values.value.lastUsedTemplateId)
    }

    @Test
    fun startingTwiceDoesNotCreateASecondChecklist() = runTest {
        val checklists = FakeChecklistRepository()

        actions(checklists).start(1, 1)
        actions(checklists).start(1, 1)

        assertEquals(1, checklists.checklists.size)
    }

    @Test
    fun startingForAnotherVehicleThanDrawnDoesNothing() = runTest {
        val checklists = FakeChecklistRepository()

        val ok = actions(checklists).start(templateId = 1, vehicleId = 2)

        assertEquals(true, ok)
        assertEquals(emptyList<Checklist>(), checklists.checklists)
    }

    @Test
    fun startingAMissingTemplateDoesNothing() = runTest {
        val checklists = FakeChecklistRepository()

        actions(checklists).start(templateId = 99, vehicleId = 1)

        assertEquals(emptyList<Checklist>(), checklists.checklists)
    }

    @Test
    fun aFailingStartIsLoggedAndMarkedInsteadOfThrowing() = runTest {
        val ok = actions(failing(FakeChecklistRepository())).start(1, 1)

        assertEquals(false, ok)
        assertEquals(DiagnosticsLogSource.WIDGET, diagnostics.observeAll().first().single().source)
        assertEquals(true, store.hasActiveFailure(now, zone))
    }
}
