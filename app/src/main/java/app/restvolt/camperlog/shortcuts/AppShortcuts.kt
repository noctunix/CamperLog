package app.restvolt.camperlog.shortcuts

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import app.restvolt.camperlog.MainActivity
import app.restvolt.camperlog.R
import app.restvolt.camperlog.domain.ChecklistTemplateRepository
import app.restvolt.camperlog.domain.TourRepository
import app.restvolt.camperlog.domain.VehicleRepository
import app.restvolt.camperlog.domain.resolveShortcutTemplate
import app.restvolt.camperlog.domain.runningTourOf
import app.restvolt.camperlog.ui.checklists.ChecklistShortcutSettings
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/** Intent-Extra, das beim Start direkt eine neue Tour anlegt (Launcher-Shortcut). */
const val EXTRA_OPEN_NEW_TOUR = "app.restvolt.camperlog.EXTRA_OPEN_NEW_TOUR"

/** Intent-Extra, das beim Start die Typauswahl für einen neuen Stopp öffnet (Launcher-Shortcut). */
const val EXTRA_OPEN_NEW_STOP = "app.restvolt.camperlog.EXTRA_OPEN_NEW_STOP"

/** Intent-Extra, das beim Start direkt das "Wo bin ich?"-Sheet öffnet (Launcher-Shortcut Panne/Unfall). */
const val EXTRA_OPEN_BREAKDOWN = "app.restvolt.camperlog.EXTRA_OPEN_BREAKDOWN"

/** Intent-Extra, das beim Start das Bordbuch öffnet (Widget). */
const val EXTRA_OPEN_LOGBOOK = "app.restvolt.camperlog.EXTRA_OPEN_LOGBOOK"

/** Intent-Extra mit der Tour-id, deren Detailseite beim Start geöffnet werden soll (dynamischer Shortcut). */
const val EXTRA_OPEN_TOUR_ID = "app.restvolt.camperlog.EXTRA_OPEN_TOUR_ID"

/** Intent-Extra mit der Tour-id (Long), für die beim Start direkt ein neuer Tagebucheintrag angelegt wird (Widget). */
const val EXTRA_NEW_DIARY_ENTRY_TOUR_ID = "app.restvolt.camperlog.EXTRA_NEW_DIARY_ENTRY_TOUR_ID"

/** Intent-Extra mit der Tour-id (Long), für die die Trackaufzeichnung nach dem Öffnen der Tourdetailseite gestartet wird (Widget). */
const val EXTRA_START_TRACKING_TOUR_ID = "app.restvolt.camperlog.EXTRA_START_TRACKING_TOUR_ID"

/** Intent-Extra mit der Vorlagen-id (Long), die der dynamische Checklisten-Shortcut als Checkliste startet. */
const val EXTRA_START_CHECKLIST_TEMPLATE_ID = "app.restvolt.camperlog.EXTRA_START_CHECKLIST_TEMPLATE_ID"

/** Intent-Extra mit der Checklisten-id (Long), die beim Start geöffnet werden soll (Widget). */
const val EXTRA_OPEN_CHECKLIST_ID = "app.restvolt.camperlog.EXTRA_OPEN_CHECKLIST_ID"

/** Intent-Extra, das beim Start die Checklisten-Vorlagen öffnet (Widget). */
const val EXTRA_OPEN_CHECKLIST_TEMPLATES = "app.restvolt.camperlog.EXTRA_OPEN_CHECKLIST_TEMPLATES"

private const val SHORTCUT_ID_RUNNING_TOUR = "running_tour"
private const val SHORTCUT_ID_CHECKLIST = "start_checklist"

/**
 * Hält den dynamischen Launcher-Shortcut "Laufende Tour öffnen" mit der id der nicht beendeten Tour
 * des aktuellen Fahrzeugs synchron; läuft keine Tour, wird der Shortcut entfernt.
 */
suspend fun syncRunningTourShortcut(context: Context, vehicles: VehicleRepository, tours: TourRepository) {
    combine(vehicles.observeCurrentVehicle(), tours.observeTours()) { vehicle, allTours ->
        allTours.runningTourOf(vehicle.id)?.id
    }.distinctUntilChanged().collectLatest { runningTourId ->
        if (runningTourId == null) {
            ShortcutManagerCompat.removeDynamicShortcuts(context, listOf(SHORTCUT_ID_RUNNING_TOUR))
            return@collectLatest
        }
        val intent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            putExtra(EXTRA_OPEN_TOUR_ID, runningTourId)
        }
        val shortcut = ShortcutInfoCompat.Builder(context, SHORTCUT_ID_RUNNING_TOUR)
            .setShortLabel(context.getString(R.string.shortcut_running_tour_short))
            .setLongLabel(context.getString(R.string.shortcut_running_tour_long))
            .setIcon(IconCompat.createWithResource(context, R.drawable.ic_play_arrow))
            .setIntent(intent)
            .build()
        ShortcutManagerCompat.pushDynamicShortcut(context, shortcut)
    }
}

/**
 * Hält den dynamischen Launcher-Shortcut "Checkliste" mit der Zielvorlage von [resolveShortcutTemplate]
 * synchron; gibt es keine Zielvorlage, wird der Shortcut entfernt.
 */
suspend fun syncChecklistShortcut(context: Context, templates: ChecklistTemplateRepository, settings: ChecklistShortcutSettings) {
    combine(templates.observeAll(), settings.values) { templateList, preferences ->
        resolveShortcutTemplate(templateList, preferences.fixedTemplateId, preferences.lastUsedTemplateId)
    }.distinctUntilChanged().collectLatest { template ->
        if (template == null) {
            ShortcutManagerCompat.removeDynamicShortcuts(context, listOf(SHORTCUT_ID_CHECKLIST))
            return@collectLatest
        }
        val intent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            putExtra(EXTRA_START_CHECKLIST_TEMPLATE_ID, template.id)
        }
        val shortcut = ShortcutInfoCompat.Builder(context, SHORTCUT_ID_CHECKLIST)
            .setShortLabel(context.getString(R.string.shortcut_checklist_short))
            .setLongLabel(context.getString(R.string.shortcut_checklist_long, template.name))
            .setIcon(IconCompat.createWithResource(context, R.drawable.ic_checklist))
            .setIntent(intent)
            .build()
        ShortcutManagerCompat.pushDynamicShortcut(context, shortcut)
    }
}
