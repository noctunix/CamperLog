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
}
