package app.restvolt.camperlog.widget

import app.restvolt.camperlog.domain.Checklist
import app.restvolt.camperlog.domain.ChecklistRepository
import app.restvolt.camperlog.domain.ChecklistTemplate
import app.restvolt.camperlog.domain.ChecklistTemplateRepository
import app.restvolt.camperlog.domain.Vehicle
import app.restvolt.camperlog.domain.VehicleRepository
import app.restvolt.camperlog.domain.TourRepository
import app.restvolt.camperlog.domain.findOpenChecklist
import app.restvolt.camperlog.domain.isComplete
import app.restvolt.camperlog.domain.resolveShortcutTemplate
import app.restvolt.camperlog.ui.checklists.ChecklistShortcutPreferences
import app.restvolt.camperlog.ui.checklists.ChecklistShortcutSettings
import app.restvolt.camperlog.ui.checklists.observeChecklistScope
import app.restvolt.camperlog.ui.checklists.observeInScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Inhalt des Checklisten-Widgets. */
internal sealed interface ChecklistWidgetState {

    /** Es gibt keine Vorlage, die der Checklisten-Shortcut starten könnte. */
    data object NoTemplate : ChecklistWidgetState

    /** Das aktuelle Fahrzeug ist das Demo-Fahrzeug, für das das Widget nichts zeigt. */
    data object DemoVehicle : ChecklistWidgetState

    /** Der Inhalt konnte nicht gelesen werden. */
    data object LoadFailed : ChecklistWidgetState

    /**
     * Für die Vorlage [templateName] ist für [vehicleId] noch keine Checkliste begonnen; [failed] zeigt, dass
     * das Starten gerade fehlgeschlagen ist.
     */
    data class Start(val templateId: Long, val templateName: String, val vehicleId: Long, val failed: Boolean = false) : ChecklistWidgetState

    /**
     * Die gezeigte [checklist], offen oder heute erledigt; [failed] zeigt, dass das Speichern eines Hakens gerade
     * fehlgeschlagen ist.
     */
    data class Shown(val checklist: Checklist, val failed: Boolean = false) : ChecklistWidgetState
}

/**
 * Ergänzt einen laufenden Fehler: [Start][ChecklistWidgetState.Start] und [Shown][ChecklistWidgetState.Shown]
 * tragen ihn mit, die übrigen Zustände bleiben unverändert.
 *
 * @param failed ob zuletzt eine Aktion des Widgets fehlgeschlagen ist
 * @return der Zustand mit gesetztem Fehlerhinweis
 */
internal fun ChecklistWidgetState.withFailure(failed: Boolean): ChecklistWidgetState = when (this) {
    is ChecklistWidgetState.Start -> copy(failed = failed)
    is ChecklistWidgetState.Shown -> copy(failed = failed)
    else -> this
}

/**
 * Berechnet den Widget-Inhalt für das aktuelle Fahrzeug. Die Zielvorlage ist die des Checklisten-Shortcuts.
 * Gezeigt wird die begonnene Checkliste dieser Vorlage, sonst eine heute erledigte; gibt es keine, steht der
 * Startzustand. Das Demo-Fahrzeug zeigt nie Checklisten.
 *
 * @param vehicle das aktuelle Fahrzeug
 * @param templates alle Vorlagen in Anzeigereihenfolge
 * @param preferences feste und zuletzt gestartete Vorlage des Shortcuts
 * @param scoped die Checklisten im Umfang des Shortcuts (laufende Tour oder ohne Tour), neueste zuerst
 * @param today das heutige Datum
 * @param zone die Zeitzone des Geräts für den Tageswechsel
 * @return der Zustand zum Rendern
 */
internal fun checklistWidgetState(
    vehicle: Vehicle,
    templates: List<ChecklistTemplate>,
    preferences: ChecklistShortcutPreferences,
    scoped: List<Checklist>,
    today: LocalDate,
    zone: ZoneId,
): ChecklistWidgetState {
    if (vehicle.isDemo) return ChecklistWidgetState.DemoVehicle
    val template = resolveShortcutTemplate(templates, preferences.fixedTemplateId, preferences.lastUsedTemplateId)
        ?: return ChecklistWidgetState.NoTemplate
    val ofVehicle = scoped.filter { it.vehicleId == vehicle.id }
    val shown = ofVehicle.findOpenChecklist(template.name)
        ?: ofVehicle.firstOrNull { it.title == template.name && it.isComplete && it.updatedAt.atZone(zone).toLocalDate() == today }
    return if (shown != null) ChecklistWidgetState.Shown(shown) else ChecklistWidgetState.Start(template.id, template.name, vehicle.id)
}

/**
 * Beobachtet den Widget-Inhalt: ein neuer Wert entsteht bei jeder Änderung an Fahrzeug, Touren, Checklisten,
 * Vorlagen oder Shortcut-Einstellung, die ihn betrifft, auch durch die App.
 *
 * @param vehicles liefert das aktuelle Fahrzeug
 * @param tours liefert dessen laufende Tour
 * @param templates liefert die Vorlagen
 * @param checklists liefert die Checklisten
 * @param shortcutSettings liefert die Wahl der Shortcut-Vorlage
 * @param now der aktuelle Zeitpunkt
 * @param zone die Zeitzone des Geräts
 * @return der jeweils aktuelle Zustand
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun observeChecklistWidgetState(
    vehicles: VehicleRepository,
    tours: TourRepository,
    templates: ChecklistTemplateRepository,
    checklists: ChecklistRepository,
    shortcutSettings: ChecklistShortcutSettings,
    now: () -> Instant,
    zone: () -> ZoneId,
): Flow<ChecklistWidgetState> = combine(
    vehicles.observeCurrentVehicle(),
    observeChecklistScope(vehicles, tours).flatMapLatest { checklists.observeInScope(it) },
    templates.observeAll(),
    shortcutSettings.values,
) { vehicle, scoped, templateList, preferences ->
    val zoneId = zone()
    checklistWidgetState(vehicle, templateList, preferences, scoped, now().atZone(zoneId).toLocalDate(), zoneId)
}.distinctUntilChanged()

/**
 * Liest den Widget-Inhalt einmalig.
 *
 * @param vehicles liefert das aktuelle Fahrzeug
 * @param tours liefert dessen laufende Tour
 * @param templates liefert die Vorlagen
 * @param checklists liefert die Checklisten
 * @param shortcutSettings liefert die Wahl der Shortcut-Vorlage
 * @param feedbackStore sagt, ob eine Aktion zuletzt fehlgeschlagen ist
 * @param now der aktuelle Zeitpunkt
 * @param zone die Zeitzone des Geräts
 * @return der Zustand zum Rendern; reines Lesen, es wird nichts angelegt
 */
internal suspend fun loadChecklistWidgetState(
    vehicles: VehicleRepository,
    tours: TourRepository,
    templates: ChecklistTemplateRepository,
    checklists: ChecklistRepository,
    shortcutSettings: ChecklistShortcutSettings,
    feedbackStore: ChecklistWidgetFeedbackStore,
    now: Instant,
    zone: ZoneId,
): ChecklistWidgetState =
    observeChecklistWidgetState(vehicles, tours, templates, checklists, shortcutSettings, { now }, { zone }).first()
        .withFailure(feedbackStore.hasActiveFailure(now, zone))
