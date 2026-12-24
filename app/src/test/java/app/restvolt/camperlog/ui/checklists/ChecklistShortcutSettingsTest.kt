package app.restvolt.camperlog.ui.checklists

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ChecklistShortcutSettingsTest {

    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun defaultsToLastUsedModeWithoutAnyRememberedTemplate() {
        val values = ChecklistShortcutSettings(context).values.value

        assertNull(values.fixedTemplateId)
        assertNull(values.lastUsedTemplateId)
    }

    @Test
    fun persistsLastUsedAndFixedTemplateAcrossInstances() {
        val settings = ChecklistShortcutSettings(context)

        settings.recordStarted(7)
        settings.setFixedTemplate(3)

        val reloaded = ChecklistShortcutSettings(context).values.value
        assertEquals(7L, reloaded.lastUsedTemplateId)
        assertEquals(3L, reloaded.fixedTemplateId)
    }

    @Test
    fun valuesFlowUpdatesImmediately() {
        val settings = ChecklistShortcutSettings(context)

        settings.recordStarted(2)
        settings.setFixedTemplate(5)

        assertEquals(ChecklistShortcutPreferences(fixedTemplateId = 5, lastUsedTemplateId = 2), settings.values.value)
    }

    @Test
    fun clearingTheFixedTemplateReturnsToLastUsedMode() {
        val settings = ChecklistShortcutSettings(context)
        settings.setFixedTemplate(5)

        settings.setFixedTemplate(null)

        assertNull(settings.values.value.fixedTemplateId)
        assertNull(ChecklistShortcutSettings(context).values.value.fixedTemplateId)
    }
}
