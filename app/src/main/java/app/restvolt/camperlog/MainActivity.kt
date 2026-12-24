package app.restvolt.camperlog

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import app.restvolt.camperlog.domain.GeoIntentLocation
import app.restvolt.camperlog.domain.parseGeoIntent
import app.restvolt.camperlog.reminders.EXTRA_OPEN_DATA
import app.restvolt.camperlog.reminders.EXTRA_OPEN_DOCUMENT_ID
import app.restvolt.camperlog.reminders.EXTRA_OPEN_VEHICLE_ID
import app.restvolt.camperlog.shortcuts.EXTRA_NEW_DIARY_ENTRY_TOUR_ID
import app.restvolt.camperlog.shortcuts.EXTRA_OPEN_BREAKDOWN
import app.restvolt.camperlog.shortcuts.EXTRA_OPEN_LOGBOOK
import app.restvolt.camperlog.shortcuts.EXTRA_OPEN_NEW_STOP
import app.restvolt.camperlog.shortcuts.EXTRA_OPEN_NEW_TOUR
import app.restvolt.camperlog.shortcuts.EXTRA_OPEN_TOUR_ID
import app.restvolt.camperlog.shortcuts.EXTRA_OPEN_CHECKLIST_ID
import app.restvolt.camperlog.shortcuts.EXTRA_OPEN_CHECKLIST_TEMPLATES
import app.restvolt.camperlog.shortcuts.EXTRA_START_CHECKLIST_TEMPLATE_ID
import app.restvolt.camperlog.shortcuts.EXTRA_START_TRACKING_TOUR_ID
import app.restvolt.camperlog.shortcuts.syncChecklistShortcut
import app.restvolt.camperlog.shortcuts.syncRunningTourShortcut
import app.restvolt.camperlog.tracking.TrackRecordingService
import app.restvolt.camperlog.share.cleanUpExports
import app.restvolt.camperlog.ui.CamperLogNavHost
import app.restvolt.camperlog.ui.settings.HomeLocationSettings
import app.restvolt.camperlog.ui.settings.migrateHomeLocationToHistory
import app.restvolt.camperlog.ui.theme.AccentColor
import app.restvolt.camperlog.ui.theme.CamperLogTheme
import app.restvolt.camperlog.ui.theme.ThemeSettings
import kotlinx.coroutines.launch
import java.time.Instant

/**
 * Einzige Activity; hostet die Compose-Navigation. `launchMode="singleTask"` (siehe Manifest) sorgt
 * dafür, dass ein `geo:`-Link auf eine bereits laufende Instanz trifft ([onNewIntent]) statt den
 * bestehenden Rückstapel zu verdoppeln.
 */
class MainActivity : ComponentActivity() {

    private var pendingGeoIntent by mutableStateOf<GeoIntentLocation?>(null)
    private var pendingVehicleId by mutableStateOf<Long?>(null)
    private var pendingDocumentId by mutableStateOf<Long?>(null)
    private var pendingOpenData by mutableStateOf(false)
    private var pendingNewTour by mutableStateOf(false)
    private var pendingBreakdown by mutableStateOf(false)
    private var pendingLogbook by mutableStateOf(false)
    private var pendingTourId by mutableStateOf<Long?>(null)
    private var pendingChecklistTemplateId by mutableStateOf<Long?>(null)
    private var pendingChecklistId by mutableStateOf<Long?>(null)
    private var pendingChecklistTemplates by mutableStateOf(false)
    private var pendingDiaryTourId by mutableStateOf<Long?>(null)
    private var pendingStartTrackingTourId by mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as CamperLogApp
        if (savedInstanceState == null) {
            lifecycleScope.launch { cleanUpExports(applicationContext) }
            lifecycleScope.launch { app.attachmentFileStore.sweepOrphanFiles(app.attachments.allFileNames(), Instant.now()) }
            lifecycleScope.launch { migrateHomeLocationToHistory(HomeLocationSettings(applicationContext), app.homeLocations) }
            lifecycleScope.launch { syncRunningTourShortcut(applicationContext, app.vehicles, app.repository) }
            lifecycleScope.launch { syncChecklistShortcut(applicationContext, app.checklistTemplates, app.checklistShortcutSettings) }
            pendingGeoIntent = parseGeoIntent(intent?.dataString) ?: intent?.newStopPickerExtra()
            pendingVehicleId = intent?.openVehicleIdExtra()
            pendingDocumentId = intent?.openDocumentIdExtra()
            pendingOpenData = intent?.getBooleanExtra(EXTRA_OPEN_DATA, false) == true
            pendingNewTour = intent?.hasExtra(EXTRA_OPEN_NEW_TOUR) == true
            pendingBreakdown = intent?.hasExtra(EXTRA_OPEN_BREAKDOWN) == true
            pendingLogbook = intent?.hasExtra(EXTRA_OPEN_LOGBOOK) == true
            pendingTourId = intent?.openTourIdExtra()
            pendingChecklistTemplateId = intent?.startChecklistTemplateIdExtra()
            pendingChecklistId = intent?.openChecklistIdExtra()
            pendingChecklistTemplates = intent?.hasExtra(EXTRA_OPEN_CHECKLIST_TEMPLATES) == true
            pendingDiaryTourId = intent?.newDiaryEntryTourIdExtra()
            pendingStartTrackingTourId = intent?.startTrackingTourIdExtra()
        }
        setContent {
            val themeSettings = remember { ThemeSettings(this) }
            var themeMode by remember { mutableStateOf(themeSettings.mode) }
            var accentColor by remember { mutableStateOf(themeSettings.accentColor) }
            val darkTheme = themeMode.isDark(isSystemInDarkTheme())
            SideEffect {
                val barStyle = if (darkTheme) SystemBarStyle.dark(Color.TRANSPARENT)
                else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }
            CamperLogTheme(darkTheme = darkTheme, accentColor = accentColor) {
                CamperLogNavHost(
                    repository = app.repository,
                    vehicles = app.vehicles,
                    logbook = app.logbook,
                    exchangeRates = app.exchangeRates,
                    documents = app.vehicleDocuments,
                    diaryEntries = app.diaryEntries,
                    checklists = app.checklists,
                    checklistTemplates = app.checklistTemplates,
                    attachments = app.attachments,
                    attachmentFileStore = app.attachmentFileStore,
                    backupImporter = app.backupImporter,
                    themeMode = themeMode,
                    stations = app.stations,
                    tracks = app.tracks,
                    demoTourSession = app.demoTourSession,
                    pendingGeoIntent = pendingGeoIntent,
                    onGeoIntentHandled = { pendingGeoIntent = null },
                    pendingVehicleId = pendingVehicleId,
                    onVehicleIntentHandled = { pendingVehicleId = null },
                    pendingDocumentId = pendingDocumentId,
                    onDocumentIntentHandled = { pendingDocumentId = null },
                    pendingOpenData = pendingOpenData,
                    onOpenDataHandled = { pendingOpenData = false },
                    pendingNewTour = pendingNewTour,
                    onNewTourHandled = { pendingNewTour = false },
                    pendingBreakdown = pendingBreakdown,
                    onBreakdownHandled = { pendingBreakdown = false },
                    pendingLogbook = pendingLogbook,
                    onLogbookHandled = { pendingLogbook = false },
                    pendingTourId = pendingTourId,
                    onTourIntentHandled = { pendingTourId = null },
                    pendingChecklistTemplateId = pendingChecklistTemplateId,
                    onChecklistShortcutHandled = { pendingChecklistTemplateId = null },
                    pendingChecklistId = pendingChecklistId,
                    onChecklistIdHandled = { pendingChecklistId = null },
                    pendingChecklistTemplates = pendingChecklistTemplates,
                    onChecklistTemplatesHandled = { pendingChecklistTemplates = false },
                    pendingDiaryTourId = pendingDiaryTourId,
                    onDiaryIntentHandled = { pendingDiaryTourId = null },
                    pendingStartTrackingTourId = pendingStartTrackingTourId,
                    onStartTrackingIntentHandled = { pendingStartTrackingTourId = null },
                    onThemeModeChange = { selected ->
                        themeSettings.mode = selected
                        themeMode = selected
                    },
                    accentColor = accentColor,
                    onAccentColorChange = { selected ->
                        themeSettings.accentColor = selected
                        accentColor = selected
                    },
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Eine durch Prozessende unterbrochene Trackaufzeichnung läuft weiter, sobald die App sichtbar ist.
        TrackRecordingService.resumeIfNeeded(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingGeoIntent = parseGeoIntent(intent.dataString) ?: intent.newStopPickerExtra()
        pendingVehicleId = intent.openVehicleIdExtra()
        pendingDocumentId = intent.openDocumentIdExtra()
        pendingOpenData = intent.getBooleanExtra(EXTRA_OPEN_DATA, false)
        pendingNewTour = intent.hasExtra(EXTRA_OPEN_NEW_TOUR)
        pendingBreakdown = intent.hasExtra(EXTRA_OPEN_BREAKDOWN)
        pendingLogbook = intent.hasExtra(EXTRA_OPEN_LOGBOOK)
        pendingTourId = intent.openTourIdExtra()
        pendingChecklistTemplateId = intent.startChecklistTemplateIdExtra()
        pendingChecklistId = intent.openChecklistIdExtra()
        pendingChecklistTemplates = intent.hasExtra(EXTRA_OPEN_CHECKLIST_TEMPLATES)
        pendingDiaryTourId = intent.newDiaryEntryTourIdExtra()
        pendingStartTrackingTourId = intent.startTrackingTourIdExtra()
    }
}

/** Fahrzeug-id einer getippten Wartungs-Benachrichtigung, oder `null` ohne diesen Extra. */
private fun Intent.openVehicleIdExtra(): Long? = getLongExtra(EXTRA_OPEN_VEHICLE_ID, -1L).takeIf { it > 0 }

/** Tour-id aus dem dynamischen "Laufende Tour"-Shortcut, oder `null` ohne diesen Extra. */
private fun Intent.openTourIdExtra(): Long? = getLongExtra(EXTRA_OPEN_TOUR_ID, -1L).takeIf { it > 0 }

/** Tour-id des Widget-Buttons "Tagebuch", oder `null` ohne diesen Extra. */
private fun Intent.newDiaryEntryTourIdExtra(): Long? = getLongExtra(EXTRA_NEW_DIARY_ENTRY_TOUR_ID, -1L).takeIf { it > 0 }

/** Tour-id des Widget-Knopfes "Aufzeichnung starten", oder `null` ohne diesen Extra. */
private fun Intent.startTrackingTourIdExtra(): Long? = getLongExtra(EXTRA_START_TRACKING_TOUR_ID, -1L).takeIf { it > 0 }

/** Vorlagen-id aus dem dynamischen Checklisten-Shortcut, oder `null` ohne diesen Extra. */
private fun Intent.startChecklistTemplateIdExtra(): Long? = getLongExtra(EXTRA_START_CHECKLIST_TEMPLATE_ID, -1L).takeIf { it > 0 }

/** Checklisten-id aus dem Checklisten-Widget, oder `null` ohne diesen Extra. */
private fun Intent.openChecklistIdExtra(): Long? = getLongExtra(EXTRA_OPEN_CHECKLIST_ID, -1L).takeIf { it > 0 }

/** Leere Ortsangabe für den "Neuer Stopp"-Shortcut: öffnet dieselbe Typauswahl wie ein `geo:`-Link, ohne Vorbelegung. */
private fun Intent.newStopPickerExtra(): GeoIntentLocation? = if (hasExtra(EXTRA_OPEN_NEW_STOP)) GeoIntentLocation() else null

/** Fahrzeugdokument-id einer getippten Ablauf-Erinnerung, oder `null` ohne diesen Extra. */
private fun Intent.openDocumentIdExtra(): Long? = getLongExtra(EXTRA_OPEN_DOCUMENT_ID, -1L).takeIf { it > 0 }
