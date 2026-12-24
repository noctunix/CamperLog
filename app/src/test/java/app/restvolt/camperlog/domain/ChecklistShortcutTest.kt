package app.restvolt.camperlog.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class ChecklistShortcutTest {

    private fun template(id: Long, name: String, pinned: Boolean = false) =
        ChecklistTemplate(id = id, name = name, pinned = pinned, createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH)

    private val templates = listOf(template(1, "Abfahrt", pinned = true), template(2, "Ankunft"), template(3, "Einwintern", pinned = true))

    @Test
    fun aFixedTemplateWinsOverLastUsedAndPinned() {
        assertEquals("Ankunft", resolveShortcutTemplate(templates, fixedTemplateId = 2, lastUsedTemplateId = 3)?.name)
    }

    @Test
    fun withoutAFixedTemplateTheLastUsedOneIsTaken() {
        assertEquals("Einwintern", resolveShortcutTemplate(templates, fixedTemplateId = null, lastUsedTemplateId = 3)?.name)
    }

    @Test
    fun aDeletedFixedTemplateFallsBackToLastUsed() {
        assertEquals("Einwintern", resolveShortcutTemplate(templates, fixedTemplateId = 99, lastUsedTemplateId = 3)?.name)
    }

    @Test
    fun aDeletedLastUsedTemplateFallsBackToTheFirstPinnedOne() {
        assertEquals("Abfahrt", resolveShortcutTemplate(templates, fixedTemplateId = null, lastUsedTemplateId = 99)?.name)
        assertEquals("Abfahrt", resolveShortcutTemplate(templates, fixedTemplateId = 98, lastUsedTemplateId = 99)?.name)
    }

    @Test
    fun withoutAnyMatchingOrPinnedTemplateThereIsNoTarget() {
        assertNull(resolveShortcutTemplate(listOf(template(2, "Ankunft")), fixedTemplateId = null, lastUsedTemplateId = null))
        assertNull(resolveShortcutTemplate(emptyList(), fixedTemplateId = 1, lastUsedTemplateId = 2))
    }

    private fun checklist(id: Long, title: String, vararg checked: Boolean) = Checklist(
        id = id,
        vehicleId = 1,
        title = title,
        items = checked.map { ChecklistItem("Punkt", it) },
        createdAt = Instant.EPOCH,
        updatedAt = Instant.EPOCH,
    )

    @Test
    fun findsTheFirstIncompleteChecklistWithTheTemplateName() {
        val list = listOf(checklist(1, "Abfahrt", true), checklist(2, "Ankunft", false), checklist(3, "Abfahrt", false), checklist(4, "Abfahrt", false))

        assertEquals(3L, list.findOpenChecklist("Abfahrt")?.id)
    }

    @Test
    fun findsNoOpenChecklistWhenAllAreCompleteOrNamedDifferently() {
        val list = listOf(checklist(1, "Abfahrt", true, true), checklist(2, "Ankunft", false))

        assertNull(list.findOpenChecklist("Abfahrt"))
        assertNull(emptyList<Checklist>().findOpenChecklist("Abfahrt"))
    }
}
