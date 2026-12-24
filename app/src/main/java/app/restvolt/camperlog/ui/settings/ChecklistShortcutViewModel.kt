package app.restvolt.camperlog.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.restvolt.camperlog.domain.ChecklistTemplate
import app.restvolt.camperlog.domain.ChecklistTemplateRepository
import app.restvolt.camperlog.ui.checklists.ChecklistShortcutSettings
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** [fixedTemplateId] ist `null` bei "zuletzt verwendete Vorlage" und bei einer inzwischen gelöschten festen Vorlage. */
data class ChecklistShortcutUiState(val templates: List<ChecklistTemplate> = emptyList(), val fixedTemplateId: Long? = null)

/** Liefert die Auswahl des Checklisten-Shortcuts in den Einstellungen und speichert sie. */
class ChecklistShortcutViewModel(
    templates: ChecklistTemplateRepository,
    private val settings: ChecklistShortcutSettings,
) : ViewModel() {

    val uiState: StateFlow<ChecklistShortcutUiState> = combine(templates.observeAll(), settings.values) { templateList, preferences ->
        ChecklistShortcutUiState(templateList, preferences.fixedTemplateId?.takeIf { id -> templateList.any { it.id == id } })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ChecklistShortcutUiState())

    /** Wählt [templateId] als feste Vorlage; `null` stellt "zuletzt verwendete Vorlage" ein. */
    fun select(templateId: Long?) {
        settings.setFixedTemplate(templateId)
    }
}
