package app.restvolt.camperlog.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.updateAll
import app.restvolt.camperlog.CamperLogApp
import app.restvolt.camperlog.domain.ChecklistRepository
import app.restvolt.camperlog.domain.ChecklistTemplateRepository
import app.restvolt.camperlog.domain.DiagnosticsLogRepository
import app.restvolt.camperlog.domain.TourRepository
import app.restvolt.camperlog.domain.VehicleRepository
import app.restvolt.camperlog.domain.findOpenChecklist
import app.restvolt.camperlog.ui.checklists.ChecklistShortcutSettings
import app.restvolt.camperlog.ui.checklists.currentChecklistScope
import app.restvolt.camperlog.ui.checklists.observeInScope
import app.restvolt.camperlog.ui.checklists.startChecklistFromTemplate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import java.time.Instant

/**
 * Hakt Punkte ab und startet Checklisten aus dem Widget; Fehler landen im Diagnoseprotokoll und als
 * Hinweis im Widget, statt die Aktion abstürzen zu lassen.
 */
internal class ChecklistWidgetActions(
    private val vehicles: VehicleRepository,
    private val tours: TourRepository,
    private val templates: ChecklistTemplateRepository,
    private val checklists: ChecklistRepository,
    private val shortcutSettings: ChecklistShortcutSettings,
    private val feedbackStore: ChecklistWidgetFeedbackStore,
    private val diagnosticsLog: DiagnosticsLogRepository,
    private val now: () -> Instant = Instant::now,
) {

    /**
     * Setzt den Haken eines Punkts. Hat sich die Liste inzwischen geändert, bleibt sie unberührt und das Widget
     * zeigt beim Neuzeichnen den neuen Stand.
     *
     * @param checklistId die Checkliste
     * @param position Index des Punkts
     * @param text Text, den der Punkt noch haben muss
     * @param checked der neue Haken
     * @return `false`, wenn das Speichern fehlgeschlagen ist
     */
    suspend fun setChecked(checklistId: Long, position: Int, text: String, checked: Boolean): Boolean =
        attempt { checklists.setItemChecked(checklistId, position, text, checked) }

    /**
     * Startet die Checkliste der Vorlage [templateId] für [vehicleId], sofern dort keine begonnene existiert,
     * also auch nach einem doppelten Tipp nur einmal. Ist das aktuelle Fahrzeug ein anderes als beim Zeichnen,
     * oder gibt es die Vorlage nicht mehr, geschieht nichts.
     *
     * @param templateId die Vorlage
     * @param vehicleId das Fahrzeug, für das das Widget gezeichnet war
     * @return `false`, wenn das Starten fehlgeschlagen ist
     */
    suspend fun start(templateId: Long, vehicleId: Long): Boolean = attempt {
        val template = templates.allTemplates().firstOrNull { it.id == templateId } ?: return@attempt
        val scope = currentChecklistScope(vehicles, tours)
        if (scope.vehicleId != vehicleId) return@attempt
        if (checklists.observeInScope(scope).first().findOpenChecklist(template.name) != null) return@attempt
        startChecklistFromTemplate(template, scope.vehicleId, scope.tourId, templates, checklists, shortcutSettings)
    }

    private suspend fun attempt(action: suspend () -> Unit): Boolean = try {
        action()
        feedbackStore.clear()
        true
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        diagnosticsLog.appendWidgetFailure(error)
        feedbackStore.markFailed(now())
        false
    }
}

internal val ChecklistIdKey = ActionParameters.Key<Long>("checklistId")
internal val ItemPositionKey = ActionParameters.Key<Int>("itemPosition")
internal val ItemTextKey = ActionParameters.Key<String>("itemText")
internal val ItemCheckedKey = ActionParameters.Key<Boolean>("itemChecked")
internal val TemplateIdKey = ActionParameters.Key<Long>("templateId")

/** Aktion des Hakens eines Punkts im Checklisten-Widget. */
class ToggleChecklistItemCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val checklistId = parameters[ChecklistIdKey] ?: return
        val position = parameters[ItemPositionKey] ?: return
        val text = parameters[ItemTextKey] ?: return
        val checked = parameters[ItemCheckedKey] ?: return
        runChecklistWidgetAction(context) { it.setChecked(checklistId, position, text, checked) }
    }
}

/** Aktion des Knopfes "Starten" im Checklisten-Widget. */
class StartChecklistCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val templateId = parameters[TemplateIdKey] ?: return
        val vehicleId = parameters[VehicleIdKey] ?: return
        runChecklistWidgetAction(context) { it.start(templateId, vehicleId) }
    }
}

private suspend fun runChecklistWidgetAction(context: Context, action: suspend (ChecklistWidgetActions) -> Boolean) {
    val app = context.applicationContext as CamperLogApp
    val succeeded = action(
        ChecklistWidgetActions(
            app.vehicles, app.repository, app.checklistTemplates, app.checklists, app.checklistShortcutSettings,
            ChecklistWidgetFeedbackStore.of(context), app.diagnosticsLog,
        ),
    )
    try {
        ChecklistWidget().updateAll(context)
        if (!succeeded) scheduleWidgetRefresh(context, LOG_ROW_FEEDBACK_WINDOW)
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        app.diagnosticsLog.appendWidgetFailure(error)
    }
}
