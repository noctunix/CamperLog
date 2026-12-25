package app.restvolt.camperlog.ui.checklists

import app.restvolt.camperlog.domain.Checklist
import app.restvolt.camperlog.domain.ChecklistRepository
import app.restvolt.camperlog.domain.ChecklistTemplateRepository
import app.restvolt.camperlog.domain.Tour
import app.restvolt.camperlog.domain.TourRepository
import app.restvolt.camperlog.domain.VehicleRepository
import app.restvolt.camperlog.domain.findOpenChecklist
import app.restvolt.camperlog.domain.runningTourOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first

/** Eine vom Shortcut geöffnete Checkliste mit ihrem Fahrzeug und, falls vorhanden, ihrer Tour. */
data class ShortcutChecklist(val checklistId: Long, val vehicleId: Long, val tourId: Long?)

/** Wo Checklisten des aktuellen Fahrzeugs liegen: im Umfeld seiner laufenden Tour [tourId], sonst ohne Tour. */
data class ChecklistScope(val vehicleId: Long, val tourId: Long?)

/**
 * Der Umfang für [vehicleId]: seine laufende Tour, sonst ohne Tour.
 *
 * @param vehicleId das Fahrzeug, dessen Checklisten gemeint sind
 * @return Fahrzeug und dessen laufende Tour, sofern es eine gibt
 */
fun List<Tour>.checklistScopeOf(vehicleId: Long): ChecklistScope = ChecklistScope(vehicleId, runningTourOf(vehicleId)?.id)

/**
 * Beobachtet den Umfang, in dem Checklisten des aktuellen Fahrzeugs gestartet und gesucht werden.
 *
 * @param vehicles liefert das aktuelle Fahrzeug
 * @param tours liefert dessen laufende Tour
 * @return Fahrzeug und laufende Tour, sofern es eine gibt; nur bei Änderung ein neuer Wert
 */
fun observeChecklistScope(vehicles: VehicleRepository, tours: TourRepository): Flow<ChecklistScope> =
    combine(vehicles.observeCurrentVehicle(), tours.observeTours()) { vehicle, allTours ->
        allTours.checklistScopeOf(vehicle.id)
    }.distinctUntilChanged()

/**
 * Bestimmt einmalig den Umfang aus [observeChecklistScope].
 *
 * @param vehicles liefert das aktuelle Fahrzeug
 * @param tours liefert dessen laufende Tour
 * @return Fahrzeug und laufende Tour, sofern es eine gibt
 */
suspend fun currentChecklistScope(vehicles: VehicleRepository, tours: TourRepository): ChecklistScope =
    observeChecklistScope(vehicles, tours).first()

/**
 * Die Checklisten des [scope], neueste zuerst.
 *
 * @param scope Fahrzeug und optional Tour
 * @return die Checklisten der Tour, sonst die des Fahrzeugs ohne Tourbezug
 */
fun ChecklistRepository.observeInScope(scope: ChecklistScope): Flow<List<Checklist>> =
    if (scope.tourId != null) observeForTour(scope.tourId) else observeForVehicleWithoutTour(scope.vehicleId)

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
    val scope = currentChecklistScope(vehicles, tours)
    val existing = checklists.observeInScope(scope).first().findOpenChecklist(template.name)
    val checklistId = existing?.id ?: startChecklistFromTemplate(template, scope.vehicleId, scope.tourId, templates, checklists, shortcutSettings)
    return ShortcutChecklist(checklistId, scope.vehicleId, scope.tourId)
}
