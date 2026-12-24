package app.restvolt.camperlog.ui.checklists

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Welche Vorlage der Checklisten-Shortcut startet: [fixedTemplateId] oder, falls `null`, die zuletzt
 * gestartete [lastUsedTemplateId].
 */
data class ChecklistShortcutPreferences(val fixedTemplateId: Long? = null, val lastUsedTemplateId: Long? = null)

/** Merkt die zuletzt gestartete Checklisten-Vorlage und die im Shortcut fest gewählte. */
class ChecklistShortcutSettings(context: Context) {
    private val preferences = context.getSharedPreferences("checklist_shortcut", Context.MODE_PRIVATE)

    private val state = MutableStateFlow(read())

    /** Aktueller Stand; Änderungen über [recordStarted] und [setFixedTemplate] werden sofort sichtbar. */
    val values: StateFlow<ChecklistShortcutPreferences> = state.asStateFlow()

    /** Merkt [templateId] als zuletzt gestartete Vorlage. */
    fun recordStarted(templateId: Long) {
        preferences.edit { putLong(KEY_LAST_USED, templateId) }
        state.value = state.value.copy(lastUsedTemplateId = templateId)
    }

    /** Wählt [templateId] als feste Vorlage des Shortcuts; `null` stellt "zuletzt verwendete Vorlage" ein. */
    fun setFixedTemplate(templateId: Long?) {
        preferences.edit {
            if (templateId == null) remove(KEY_FIXED) else putLong(KEY_FIXED, templateId)
        }
        state.value = state.value.copy(fixedTemplateId = templateId)
    }

    private fun read() = ChecklistShortcutPreferences(
        fixedTemplateId = preferences.getLong(KEY_FIXED, NONE).takeIf { it != NONE },
        lastUsedTemplateId = preferences.getLong(KEY_LAST_USED, NONE).takeIf { it != NONE },
    )

    private companion object {
        const val KEY_FIXED = "fixed_template_id"
        const val KEY_LAST_USED = "last_used_template_id"
        const val NONE = -1L
    }
}
