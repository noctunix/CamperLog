package app.restvolt.camperlog.ui.checklists

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.restvolt.camperlog.domain.ChecklistItem
import app.restvolt.camperlog.domain.ChecklistTemplate
import app.restvolt.camperlog.ui.FakeChecklistRepository
import app.restvolt.camperlog.ui.FakeChecklistTemplateRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ChecklistStartTest {

    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    private fun template(id: Long, name: String, items: List<String> = listOf("Gas zu")) =
        ChecklistTemplate(id = id, name = name, items = items, createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH)

    @Test
    fun startsAChecklistAndRemembersItsTemplateAsLastUsed() = runTest {
        val checklists = FakeChecklistRepository()
        val settings = ChecklistShortcutSettings(context)

        val id = startChecklistFromTemplate(
            template(4, "Abfahrt"), vehicleId = 1, tourId = 9, FakeChecklistTemplateRepository(listOf(template(4, "Abfahrt"))), checklists, settings,
        )

        val started = checklists.checklists.single()
        assertEquals(id, started.id)
        assertEquals("Abfahrt", started.title)
        assertEquals(listOf(ChecklistItem("Gas zu")), started.items)
        assertEquals(1L, started.vehicleId)
        assertEquals(9L, started.tourId)
        assertEquals(4L, settings.values.value.lastUsedTemplateId)
    }

    @Test
    fun savesAnUnsavedSuggestedTemplateFirstAndRemembersItsNewId() = runTest {
        val templates = FakeChecklistTemplateRepository()
        val checklists = FakeChecklistRepository()
        val settings = ChecklistShortcutSettings(context)

        startChecklistFromTemplate(template(0, "Einwintern"), vehicleId = 1, tourId = null, templates, checklists, settings)

        val saved = templates.templates.single()
        assertEquals("Einwintern", saved.name)
        assertEquals(saved.id, settings.values.value.lastUsedTemplateId)
        assertEquals(null, checklists.checklists.single().tourId)
    }

    @Test
    fun theMostRecentStartWinsAsLastUsed() = runTest {
        val templates = FakeChecklistTemplateRepository(listOf(template(1, "A"), template(2, "B")))
        val settings = ChecklistShortcutSettings(context)

        startChecklistFromTemplate(template(1, "A"), 1, null, templates, FakeChecklistRepository(), settings)
        startChecklistFromTemplate(template(2, "B"), 1, null, templates, FakeChecklistRepository(), settings)

        assertEquals(2L, settings.values.value.lastUsedTemplateId)
    }
}
