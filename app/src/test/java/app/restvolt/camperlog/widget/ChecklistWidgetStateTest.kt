package app.restvolt.camperlog.widget

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.restvolt.camperlog.domain.Checklist
import app.restvolt.camperlog.domain.ChecklistItem
import app.restvolt.camperlog.domain.ChecklistTemplate
import app.restvolt.camperlog.domain.Tour
import app.restvolt.camperlog.domain.TourType
import app.restvolt.camperlog.domain.Vehicle
import app.restvolt.camperlog.ui.FakeChecklistRepository
import app.restvolt.camperlog.ui.FakeChecklistTemplateRepository
import app.restvolt.camperlog.ui.FakeTourRepository
import app.restvolt.camperlog.ui.FakeVehicleRepository
import app.restvolt.camperlog.ui.checklists.ChecklistShortcutPreferences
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
class ChecklistWidgetStateTest {

    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val zone = ZoneId.of("UTC")
    private val today = LocalDate.of(2026, 10, 5)
    private val now = Instant.parse("2026-10-05T10:00:00Z")
    private val vehicle = defaultVehicle(1, "Hannes")

    private fun template(id: Long, name: String, pinned: Boolean = false) =
        ChecklistTemplate(id = id, name = name, items = listOf("Gas zu", "Dach zu"), pinned = pinned, createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH)

    private val abfahrt = template(1, "Abfahrt", pinned = true)
    private val ankunft = template(2, "Ankunft")

    private fun checklist(
        id: Long,
        title: String = "Abfahrt",
        vehicleId: Long = 1,
        tourId: Long? = null,
        checked: List<Boolean> = listOf(false, false),
        updatedAt: Instant = now,
    ) = Checklist(
        id = id,
        vehicleId = vehicleId,
        tourId = tourId,
        title = title,
        items = checked.mapIndexed { index, done -> ChecklistItem("Punkt $index", done) },
        createdAt = Instant.EPOCH,
        updatedAt = updatedAt,
    )

    private fun state(
        vehicle: Vehicle = this.vehicle,
        templates: List<ChecklistTemplate> = listOf(abfahrt, ankunft),
        preferences: ChecklistShortcutPreferences = ChecklistShortcutPreferences(),
        scoped: List<Checklist> = emptyList(),
    ) = checklistWidgetState(vehicle, templates, preferences, scoped, today, zone)

    private fun start(template: ChecklistTemplate = abfahrt, vehicleId: Long = 1) =
        ChecklistWidgetState.Start(template.id, template.name, vehicleId)

    @Test
    fun withoutAnyTemplateTheWidgetAsksForOne() {
        assertEquals(ChecklistWidgetState.NoTemplate, state(templates = emptyList()))
    }

    @Test
    fun anUnpinnedTemplateThatWasNeverUsedIsNoTarget() {
        assertEquals(ChecklistWidgetState.NoTemplate, state(templates = listOf(ankunft)))
    }

    @Test
    fun theDemoVehicleNeverShowsChecklists() {
        val demo = vehicle.copy(isDemo = true)

        assertEquals(ChecklistWidgetState.DemoVehicle, state(vehicle = demo, scoped = listOf(checklist(10))))
        assertEquals(ChecklistWidgetState.DemoVehicle, state(vehicle = demo, templates = emptyList()))
    }

    @Test
    fun anOpenChecklistOfTheTargetTemplateIsShown() {
        assertEquals(ChecklistWidgetState.Shown(checklist(10)), state(scoped = listOf(checklist(10))))
    }

    @Test
    fun withoutAnOpenChecklistTheTemplateCanBeStarted() {
        assertEquals(start(), state())
    }

    @Test
    fun theFixedTemplateWinsOverTheLastUsedAndThePinnedOne() {
        val result = state(preferences = ChecklistShortcutPreferences(fixedTemplateId = 2, lastUsedTemplateId = 1))

        assertEquals(start(ankunft), result)
    }

    @Test
    fun aChecklistOfAnotherTemplateDoesNotCount() {
        assertEquals(start(), state(scoped = listOf(checklist(10, title = "Ankunft"))))
    }

    @Test
    fun aChecklistOfAnotherVehicleIsIgnored() {
        assertEquals(start(), state(scoped = listOf(checklist(10, vehicleId = 2))))
    }

    @Test
    fun theOpenChecklistWinsOverAnEarlierCompletedOne() {
        val done = checklist(9, checked = listOf(true, true))

        assertEquals(ChecklistWidgetState.Shown(checklist(10)), state(scoped = listOf(done, checklist(10))))
    }

    @Test
    fun aChecklistCompletedTodayStaysVisibleAsDone() {
        val done = checklist(10, checked = listOf(true, true), updatedAt = Instant.parse("2026-10-05T01:00:00Z"))

        assertEquals(ChecklistWidgetState.Shown(done), state(scoped = listOf(done)))
    }

    @Test
    fun aChecklistCompletedBeforeTodayFallsBackToTheStartState() {
        val done = checklist(10, checked = listOf(true, true), updatedAt = Instant.parse("2026-10-04T23:00:00Z"))

        assertEquals(start(), state(scoped = listOf(done)))
    }

    @Test
    fun theDayChangeFollowsTheDeviceZone() {
        val done = checklist(10, checked = listOf(true), updatedAt = Instant.parse("2026-10-04T23:30:00Z"))

        val berlin = checklistWidgetState(vehicle, listOf(abfahrt), ChecklistShortcutPreferences(), listOf(done), today, ZoneId.of("Europe/Berlin"))

        assertEquals(ChecklistWidgetState.Shown(done), berlin)
    }

    @Test
    fun failureHintsAreCarriedByStartAndShownOnly() {
        assertEquals(start().copy(failed = true), start().withFailure(true))
        assertEquals(ChecklistWidgetState.Shown(checklist(1), failed = true), ChecklistWidgetState.Shown(checklist(1)).withFailure(true))
        assertEquals(ChecklistWidgetState.NoTemplate, ChecklistWidgetState.NoTemplate.withFailure(true))
    }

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

    private val feedbackStore get() = ChecklistWidgetFeedbackStore(context.getSharedPreferences("checklist-state-test", Context.MODE_PRIVATE))

    private suspend fun load(
        checklists: FakeChecklistRepository,
        tours: FakeTourRepository = FakeTourRepository(),
        settings: ChecklistShortcutSettings = ChecklistShortcutSettings(context),
    ) = loadChecklistWidgetState(
        FakeVehicleRepository(listOf(vehicle), currentVehicleId = 1),
        tours,
        FakeChecklistTemplateRepository(listOf(abfahrt)),
        checklists,
        settings,
        feedbackStore,
        now,
        zone,
    )

    @Test
    fun loadingTheStateNeverWritesAnything() = runTest {
        val checklists = FakeChecklistRepository()
        val settings = ChecklistShortcutSettings(context)

        val result = load(checklists, settings = settings)

        assertEquals(start(), result)
        assertEquals(emptyList<Checklist>(), checklists.checklists)
        assertEquals(null, settings.values.value.lastUsedTemplateId)
    }

    @Test
    fun theChecklistOfTheRunningTourIsShownAndOneWithoutTourIsIgnored() = runTest {
        val checklists = FakeChecklistRepository(listOf(checklist(10, tourId = null), checklist(11, tourId = 5)))

        val result = load(checklists, FakeTourRepository(listOf(tour(5, vehicleId = 1, running = true))))

        assertEquals(11L, (result as ChecklistWidgetState.Shown).checklist.id)
    }

    @Test
    fun withoutARunningTourTheChecklistOfAnOldTourIsIgnored() = runTest {
        val checklists = FakeChecklistRepository(listOf(checklist(11, tourId = 5)))

        val result = load(checklists, FakeTourRepository(listOf(tour(5, vehicleId = 1, running = false))))

        assertEquals(start(), result)
    }

    @Test
    fun aRecentFailureIsPassedOnToTheState() = runTest {
        feedbackStore.markFailed(now.minusSeconds(60))

        assertEquals(start().copy(failed = true), load(FakeChecklistRepository()))
    }

    @Test
    fun observingEmitsAgainWhenAnItemIsTickedElsewhere() = runTest {
        val checklists = FakeChecklistRepository(listOf(checklist(10)))
        val flow = observeChecklistWidgetState(
            FakeVehicleRepository(listOf(vehicle), currentVehicleId = 1),
            FakeTourRepository(),
            FakeChecklistTemplateRepository(listOf(abfahrt)),
            checklists,
            ChecklistShortcutSettings(context),
            { now },
            { zone },
        )

        val before = flow.first()
        checklists.setItemChecked(10, 0, "Punkt 0", true)
        val after = flow.first()

        assertEquals(false, (before as ChecklistWidgetState.Shown).checklist.items[0].checked)
        assertEquals(true, (after as ChecklistWidgetState.Shown).checklist.items[0].checked)
    }
}
