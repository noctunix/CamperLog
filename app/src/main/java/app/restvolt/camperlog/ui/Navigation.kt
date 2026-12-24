package app.restvolt.camperlog.ui

import android.database.SQLException
import app.restvolt.camperlog.CamperLogApp
import app.restvolt.camperlog.domain.TrackRepository
import app.restvolt.camperlog.tracking.TrackRecordingSettings
import app.restvolt.camperlog.tracking.TrackRecordingService
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import app.restvolt.camperlog.R
import app.restvolt.camperlog.BuildConfig
import app.restvolt.camperlog.backup.BackupImporter
import app.restvolt.camperlog.data.AndroidBackupFolderWriter
import app.restvolt.camperlog.data.AndroidLocationProvider
import app.restvolt.camperlog.data.AndroidTileLoader
import app.restvolt.camperlog.data.AndroidPlaceSearchProvider
import app.restvolt.camperlog.data.AndroidWeatherProvider
import app.restvolt.camperlog.data.AssetCountryLookupRepository
import app.restvolt.camperlog.data.AttachmentFileStore
import app.restvolt.camperlog.data.DiagnosticsLogSettings
import app.restvolt.camperlog.domain.AttachmentRepository
import app.restvolt.camperlog.domain.ChecklistRepository
import app.restvolt.camperlog.domain.ChecklistTemplateRepository
import app.restvolt.camperlog.domain.CountryLookupRepository
import app.restvolt.camperlog.domain.DiagnosticsLogRepository
import app.restvolt.camperlog.domain.DiaryEntryRepository
import app.restvolt.camperlog.domain.ExchangeRateRepository
import app.restvolt.camperlog.domain.GeoIntentLocation
import app.restvolt.camperlog.domain.HomeLocationRepository
import app.restvolt.camperlog.domain.LoadPlanRepository
import app.restvolt.camperlog.domain.PaymentMethodRepository
import app.restvolt.camperlog.domain.LocationProvider
import app.restvolt.camperlog.domain.guide.DemoTourSession
import app.restvolt.camperlog.domain.guide.GuideController
import app.restvolt.camperlog.domain.guide.GuidePhase
import app.restvolt.camperlog.domain.guide.GuideScreen
import app.restvolt.camperlog.domain.guide.INTRODUCTION_TOUR_ID
import app.restvolt.camperlog.domain.LogRepository
import app.restvolt.camperlog.domain.LogType
import app.restvolt.camperlog.domain.Station
import app.restvolt.camperlog.domain.StationRepository
import app.restvolt.camperlog.domain.StationService
import app.restvolt.camperlog.domain.StationType
import app.restvolt.camperlog.domain.TileLoader
import app.restvolt.camperlog.domain.TourRepository
import app.restvolt.camperlog.domain.FormDraftStore
import app.restvolt.camperlog.domain.VehicleDocumentRepository
import app.restvolt.camperlog.domain.VehicleRepository
import app.restvolt.camperlog.domain.PlaceSearchProvider
import app.restvolt.camperlog.domain.WeatherProvider
import app.restvolt.camperlog.domain.camperLogUserAgent
import app.restvolt.camperlog.domain.documentReminders
import app.restvolt.camperlog.domain.dueReminders
import app.restvolt.camperlog.domain.isMapAvailable
import app.restvolt.camperlog.domain.shouldShowKeepAndroidOpen
import app.restvolt.camperlog.ui.about.KeepAndroidOpenDialog
import app.restvolt.camperlog.ui.about.KeepAndroidOpenSettings
import app.restvolt.camperlog.ui.attachments.AndroidAttachmentPickers
import app.restvolt.camperlog.ui.attachments.AttachmentPickers
import app.restvolt.camperlog.ui.checklists.ChecklistShortcutSettings
import app.restvolt.camperlog.ui.tours.TourCardSettings
import app.restvolt.camperlog.ui.checklists.ChecklistTemplatesViewModel
import app.restvolt.camperlog.ui.checklists.ShortcutChecklist
import app.restvolt.camperlog.ui.checklists.openOrStartShortcutChecklist
import app.restvolt.camperlog.ui.checklists.VehicleChecklistsViewModel
import app.restvolt.camperlog.ui.settings.HomeLocationSettings
import app.restvolt.camperlog.ui.settings.LocationSettings
import app.restvolt.camperlog.ui.settings.NotificationSettings
import app.restvolt.camperlog.ui.settings.WeatherSettings
import app.restvolt.camperlog.ui.data.BackupSettings
import app.restvolt.camperlog.ui.detail.StationDetailViewModel
import app.restvolt.camperlog.ui.detail.AndroidTourExportFiles
import app.restvolt.camperlog.ui.detail.TourDetailViewModel
import app.restvolt.camperlog.ui.guide.GuideHost
import app.restvolt.camperlog.ui.guide.GuideProgressStore
import app.restvolt.camperlog.ui.guide.GuideViewModel
import app.restvolt.camperlog.ui.guide.guideAnchor
import app.restvolt.camperlog.ui.logbook.LogbookViewModel
import app.restvolt.camperlog.ui.onboarding.IntroductionSettings
import app.restvolt.camperlog.ui.stations.StationsViewModel
import app.restvolt.camperlog.ui.stations.StationsWhatsNewSettings
import app.restvolt.camperlog.ui.theme.AccentColor
import app.restvolt.camperlog.ui.theme.ReminderSettings
import app.restvolt.camperlog.ui.theme.ThemeMode
import app.restvolt.camperlog.ui.tours.ToursViewModel
import app.restvolt.camperlog.ui.vehicle.VehicleViewModel
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate

@Serializable
internal object ToursRoute

/** Volltextsuche, von der Kopfzeile jedes Hauptreiters aus erreichbar. */
@Serializable
internal object SearchRoute

/** Stationen-Reiter: fahrzeugübergreifende Liste mit Suche, Filtern und FAB. */
@Serializable
internal object StationsRoute

@Serializable
internal object LogbookRoute

/** Tools-Reiter: Liste eigenständiger Helfer rund ums Fahrzeug. */
@Serializable
internal object ToolsRoute

/** Wasserwaage-Ansicht des Tools-Reiters. */
@Serializable
internal object LevelRoute

/** Beladungsplaner; ohne [vehicleId] gilt das aktuell gewählte Fahrzeug. */
@Serializable
internal data class LoadPlannerRoute(val vehicleId: Long? = null)

/** Verlauf einer Bordbuch-Art eines Fahrzeugs. */
@Serializable
internal data class LogHistoryRoute(val vehicleId: Long, val typeName: String) {
    /** Enums als Routenargument bräuchten Keep-Regeln gegen R8; daher wird der Name übergeben. */
    val type: LogType get() = LogType.valueOf(typeName)
}

@Serializable
internal object VehicleRoute

/** Fahrzeugverwaltung: Liste, Anlegen, Bearbeiten und Löschen. */
@Serializable
internal object VehiclesRoute

/** Fahrzeugformular; [vehicleId] 0 legt ein neues Fahrzeug an. */
@Serializable
internal data class VehicleEditRoute(val vehicleId: Long = 0)

/** Reparaturformular eines Fahrzeugs; [repairId] 0 legt eine neue Reparatur an. */
@Serializable
internal data class RepairEditRoute(val vehicleId: Long, val repairId: Long = 0)

/** Formular eines Fahrzeugdokuments; [documentId] 0 legt ein neues Dokument an. */
@Serializable
internal data class DocumentEditRoute(val vehicleId: Long, val documentId: Long = 0)

/** Detailseite eines Fahrzeugdokuments. */
@Serializable
internal data class DocumentDetailRoute(val vehicleId: Long, val documentId: Long)

@Serializable
internal data class EditRoute(val tourId: Long = 0)

@Serializable
internal data class DetailRoute(val tourId: Long)

/** [offline] suppresses all tile requests. */
@Serializable
internal data class TourMapRoute(val tourId: Long, val offline: Boolean = false)

/** Tagebuchformular; [entryId] 0 legt einen neuen Eintrag an. */
@Serializable
internal data class DiaryEditRoute(val tourId: Long, val entryId: Long = 0)

/** Checklisten-Vorlagenliste. */
@Serializable
internal object ChecklistTemplatesRoute

/** Formular einer Checklisten-Vorlage; [templateId] 0 legt eine neue Vorlage an. */
@Serializable
internal data class ChecklistTemplateEditRoute(val templateId: Long = 0)

/** Checklisten eines Fahrzeugs ohne Tourbezug (z. B. Einwintern). */
@Serializable
internal data class VehicleChecklistsRoute(val vehicleId: Long)

/**
 * Eine gestartete Checkliste. [tourId] ist gesetzt, wenn sie zu einer Tour gehört (dann trägt
 * [DetailRoute] den Löschkanal), sonst [vehicleId] ihr Fahrzeug (dann [VehicleChecklistsRoute]).
 */
@Serializable
internal data class ChecklistRoute(val checklistId: Long, val vehicleId: Long = 0, val tourId: Long? = null)

/** Karte des aktuellen Filters des Stationen-Reiters. */
@Serializable
internal object StationsMapRoute

/**
 * Stationsformular; [stationId] 0 legt eine neue Station an. [initialType] (Name von [StationType])
 * und die Vorbelegung aus Koordinaten/Ort gelten nur dafür.
 */
@Serializable
internal data class StationEditRoute(
    val stationId: Long = 0,
    val tourId: Long? = null,
    val initialType: String? = null,
    val prefillLatitude: Double? = null,
    val prefillLongitude: Double? = null,
    val prefillPlace: String? = null,
)

/**
 * [fromStationsTab] unterscheidet, ob die Station vom Stationen-Reiter aus geöffnet wurde (dann hat
 * [StationsRoute] den Löschkanal) oder von der Tourdetailseite aus (dann [DetailRoute]). [justSavedLoggedServices]
 * ist gesetzt, wenn diese Seite direkt nach dem ersten Anlegen der Station erreicht wird (Namen von
 * [StationService]), damit die Speicher-Snackbar hier statt auf der Herkunftsseite erscheint.
 */
@Serializable
internal data class StationDetailRoute(
    val stationId: Long,
    val fromStationsTab: Boolean = false,
    val justSavedLoggedServices: List<String>? = null,
)

/** [demo] shows only the walkthrough's demo tour. */
@Serializable
internal data class OverviewRoute(val vehicleId: Long? = null, val demo: Boolean = false)

@Serializable
internal object RatesRoute

@Serializable
internal object SettingsRoute

@Serializable
internal object AboutRoute

/** Lokales Diagnoseprotokoll ("Fehlerprotokoll" in den Einstellungen). */
@Serializable
internal object DiagnosticsLogRoute

@Serializable
internal data class DataRoute(val importOnOpen: Boolean = false)

/** Kursformular; ohne [currencyCode] wird ein neuer Kurs mit frei wählbarer Währung angelegt. */
@Serializable
internal data class RateEditRoute(val currencyCode: String? = null)

/** Gemeinsame Abhängigkeiten der Navigationsziele, einmal in [CamperLogNavHost] gebündelt. */
internal class NavDependencies(
    val repository: TourRepository,
    val vehicles: VehicleRepository,
    val logbook: LogRepository,
    val stations: StationRepository,
    val exchangeRates: ExchangeRateRepository,
    val documents: VehicleDocumentRepository,
    val diaryEntries: DiaryEntryRepository,
    val checklists: ChecklistRepository,
    val checklistTemplates: ChecklistTemplateRepository,
    val attachments: AttachmentRepository,
    val attachmentFileStore: AttachmentFileStore,
    val backupImporter: BackupImporter,
    val locationProvider: LocationProvider,
    val weatherProvider: WeatherProvider,
    val placeSearchProvider: PlaceSearchProvider,
    val tileLoader: TileLoader,
    val countryLookup: CountryLookupRepository,
    val attachmentPickers: AttachmentPickers,
    val tracks: TrackRepository,
    val reminderSettings: ReminderSettings,
    val locationSettings: LocationSettings,
    val trackSettings: TrackRecordingSettings,
    val weatherSettings: WeatherSettings,
    val notificationSettings: NotificationSettings,
    val backupSettings: BackupSettings,
    val backupFolderWriter: AndroidBackupFolderWriter,
    val homeLocationSettings: HomeLocationSettings,
    val homeLocations: HomeLocationRepository,
    val loadPlans: LoadPlanRepository,
    val paymentMethods: PaymentMethodRepository,
    val guideController: GuideController,
    val guideProgressStore: GuideProgressStore,
    val demoTourSession: DemoTourSession,
    val diagnosticsLog: DiagnosticsLogRepository,
    val diagnosticsLogSettings: DiagnosticsLogSettings,
    val formDraftStore: FormDraftStore,
    val introductionSettings: IntroductionSettings,
    val checklistShortcutSettings: ChecklistShortcutSettings,
    val tourCardSettings: TourCardSettings,
)

/** Navigationsgraph der App mit Start auf der Tourenliste. */
@Composable
fun CamperLogNavHost(
    repository: TourRepository,
    vehicles: VehicleRepository,
    logbook: LogRepository,
    stations: StationRepository,
    exchangeRates: ExchangeRateRepository,
    documents: VehicleDocumentRepository,
    diaryEntries: DiaryEntryRepository,
    checklists: ChecklistRepository,
    checklistTemplates: ChecklistTemplateRepository,
    attachments: AttachmentRepository,
    attachmentFileStore: AttachmentFileStore,
    backupImporter: BackupImporter,
    themeMode: ThemeMode,
    accentColor: AccentColor,
    canShowStartDialogs: Boolean = true,
    /** Aus einem eingehenden `geo:`-Link gelesener Ort; `null` außerhalb dieses Starts. */
    pendingGeoIntent: GeoIntentLocation? = null,
    /** [pendingGeoIntent] wurde übernommen und soll nicht erneut ausgelöst werden, z. B. bei einer Drehung. */
    onGeoIntentHandled: () -> Unit = {},
    /** Fahrzeug-id aus einer getippten Wartungs-Benachrichtigung; `null` außerhalb dieses Starts. */
    pendingVehicleId: Long? = null,
    /** [pendingVehicleId] wurde übernommen und soll nicht erneut ausgelöst werden. */
    onVehicleIntentHandled: () -> Unit = {},
    /** Fahrzeugdokument-id aus einer getippten Ablauf-Erinnerung; `null` außerhalb dieses Starts. */
    pendingDocumentId: Long? = null,
    /** [pendingDocumentId] wurde übernommen und soll nicht erneut ausgelöst werden. */
    onDocumentIntentHandled: () -> Unit = {},
    /** Direkt der Daten-Screen soll geöffnet werden, aus einer getippten Sicherungs-Erinnerung. */
    pendingOpenData: Boolean = false,
    /** [pendingOpenData] wurde übernommen und soll nicht erneut ausgelöst werden. */
    onOpenDataHandled: () -> Unit = {},
    /** Direkt eine neue Tour soll angelegt werden, aus dem gleichnamigen Launcher-Shortcut. */
    pendingNewTour: Boolean = false,
    /** [pendingNewTour] wurde übernommen und soll nicht erneut ausgelöst werden. */
    onNewTourHandled: () -> Unit = {},
    /** Direkt das "Wo bin ich?"-Sheet soll geöffnet werden, aus dem Panne/Unfall-Launcher-Shortcut. */
    pendingBreakdown: Boolean = false,
    /** [pendingBreakdown] wurde übernommen und soll nicht erneut ausgelöst werden. */
    onBreakdownHandled: () -> Unit = {},
    /** Direkt das Bordbuch soll geöffnet werden, aus dem gleichnamigen Widget. */
    pendingLogbook: Boolean = false,
    /** [pendingLogbook] wurde übernommen und soll nicht erneut ausgelöst werden. */
    onLogbookHandled: () -> Unit = {},
    /** Tour-id aus dem dynamischen "Laufende Tour"-Launcher-Shortcut; `null` außerhalb dieses Starts. */
    pendingTourId: Long? = null,
    /** [pendingTourId] wurde übernommen und soll nicht erneut ausgelöst werden. */
    onTourIntentHandled: () -> Unit = {},
    /** Vorlagen-id aus dem dynamischen Checklisten-Launcher-Shortcut; `null` außerhalb dieses Starts. */
    pendingChecklistTemplateId: Long? = null,
    /** [pendingChecklistTemplateId] wurde übernommen und soll nicht erneut ausgelöst werden. */
    onChecklistShortcutHandled: () -> Unit = {},
    /** Checklisten-id aus dem Checklisten-Widget; `null` außerhalb dieses Starts. */
    pendingChecklistId: Long? = null,
    /** [pendingChecklistId] wurde übernommen und soll nicht erneut ausgelöst werden. */
    onChecklistIdHandled: () -> Unit = {},
    /** Direkt die Checklisten-Vorlagen sollen geöffnet werden, aus dem Checklisten-Widget. */
    pendingChecklistTemplates: Boolean = false,
    /** [pendingChecklistTemplates] wurde übernommen und soll nicht erneut ausgelöst werden. */
    onChecklistTemplatesHandled: () -> Unit = {},
    /** Tour-id, für die direkt ein neuer Tagebucheintrag angelegt wird, aus dem Widget; `null` außerhalb dieses Starts. */
    pendingDiaryTourId: Long? = null,
    /** [pendingDiaryTourId] wurde übernommen und soll nicht erneut ausgelöst werden. */
    onDiaryIntentHandled: () -> Unit = {},
    /** Tour-id, für die nach dem Öffnen der Tourdetailseite die Trackaufzeichnung startet, aus dem Widget; `null` außerhalb dieses Starts. */
    pendingStartTrackingTourId: Long? = null,
    /** [pendingStartTrackingTourId] wurde übernommen und soll nicht erneut ausgelöst werden. */
    onStartTrackingIntentHandled: () -> Unit = {},
    /** Standorthardware für das Stationsformular und "Wo bin ich?"; in Tests ein Fake. */
    locationProvider: LocationProvider = AndroidLocationProvider(LocalContext.current),
    /** Wetterabfrage für die "Wetter"-Karte im Stationsformular; in Tests ein Fake. */
    weatherProvider: WeatherProvider = AndroidWeatherProvider(userAgent = camperLogUserAgent(BuildConfig.VERSION_NAME)),
    /** Ortssuche für "Ort suchen" im Stationsformular; in Tests ein Fake. */
    placeSearchProvider: PlaceSearchProvider = AndroidPlaceSearchProvider(userAgent = camperLogUserAgent(BuildConfig.VERSION_NAME)),
    /** Kachellader der Karte; in Tests ein Fake. */
    tileLoader: TileLoader = AndroidTileLoader(userAgent = camperLogUserAgent(BuildConfig.VERSION_NAME)),
    /** Offline-Ländererkennung für Tourdetail und Übersicht; in Tests ein Fake. */
    countryLookup: CountryLookupRepository = AssetCountryLookupRepository(LocalContext.current),
    /** Kamera-/Galerie-/Dokument-Auswahl der Foto-Streifen; in Tests ein Fake ohne echten System-Dialog. */
    attachmentPickers: AttachmentPickers = AndroidAttachmentPickers,
    /** Aufgezeichnete Trackpunkte; in Tests ein Fake. */
    tracks: TrackRepository = (LocalContext.current.applicationContext as CamperLogApp).tracks,
    /** Heimatadressen-Historie für den Schalter "Beginnt zu Hause"; in Tests ein Fake. */
    homeLocations: HomeLocationRepository = (LocalContext.current.applicationContext as CamperLogApp).homeLocations,
    /** Beladungspläne der Fahrzeuge; in Tests ein Fake. */
    loadPlans: LoadPlanRepository = (LocalContext.current.applicationContext as CamperLogApp).loadPlans,
    /** Konfigurierbare Zahlungsarten (Einstellungen, Vorschläge im Stationsformular); in Tests ein Fake. */
    paymentMethods: PaymentMethodRepository = (LocalContext.current.applicationContext as CamperLogApp).paymentMethods,
    /** Lokales Diagnoseprotokoll; in Tests ein Fake. */
    diagnosticsLog: DiagnosticsLogRepository = (LocalContext.current.applicationContext as CamperLogApp).diagnosticsLog,
    /** Schalter für die ausführlichen Diagnose-Einträge; dieselbe Instanz wie [TrackRecordingService], damit beide synchron bleiben. */
    diagnosticsLogSettings: DiagnosticsLogSettings = (LocalContext.current.applicationContext as CamperLogApp).diagnosticsLogSettings,
    /** Dauerhafte lokale Rohentwürfe; Produktionsinstanz aus der App-Datenbank. */
    formDraftStore: FormDraftStore = (LocalContext.current.applicationContext as CamperLogApp).formDraftStore,
    /** Zuletzt gestartete und feste Vorlage des Checklisten-Shortcuts; dieselbe Instanz wie in der Shortcut-Synchronisierung. */
    checklistShortcutSettings: ChecklistShortcutSettings = (LocalContext.current.applicationContext as CamperLogApp).checklistShortcutSettings,
    /** Gewählte Felder der Kennzahlenzeile auf den Tourkarten; dieselbe Instanz in Tourenliste und Einstellungen. */
    tourCardSettings: TourCardSettings = (LocalContext.current.applicationContext as CamperLogApp).tourCardSettings,
    /**
     * Simulierte Demo-Tour des Tutorials; `null` baut sie unten aus [repository]/[stations]/[tracks]/
     * [vehicles] auf, damit Tests ohne eigenes Argument automatisch dieselben Fakes treffen, die sie
     * schon für diese Parameter übergeben - kein eigener Fall für jeden bestehenden Test nötig.
     */
    demoTourSession: DemoTourSession? = null,
    onAccentColorChange: (AccentColor) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
) {
    val navController = rememberNavController()
    val currentDestination = navController.currentBackStackEntryAsState().value?.destination
    val context = LocalContext.current
    val resolvedDemoTourSession = demoTourSession ?: remember(repository, stations, tracks, vehicles) {
        DemoTourSession(repository, stations, tracks, vehicles) { tourId -> TrackRecordingService.stopIfTracking(context, tourId) }
    }
    val reminderSettings = remember { ReminderSettings(context) }
    val reminderPreferences by reminderSettings.values.collectAsStateWithLifecycle()
    val locationSettings = remember { LocationSettings(context) }
    val trackSettings = remember { TrackRecordingSettings.get(context) }
    val weatherSettings = remember { WeatherSettings(context) }
    val notificationSettings = remember { NotificationSettings(context) }
    val backupSettings = remember { BackupSettings(context) }
    val backupFolderWriter = remember { AndroidBackupFolderWriter(context) }
    val homeLocationSettings = remember { HomeLocationSettings(context) }
    val currentVehicleFlow = remember(vehicles) { vehicles.observeCurrentVehicle() }
    val currentVehicle by currentVehicleFlow.collectAsStateWithLifecycle(initialValue = null)
    val currentVehicleDocumentsFlow = remember(documents, currentVehicle?.id) {
        currentVehicle?.id?.let { documents.observeForVehicle(it) } ?: kotlinx.coroutines.flow.flowOf(emptyList())
    }
    val currentVehicleDocuments by currentVehicleDocumentsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val reminderCount = currentVehicle?.let { vehicle ->
        dueReminders(vehicle, LocalDate.now(), reminderPreferences.leadDays, reminderPreferences.oilChangeIntervalMonths).size +
            documentReminders(currentVehicleDocuments, LocalDate.now(), reminderPreferences.leadDays).size
    } ?: 0
    val bottomBar: @Composable () -> Unit = {
        Column {
            val trackedTourId by trackSettings.tracked.collectAsStateWithLifecycle()
            trackedTourId?.let { tourId ->
                TrackRecordingBar(tourId, repository, tracks, trackSettings) { navController.navigate(DetailRoute(it)) }
            }
            CamperLogBottomBar(navController, currentDestination, reminderCount)
        }
    }

    val introductionSettings = remember { IntroductionSettings(context) }

    // Geteilter Controller für alle geführten Touren (Rundgang, Pilot-Tour), Activity-gebunden über
    // GuideViewModel, damit der Fortschritt eine Bildschirmdrehung überlebt.
    val guideViewModel: GuideViewModel = viewModel { GuideViewModel(resolvedDemoTourSession) }
    val guideController = guideViewModel.controller

    // Activity-gebunden wie GuideViewModel, damit die Schnellzugriffsreihe des Touren-Reiters und der
    // Bordbuch-Screen im Tools-Reiter denselben Zustand sehen statt unabhängiger Instanzen.
    val logbookViewModel: LogbookViewModel = viewModel { LogbookViewModel(logbook, vehicles, stations) }
    val guideProgressStore = remember { GuideProgressStore(context) }
    val guideState by guideController.state.collectAsStateWithLifecycle()
    LaunchedEffect(guideState.tour?.id, guideState.currentStep?.id, guideState.phase) {
        val step = guideState.currentStep
        if (guideState.tour?.id != INTRODUCTION_TOUR_ID || step == null) return@LaunchedEffect
        if (guideState.phase == GuidePhase.IDLE || guideState.phase == GuidePhase.ENDED) return@LaunchedEffect
        val destination = navController.currentBackStackEntry?.destination
        val onDemoScreen = destination?.let { it.hasRoute<OverviewRoute>() || it.hasRoute<TourMapRoute>() || it.hasRoute<DetailRoute>() } == true
        when (step.screen) {
            GuideScreen.DEMO_STATISTICS -> if (destination?.hasRoute<OverviewRoute>() != true) {
                resolvedDemoTourSession.ensure()
                navController.navigate(OverviewRoute(demo = true)) {
                    popUpTo(ToursRoute) { inclusive = false }
                    launchSingleTop = true
                }
            }
            GuideScreen.DEMO_MAP -> if (destination?.hasRoute<TourMapRoute>() != true) {
                val demoTourId = resolvedDemoTourSession.ensure()
                navController.navigate(DetailRoute(demoTourId)) {
                    popUpTo(ToursRoute) { inclusive = false }
                    launchSingleTop = true
                }
                navController.navigate(TourMapRoute(demoTourId, offline = true))
            }
            GuideScreen.TOURS_ROOT -> navController.navigateToToursTabRoot()
            GuideScreen.UNCHANGED -> if (onDemoScreen) navController.navigateToToursTabRoot()
        }
    }
    LaunchedEffect(guideState.phase, guideState.tour?.id) {
        val tour = guideState.tour
        if (guideState.phase == GuidePhase.ENDED) {
            if (tour != null) guideProgressStore.markCompleted(tour.id, tour.version)
            val onDemoScreen = navController.currentBackStackEntry?.destination
                ?.let { it.hasRoute<OverviewRoute>() || it.hasRoute<TourMapRoute>() || it.hasRoute<DetailRoute>() } == true
            if (tour?.id == INTRODUCTION_TOUR_ID && onDemoScreen) navController.navigateToToursTabRoot()
            // Deckt sowohl den erfolgreichen Abschluss als auch einen Abbruch der Pilot-Tour ab:
            // beide landen hier, egal ob die Demo-Tour dabei je angelegt wurde.
            resolvedDemoTourSession.end()
        }
    }

    val keepAndroidOpenSettings = remember { KeepAndroidOpenSettings(context) }
    var showStartupKeepAndroidOpen by rememberSaveable { mutableStateOf(false) }
    if (canShowStartDialogs) {
        LaunchedEffect(Unit) {
            keepAndroidOpenSettings.recordFirstLaunchIfNeeded()
            // Vor der Ersteinrichtung bleibt der Hinweis still: sie entscheidet unabhängig davon,
            // wann sie selbst erscheint (nach der ersten Tour, Station oder Sicherung).
            if (introductionSettings.seen) {
                val hasData = repository.hasTours() || logbook.hasEntries()
                showStartupKeepAndroidOpen = shouldShowKeepAndroidOpen(keepAndroidOpenSettings.state, hasData, Instant.now())
            }
        }
    }

    // Ein geo:-Link startet die Stationsaufnahme mit Typauswahl, ausgelöst nach der Einführungstour,
    // nie zusammen mit ihr.
    var geoLocationForPicker by remember { mutableStateOf<GeoIntentLocation?>(null) }
    LaunchedEffect(pendingGeoIntent) {
        if (pendingGeoIntent != null) {
            geoLocationForPicker = pendingGeoIntent
            onGeoIntentHandled()
        }
    }

    // Eine getippte Wartungs-Benachrichtigung wählt das Fahrzeug aus und öffnet den Reiter.
    LaunchedEffect(pendingVehicleId) {
        val vehicleId = pendingVehicleId
        if (vehicleId != null) {
            vehicles.setCurrentVehicle(vehicleId)
            navController.navigateToTab(VehicleRoute)
            onVehicleIntentHandled()
        }
    }

    // Eine getippte Ablauf-Erinnerung wählt das Fahrzeug des Dokuments aus und öffnet dessen Detailseite.
    LaunchedEffect(pendingDocumentId) {
        val documentId = pendingDocumentId
        if (documentId != null) {
            val document = documents.allDocuments().firstOrNull { it.id == documentId }
            if (document != null) {
                vehicles.setCurrentVehicle(document.vehicleId)
                navController.navigateToTab(VehicleRoute)
                navController.navigate(DocumentDetailRoute(document.vehicleId, documentId))
            }
            onDocumentIntentHandled()
        }
    }

    // Eine getippte Sicherungs-Erinnerung öffnet direkt den Daten-Screen.
    LaunchedEffect(pendingOpenData) {
        if (pendingOpenData) {
            navController.navigate(DataRoute())
            onOpenDataHandled()
        }
    }

    // Launcher-Shortcut "Neue Tour".
    LaunchedEffect(pendingNewTour) {
        if (pendingNewTour) {
            navController.navigateToToursTabRootAndAwait()
            navController.navigate(EditRoute())
            onNewTourHandled()
        }
    }

    // Launcher-Shortcut "Panne & Unfall": öffnet den Fahrzeug-Reiter mit seiner Infokarte am Kopf.
    LaunchedEffect(pendingBreakdown) {
        if (pendingBreakdown) {
            navController.navigateToTab(VehicleRoute)
            onBreakdownHandled()
        }
    }

    // Widget "Bordbuch": öffnet das Bordbuch im Tools-Reiter, ohne es doppelt zu stapeln.
    LaunchedEffect(pendingLogbook) {
        if (pendingLogbook) {
            navController.navigateToTab(ToolsRoute)
            if (navController.currentBackStackEntry?.destination?.hasRoute<LogbookRoute>() != true) {
                navController.navigate(LogbookRoute)
            }
            onLogbookHandled()
        }
    }

    // Dynamischer Launcher-Shortcut "Laufende Tour öffnen".
    LaunchedEffect(pendingTourId) {
        val tourId = pendingTourId
        if (tourId != null) {
            navController.navigateToToursTabRootAndAwait()
            navController.navigate(DetailRoute(tourId))
            onTourIntentHandled()
        }
    }

    // Widget-Button "Tagebuch": öffnet den Editor für einen neuen Eintrag über der Tourdetailseite.
    LaunchedEffect(pendingDiaryTourId) {
        val tourId = pendingDiaryTourId
        if (tourId != null) {
            navController.navigateToToursTabRootAndAwait()
            navController.navigate(DetailRoute(tourId))
            navController.navigate(DiaryEditRoute(tourId = tourId))
            onDiaryIntentHandled()
        }
    }

    // Widget-Knopf "Aufzeichnung starten": öffnet die Tourdetailseite; den Start selbst übernimmt dort der
    // gemeinsame Startablauf der Trackkarte, der danach [onStartTrackingIntentHandled] meldet.
    LaunchedEffect(pendingStartTrackingTourId) {
        val tourId = pendingStartTrackingTourId
        if (tourId != null) {
            navController.navigateToToursTabRootAndAwait()
            navController.navigate(DetailRoute(tourId))
        }
    }

    suspend fun openChecklist(target: ShortcutChecklist) {
        navController.navigateToToursTabRootAndAwait()
        if (target.tourId != null) {
            navController.navigate(DetailRoute(target.tourId))
            navController.navigate(ChecklistRoute(checklistId = target.checklistId, tourId = target.tourId))
        } else {
            navController.navigate(VehicleChecklistsRoute(target.vehicleId))
            navController.navigate(ChecklistRoute(checklistId = target.checklistId, vehicleId = target.vehicleId))
        }
    }

    // Dynamischer Launcher-Shortcut "Checkliste": öffnet die begonnene oder neu gestartete Checkliste.
    LaunchedEffect(pendingChecklistTemplateId) {
        val templateId = pendingChecklistTemplateId
        if (templateId != null) {
            val target = try {
                openOrStartShortcutChecklist(templateId, vehicles, repository, checklistTemplates, checklists, checklistShortcutSettings)
            } catch (_: SQLException) {
                null
            }
            if (target != null) openChecklist(target)
            onChecklistShortcutHandled()
        }
    }

    // Widget "Checkliste": öffnet genau diese Checkliste, auch wenn sie schon erledigt ist.
    LaunchedEffect(pendingChecklistId) {
        val checklistId = pendingChecklistId
        if (checklistId != null) {
            checklists.observeChecklist(checklistId).first()?.let { openChecklist(ShortcutChecklist(it.id, it.vehicleId, it.tourId)) }
            onChecklistIdHandled()
        }
    }

    // Widget "Checkliste" ohne Vorlage: öffnet die Vorlagenverwaltung.
    LaunchedEffect(pendingChecklistTemplates) {
        if (pendingChecklistTemplates) {
            navController.navigateToTab(VehicleRoute)
            navController.navigate(ChecklistTemplatesRoute)
            onChecklistTemplatesHandled()
        }
    }

    val deps = NavDependencies(
        repository, vehicles, logbook, stations, exchangeRates, documents, diaryEntries, checklists, checklistTemplates,
        attachments, attachmentFileStore, backupImporter, locationProvider, weatherProvider, placeSearchProvider, tileLoader,
        countryLookup, attachmentPickers, tracks, reminderSettings, locationSettings, trackSettings, weatherSettings,
        notificationSettings, backupSettings, backupFolderWriter, homeLocationSettings, homeLocations, loadPlans, paymentMethods, guideController, guideProgressStore,
        resolvedDemoTourSession, diagnosticsLog, diagnosticsLogSettings, formDraftStore, introductionSettings, checklistShortcutSettings, tourCardSettings,
    )
    NavHost(navController, startDestination = ToursRoute) {
        toursGraph(navController, deps, bottomBar, themeMode, onThemeModeChange, logbookViewModel, pendingStartTrackingTourId, onStartTrackingIntentHandled)
        vehicleGraph(navController, deps, bottomBar)
        stationsGraph(navController, deps, bottomBar)
        toolsGraph(navController, deps, bottomBar, logbookViewModel)
        settingsGraph(navController, deps, themeMode, onThemeModeChange, accentColor, onAccentColorChange)
    }
    GuideHost(guideController, modifier = Modifier.fillMaxSize())

    geoLocationForPicker?.let { location ->
        StationTypePickerSheet(
            onSelect = { type ->
                geoLocationForPicker = null
                navController.navigate(
                    StationEditRoute(
                        initialType = type.name,
                        prefillLatitude = location.latitude,
                        prefillLongitude = location.longitude,
                        prefillPlace = location.label,
                    ),
                )
            },
            onDismiss = { geoLocationForPicker = null },
        )
    }

    if (showStartupKeepAndroidOpen) {
        KeepAndroidOpenDialog(
            onSupported = {
                keepAndroidOpenSettings.markShown()
                keepAndroidOpenSettings.markSupported()
                showStartupKeepAndroidOpen = false
            },
            onDismiss = {
                keepAndroidOpenSettings.markShown()
                showStartupKeepAndroidOpen = false
            },
        )
    }
}

/** Untere Navigationsleiste der vier Hauptreiter; erneutes Tippen kehrt zur Wurzel des Reiters zurück. */
@Composable
private fun CamperLogBottomBar(navController: NavController, current: NavDestination?, reminderCount: Int) {
    val fontScale = LocalDensity.current.fontScale
    NavigationBar(modifier = Modifier.height((80 + 40 * (fontScale - 1).coerceAtLeast(0f)).dp)) {
        NavigationBarItem(
            selected = current.isOnTab<ToursRoute>(),
            onClick = { navController.navigateToTab(ToursRoute) },
            icon = { Icon(painterResource(R.drawable.ic_route), contentDescription = null) },
            label = { NavLabel(stringResource(R.string.nav_tours)) },
            modifier = Modifier.guideAnchor("nav.tab.tours"),
        )
        NavigationBarItem(
            selected = current.isOnTab<StationsRoute>(),
            onClick = { navController.navigateToTab(StationsRoute) },
            icon = { Icon(painterResource(R.drawable.ic_location_on), contentDescription = null) },
            label = { NavLabel(stringResource(R.string.nav_stops)) },
            modifier = Modifier.guideAnchor("nav.tab.stations"),
        )
        NavigationBarItem(
            selected = current.isOnTab<ToolsRoute>(),
            onClick = { navController.navigateToTab(ToolsRoute) },
            icon = { Icon(painterResource(R.drawable.ic_build), contentDescription = null) },
            label = { NavLabel(stringResource(R.string.nav_tools)) },
            modifier = Modifier.guideAnchor("nav.tab.tools"),
        )
        val vehicleLabel = stringResource(R.string.nav_vehicle)
        val vehicleItemModifier = if (reminderCount > 0) {
            val description = pluralStringResource(R.plurals.nav_vehicle_reminders, reminderCount, vehicleLabel, reminderCount)
            Modifier.guideAnchor("nav.tab.vehicle").semantics(mergeDescendants = true) { contentDescription = description }
        } else {
            Modifier.guideAnchor("nav.tab.vehicle")
        }
        NavigationBarItem(
            selected = current.isOnTab<VehicleRoute>(),
            onClick = { navController.navigateToTab(VehicleRoute) },
            icon = {
                BadgedBox(badge = { if (reminderCount > 0) Badge() }) {
                    Icon(painterResource(R.drawable.ic_directions_car), contentDescription = null)
                }
            },
            label = { NavLabel(vehicleLabel) },
            modifier = vehicleItemModifier,
        )
    }
}

/** Beschriftung eines Hauptreiters; große Schrift darf umbrechen, ohne kleiner gerechnet zu werden. */
@Composable
private fun NavLabel(text: String) {
    Text(
        text,
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
        maxLines = 2,
        softWrap = true,
        style = MaterialTheme.typography.labelMedium,
    )
}

private inline fun <reified T : Any> NavDestination?.isOnTab(): Boolean = this?.hierarchy?.any { it.hasRoute<T>() } == true

/** Navigiert zu einem Hauptreiter nach dem üblichen Material-Muster für Bottom-Navigation. */
internal inline fun <reified T : Any> NavController.navigateToTab(route: T) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/**
 * Verlässt alle Bildschirme oberhalb des Touren-Reiters, z. B. um von "Über CamperLog" aus eine
 * Tour auf der Tourenliste zu starten. Bewusst ohne `restoreState` wie bei [navigateToTab]: Die
 * Tourenliste als Startziel wird nie aus dem Stapel entfernt, es gibt also nichts wiederherzustellen
 * - mit `restoreState` bleibt diese Navigation sonst wirkungslos, wenn der Touren-Reiter seit dem
 * App-Start noch nie durch einen Reiterwechsel verlassen wurde.
 */
internal fun NavController.navigateToToursTabRoot() {
    navigate(ToursRoute) {
        popUpTo(ToursRoute) { inclusive = false }
        launchSingleTop = true
    }
}

/**
 * Wie [navigateToToursTabRoot], kehrt aber erst zurück, wenn die Tourenliste tatsächlich die
 * aktuelle Zielroute ist, statt nur die Navigation ausgelöst zu haben: Ein direkt anschließend
 * gestarteter [GuideController] zeigt sonst seine Karte, bevor der Anker auf der Zielseite
 * überhaupt existiert.
 */
internal suspend fun NavController.navigateToToursTabRootAndAwait() {
    val alreadyThere = currentBackStackEntry?.destination?.hasRoute<ToursRoute>() == true
    navigateToToursTabRoot()
    if (!alreadyThere) currentBackStackEntryFlow.first { it.destination.hasRoute<ToursRoute>() }
}

/**
 * Das [ToursViewModel] der Startseite, damit Detail und Formular dort Snackbar-Meldungen auslösen.
 * Die Startseite liegt als Startziel immer unten im Back Stack.
 */
@Composable
internal fun NavController.toursViewModel(
    entry: NavBackStackEntry,
    repository: TourRepository,
    vehicles: VehicleRepository,
    stations: StationRepository,
    tracks: TrackRepository,
    checklistTemplates: ChecklistTemplateRepository,
    checklists: ChecklistRepository,
    checklistShortcutSettings: ChecklistShortcutSettings,
    tourCardSettings: TourCardSettings,
    countryLookup: CountryLookupRepository,
): ToursViewModel {
    val toursEntry = remember(entry) { getBackStackEntry<ToursRoute>() }
    val context = LocalContext.current
    return viewModel(viewModelStoreOwner = toursEntry) {
        ToursViewModel(
            repository,
            vehicles,
            stations,
            tracks,
            VehicleScopeSettings(context),
            checklistTemplates,
            checklists,
            checklistShortcutSettings,
            tourCardSettings,
            countryLookup,
            onTourFinished = { tourId -> TrackRecordingService.stopIfTracking(context, tourId) },
            onTourDeleted = { tourId -> TrackRecordingService.stopIfTracking(context, tourId) },
        )
    }
}

/**
 * Das [VehicleViewModel] des Fahrzeug-Reiters, damit das Reparaturformular dort die Löschmeldung
 * auslöst. [RepairEditRoute] liegt immer über [VehicleRoute] im Stapel, da nur von dort erreichbar.
 */
@Composable
internal fun NavController.vehicleViewModel(
    entry: NavBackStackEntry,
    vehicles: VehicleRepository,
    documents: VehicleDocumentRepository,
    checklists: ChecklistRepository,
    logbook: LogRepository,
): VehicleViewModel {
    val vehicleEntry = remember(entry) { getBackStackEntry<VehicleRoute>() }
    return viewModel(viewModelStoreOwner = vehicleEntry) { VehicleViewModel(vehicles, documents, checklists, logbook) }
}

/**
 * Das [TourDetailViewModel] der Tourdetailseite, damit das Stationsdetail dort die Löschmeldung
 * auslöst. [StationDetailRoute] liegt immer über [DetailRoute] im Stapel, da nur von dort erreichbar.
 */
@Composable
internal fun NavController.tourDetailViewModel(
    entry: NavBackStackEntry,
    tours: TourRepository,
    vehicles: VehicleRepository,
    stations: StationRepository,
    diaryEntries: DiaryEntryRepository,
    checklists: ChecklistRepository,
    checklistTemplates: ChecklistTemplateRepository,
    checklistShortcutSettings: ChecklistShortcutSettings,
    logbook: LogRepository,
    exchangeRates: ExchangeRateRepository,
    countryLookup: CountryLookupRepository,
    attachments: AttachmentRepository,
    attachmentFileStore: AttachmentFileStore,
    tracks: TrackRepository,
): TourDetailViewModel {
    val detailEntry = remember(entry) { getBackStackEntry<DetailRoute>() }
    val tourId = detailEntry.toRoute<DetailRoute>().tourId
    val context = LocalContext.current
    return viewModel(viewModelStoreOwner = detailEntry) {
        TourDetailViewModel(
            tours, vehicles, stations, diaryEntries, checklists, checklistTemplates, checklistShortcutSettings, logbook, exchangeRates, countryLookup, attachments, attachmentFileStore,
            AndroidTourExportFiles(context), tracks, tourId,
        )
    }
}

/**
 * Das [ChecklistTemplatesViewModel] der Vorlagenliste, damit das Vorlagenformular dort die
 * Löschmeldung auslöst. [ChecklistTemplateEditRoute] liegt immer über [ChecklistTemplatesRoute] im Stapel.
 */
@Composable
internal fun NavController.checklistTemplatesViewModel(
    entry: NavBackStackEntry,
    templates: ChecklistTemplateRepository,
): ChecklistTemplatesViewModel {
    val templatesEntry = remember(entry) { getBackStackEntry<ChecklistTemplatesRoute>() }
    return viewModel(viewModelStoreOwner = templatesEntry) { ChecklistTemplatesViewModel(templates) }
}

/**
 * Das [VehicleChecklistsViewModel] der fahrzeugbezogenen Checklistenliste, damit eine geöffnete
 * Checkliste ohne Tourbezug dort die Löschmeldung auslöst. [ChecklistRoute] liegt in diesem Fall
 * immer über [VehicleChecklistsRoute] im Stapel.
 */
@Composable
internal fun NavController.vehicleChecklistsViewModel(
    entry: NavBackStackEntry,
    checklists: ChecklistRepository,
    templates: ChecklistTemplateRepository,
    vehicleId: Long,
    shortcutSettings: ChecklistShortcutSettings,
): VehicleChecklistsViewModel {
    val listEntry = remember(entry) { getBackStackEntry<VehicleChecklistsRoute>() }
    return viewModel(viewModelStoreOwner = listEntry) { VehicleChecklistsViewModel(checklists, templates, vehicleId, shortcutSettings) }
}

/**
 * Das [StationsViewModel] des Stationen-Reiters, damit das Stationsdetail dort die Löschmeldung
 * auslöst, wenn es vom Stationen-Reiter aus geöffnet wurde ([StationDetailRoute.fromStationsTab]).
 */
@Composable
internal fun NavController.stationsViewModel(
    entry: NavBackStackEntry,
    stations: StationRepository,
    tours: TourRepository,
    vehicles: VehicleRepository,
): StationsViewModel {
    val stationsEntry = remember(entry) { getBackStackEntry<StationsRoute>() }
    val context = LocalContext.current
    return viewModel(viewModelStoreOwner = stationsEntry) {
        StationsViewModel(stations, tours, vehicles, VehicleScopeSettings(context), StationsWhatsNewSettings(context))
    }
}

/**
 * Das [StationDetailViewModel] der Stationsdetailseite, damit das Bearbeiten dort die Speichermeldung
 * auslöst. [StationEditRoute] liegt in diesem Fall immer über [StationDetailRoute] im Stapel.
 */
@Composable
internal fun NavController.stationDetailViewModel(
    entry: NavBackStackEntry,
    stations: StationRepository,
    tours: TourRepository,
    stationId: Long,
): StationDetailViewModel {
    val detailEntry = remember(entry) { getBackStackEntry<StationDetailRoute>() }
    return viewModel(viewModelStoreOwner = detailEntry) { StationDetailViewModel(stations, tours, stationId) }
}

/** Ob [T] irgendwo im aktuellen Stapel liegt; ein direkter Aufruf von [getBackStackEntry] würde sonst werfen. */
internal inline fun <reified T : Any> NavController.hasRoute(): Boolean =
    runCatching { getBackStackEntry<T>() }.isSuccess

/** Verlässt [entry] nur, solange er sichtbar ist; verhindert doppeltes Zurück bei schnellem Tippen. */
internal fun NavController.popFrom(entry: NavBackStackEntry) {
    if (entry.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) popBackStack()
}
