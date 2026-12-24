package app.restvolt.camperlog.ui.checklists

import app.restvolt.camperlog.domain.ChecklistRepository
import app.restvolt.camperlog.domain.ChecklistTemplateRepository
import app.restvolt.camperlog.domain.TourRepository
import app.restvolt.camperlog.domain.VehicleRepository
import app.restvolt.camperlog.domain.isComplete
import app.restvolt.camperlog.domain.runningTourOf
import kotlinx.coroutines.flow.first

/** Eine vom Shortcut geöffnete Checkliste mit ihrem Fahrzeug und, falls vorhanden, ihrer Tour. */
data class ShortcutChecklist(val checklistId: Long, val vehicleId: Long, val tourId: Long?)

/**
 * Liefert die Checkliste, die der Shortcut für [templateId] öffnen soll: für das aktuelle Fahrzeug im
 * Umfeld seiner laufenden Tour (sonst ohne Tour) eine bereits begonnene mit dem Namen der Vorlage, sonst
 * eine neu gestartete. So legt ein doppeltes Tippen keine zweite Checkliste an.
 *
 * @param templateId id der Vorlage aus dem Shortcut
 * @param vehicles liefert das aktuelle Fahrzeug
 * @param tours liefert dessen laufende Tour
 * @param templates liefert die Vorlage
 * @param checklists enthält die vorhandenen und nimmt die neue Checkliste auf
 * @param shortcutSettings hält fest, dass die Vorlage zuletzt verwendet wurde
 * @return die zu öffnende Checkliste, oder `null`, wenn es die Vorlage nicht mehr gibt
 * @throws android.database.SQLException wenn die neue Checkliste nicht gespeichert werden kann
 */
suspend fun openOrStartShortcutChecklist(
    templateId: Long,
    vehicles: VehicleRepository,
    tours: TourRepository,
    templates: ChecklistTemplateRepository,
    checklists: ChecklistRepository,
    shortcutSettings: ChecklistShortcutSettings,
): ShortcutChecklist? {
    val template = templates.allTemplates().firstOrNull { it.id == templateId } ?: return null
    val vehicleId = vehicles.observeCurrentVehicle().first().id
    val tourId = tours.observeTours().first().runningTourOf(vehicleId)?.id
    val scope = if (tourId != null) checklists.observeForTour(tourId) else checklists.observeForVehicleWithoutTour(vehicleId)
    val existing = scope.first().firstOrNull { it.title == template.name && !it.isComplete }
    val checklistId = existing?.id ?: startChecklistFromTemplate(template, vehicleId, tourId, templates, checklists, shortcutSettings)
    return ShortcutChecklist(checklistId, vehicleId, tourId)
}
