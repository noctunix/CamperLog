package app.restvolt.camperlog.ui.checklists

import app.restvolt.camperlog.domain.ChecklistRepository
import app.restvolt.camperlog.domain.ChecklistTemplate
import app.restvolt.camperlog.domain.ChecklistTemplateRepository
import app.restvolt.camperlog.domain.startChecklist

/**
 * Startet [template] als neue Checkliste für [vehicleId] (und optional [tourId]) und merkt sie als
 * zuletzt verwendete Vorlage des Shortcuts. Eine noch nicht gespeicherte Vorlage (id 0, z. B. aus den
 * Vorschlägen) wird dafür zuerst über [templates] angelegt.
 *
 * @param template die zu startende Vorlage
 * @param vehicleId Fahrzeug der Checkliste
 * @param tourId Tour der Checkliste oder `null` ohne Tourbezug
 * @param templates Vorlagen-Repository, in dem eine neue Vorlage angelegt wird
 * @param checklists Repository, in dem die Checkliste angelegt wird
 * @param shortcutSettings hält die zuletzt verwendete Vorlage fest
 * @return id der neuen Checkliste
 * @throws android.database.SQLException wenn Vorlage oder Checkliste nicht gespeichert werden können
 */
suspend fun startChecklistFromTemplate(
    template: ChecklistTemplate,
    vehicleId: Long,
    tourId: Long?,
    templates: ChecklistTemplateRepository,
    checklists: ChecklistRepository,
    shortcutSettings: ChecklistShortcutSettings,
): Long {
    val selected = if (template.id == 0L) template.copy(id = templates.save(template)) else template
    val checklistId = checklists.save(startChecklist(selected, vehicleId, tourId))
    shortcutSettings.recordStarted(selected.id)
    return checklistId
}
