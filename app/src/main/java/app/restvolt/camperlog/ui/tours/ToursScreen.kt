package app.restvolt.camperlog.ui.tours

import android.content.res.Resources
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.restvolt.camperlog.R
import app.restvolt.camperlog.domain.ChecklistTemplate
import app.restvolt.camperlog.domain.LogType
import app.restvolt.camperlog.domain.Tour
import app.restvolt.camperlog.domain.Vehicle
import app.restvolt.camperlog.domain.countryDisplayName
import app.restvolt.camperlog.domain.displayTitle
import app.restvolt.camperlog.domain.formatAmounts
import app.restvolt.camperlog.domain.formatDate
import app.restvolt.camperlog.domain.perNight
import app.restvolt.camperlog.domain.period
import app.restvolt.camperlog.domain.travelDaysBetween
import app.restvolt.camperlog.ui.EmptyHint
import app.restvolt.camperlog.ui.FinishTourDialog
import app.restvolt.camperlog.ui.TabTopBar
import app.restvolt.camperlog.ui.announceChanges
import app.restvolt.camperlog.ui.guide.guideAnchor
import app.restvolt.camperlog.ui.VehicleSwitcherTitle
import app.restvolt.camperlog.ui.currentLocale
import app.restvolt.camperlog.ui.iconRes
import app.restvolt.camperlog.ui.labelRes
import app.restvolt.camperlog.ui.logbook.LogTileState
import app.restvolt.camperlog.ui.logbook.LogbookMessage
import app.restvolt.camperlog.ui.logbook.LogbookViewModel
import app.restvolt.camperlog.ui.vehicleDisplayName
import java.time.LocalDate
import java.util.Locale

/** Startseite: Tourenliste mit Suche, Jahresfilter und Einstieg in Eingabe, Übersicht und Datenverwaltung. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToursScreen(
    viewModel: ToursViewModel,
    logbookViewModel: LogbookViewModel,
    onAddTour: () -> Unit,
    onAddStation: () -> Unit,
    onImportBackup: () -> Unit,
    onOpenOverview: (Long?) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenData: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTour: (Long) -> Unit,
    onOpenVehicles: () -> Unit,
    onOpenChecklist: (Long, Long) -> Unit,
    bottomBar: @Composable () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    val locale = currentLocale()
    val snackbar = remember { SnackbarHostState() }
    val message by viewModel.message.collectAsStateWithLifecycle()
    val logbookState by logbookViewModel.uiState.collectAsStateWithLifecycle()
    val logbookMessage by logbookViewModel.message.collectAsStateWithLifecycle()
    val finishingTourId by viewModel.finishingTourId.collectAsStateWithLifecycle()
    val startedChecklistId by viewModel.startedChecklistId.collectAsStateWithLifecycle()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    var finishTourId by rememberSaveable { mutableStateOf<Long?>(null) }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            ToursTopBar(
                scrollBehavior = scrollBehavior,
                vehicles = state.vehicles,
                currentVehicleId = state.currentVehicleId,
                showAllVehicles = state.showAllVehicles,
                onSelectVehicle = viewModel::onSelectVehicle,
                onSelectAllVehicles = viewModel::onSelectAllVehicles,
                onOpenVehicles = onOpenVehicles,
                onOpenOverview = { onOpenOverview(if (state.showAllVehicles) null else state.currentVehicleId) },
                onOpenSearch = onOpenSearch,
                onOpenData = onOpenData,
                onOpenSettings = onOpenSettings,
            )
        },
        bottomBar = bottomBar,
        floatingActionButton = {
            // Content-Überladung statt text/icon: Letztere blendet den Text per
            // clearAndSetSemantics aus, dann hätte der FAB für TalkBack keinen Namen.
            ExtendedFloatingActionButton(onClick = onAddTour, modifier = Modifier.guideAnchor("tours.fab.add")) {
                Icon(painterResource(R.drawable.ic_add), contentDescription = null)
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.tours_new))
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding() + 8.dp,
                // Platz unter der letzten Karte, damit der FAB sie nicht verdeckt.
                bottom = padding.calculateBottomPadding() + 96.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (logbookState.tiles.isNotEmpty()) {
                item {
                    LogbookQuickAccessRow(logbookState.tiles, onRecordToday = logbookViewModel::recordToday)
                }
            }
            if (state.pinnedTemplates.isNotEmpty()) {
                item {
                    PinnedChecklistsRow(state.pinnedTemplates, onStart = viewModel::startPinnedChecklist)
                }
            }
            if (state.hasAnyTour) {
                item {
                    SearchField(state.query, viewModel::onQueryChange)
                }
                item {
                    YearFilter(state.years, state.selectedYear, viewModel::onYearSelected)
                }
            }
            when {
                state.isLoading -> Unit
                !state.hasAnyTour -> item {
                    app.restvolt.camperlog.ui.SectionCard {
                        Text(stringResource(R.string.tours_empty_start), style = MaterialTheme.typography.bodyLarge)
                        androidx.compose.material3.Button(onClick = onAddTour) { Text(stringResource(R.string.tours_start)) }
                        androidx.compose.material3.OutlinedButton(onClick = onAddStation) { Text(stringResource(R.string.station_without_tour)) }
                        androidx.compose.material3.TextButton(onClick = onImportBackup) { Text(stringResource(R.string.data_import_title)) }
                    }
                }
                state.tours.isEmpty() -> item { EmptyHint(stringResource(R.string.tours_no_match), Modifier.announceChanges()) }
                else -> items(state.tours, key = Tour::id) { tour ->
                    val vehicleName = if (state.showAllVehicles) {
                        vehicleDisplayName(state.vehicles.firstOrNull { it.id == tour.vehicleId })
                    } else {
                        null
                    }
                    TourCard(
                        tour = tour,
                        vehicleName = vehicleName,
                        stationCount = state.stationCounts[tour.id] ?: 0,
                        metrics = state.cardMetrics,
                        stats = state.cardStats[tour.id] ?: TourCardStats(),
                        finishing = finishingTourId == tour.id,
                        onClick = { onOpenTour(tour.id) },
                        onFinish = { finishTourId = tour.id },
                    )
                }
            }
        }
    }

    // Die Meldung gilt erst nach vollständiger Anzeige als erledigt; wer die Liste währenddessen
    // verlässt, sieht sie bei der Rückkehr erneut und kann das Löschen noch rückgängig machen.
    LaunchedEffect(message) {
        val current = message ?: return@LaunchedEffect
        when (current) {
            is ToursMessage.Deleted -> {
                val result = snackbar.showSnackbar(
                    message = resources.getString(R.string.tours_deleted, current.tour.displayTitle(resources.getString(R.string.detail_fallback_title))),
                    actionLabel = resources.getString(R.string.tours_undo),
                    withDismissAction = true,
                    duration = SnackbarDuration.Long,
                )
                if (result == SnackbarResult.ActionPerformed) viewModel.undoDelete(current)
            }
            ToursMessage.Saved -> snackbar.showSnackbar(resources.getString(R.string.tours_saved))
            ToursMessage.Finished -> snackbar.showSnackbar(resources.getString(R.string.tour_finished))
            is ToursMessage.Failed -> snackbar.showSnackbar(resources.getString(current.text), withDismissAction = true)
        }
        viewModel.onMessageShown(current)
    }

    // Dieselbe Rückmeldung wie auf dem Bordbuch-Screen, da beide Screens dasselbe LogbookViewModel
    // teilen; wer die Tourenliste zwischendurch verlässt, sieht sie bei der Rückkehr erneut.
    LaunchedEffect(logbookMessage) {
        val current = logbookMessage ?: return@LaunchedEffect
        when (current) {
            is LogbookMessage.Recorded -> {
                val typeLabel = resources.getString(current.entry.type.labelRes)
                val text = if (current.wasToday) {
                    resources.getString(R.string.logbook_recorded_today, typeLabel)
                } else {
                    resources.getString(R.string.logbook_recorded_on, typeLabel, formatDate(current.entry.date, locale))
                }
                val result = snackbar.showSnackbar(
                    message = if (current.entry.stationId != null) resources.getString(R.string.logbook_recorded_with_station, text) else text,
                    actionLabel = resources.getString(R.string.action_undo),
                    withDismissAction = true,
                    duration = SnackbarDuration.Long,
                )
                if (result == SnackbarResult.ActionPerformed) logbookViewModel.undoRecord(current.entry)
            }
            is LogbookMessage.Failed -> snackbar.showSnackbar(resources.getString(current.text), withDismissAction = true)
        }
        logbookViewModel.onMessageShown(current)
    }

    LaunchedEffect(startedChecklistId) {
        val id = startedChecklistId ?: return@LaunchedEffect
        onOpenChecklist(id, state.currentVehicleId)
        viewModel.onChecklistStartHandled()
    }

    val finishTour = state.tours.firstOrNull { it.id == finishTourId && it.endDate == null }
    if (finishTour != null) {
        FinishTourDialog(
            tourStart = finishTour.startDate,
            today = java.time.LocalDate.now(),
            onConfirm = {
                finishTourId = null
                viewModel.finish(finishTour, it)
            },
            onDismiss = { finishTourId = null },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ToursTopBar(
    scrollBehavior: TopAppBarScrollBehavior,
    vehicles: List<Vehicle>,
    currentVehicleId: Long,
    showAllVehicles: Boolean,
    onSelectVehicle: (Long) -> Unit,
    onSelectAllVehicles: () -> Unit,
    onOpenVehicles: () -> Unit,
    onOpenOverview: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenData: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    TabTopBar(
        titleContent = {
            VehicleSwitcherTitle(
                vehicles = vehicles,
                currentVehicleId = currentVehicleId,
                title = stringResource(R.string.tours_title),
                showAllVehiclesOption = true,
                allVehiclesSelected = showAllVehicles,
                onSelectVehicle = onSelectVehicle,
                onSelectAllVehicles = onSelectAllVehicles,
                onManageVehicles = onOpenVehicles,
            )
        },
        onOpenOverview = onOpenOverview,
        onOpenSearch = onOpenSearch,
        onOpenData = onOpenData,
        onOpenSettings = onOpenSettings,
        scrollBehavior = scrollBehavior,
    )
}

@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.tours_search)) },
        leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        shape = MaterialTheme.shapes.medium,
    )
}

/**
 * Schnellzugriffsreihe der Bordbuch-"Heute"-Kacheln, damit Kassette/Grauwasser/Heizung ohne Wechsel
 * in den Tools-Reiter erfasst werden; fachlich identisch zu den Kacheln auf dem Bordbuch-Screen.
 */
@Composable
private fun LogbookQuickAccessRow(tiles: List<LogTileState>, onRecordToday: (LogType) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(tiles, key = { it.type }) { tile ->
            val recordLabel = stringResource(R.string.logbook_quick_record_today_cd, stringResource(tile.type.labelRes))
            AssistChip(
                onClick = { onRecordToday(tile.type) },
                label = { Text(stringResource(tile.type.labelRes)) },
                leadingIcon = { Icon(painterResource(tile.type.iconRes), contentDescription = null) },
                modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = recordLabel },
            )
        }
    }
}

/** Schnellstart-Reihe der angepinnten Checklisten-Vorlagen; bei vielen Einträgen horizontal scrollbar statt umzubrechen. */
@Composable
private fun PinnedChecklistsRow(templates: List<ChecklistTemplate>, onStart: (ChecklistTemplate) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(templates, key = ChecklistTemplate::id) { template ->
            val startLabel = stringResource(R.string.tours_pinned_checklist_start_cd, template.name)
            AssistChip(
                onClick = { onStart(template) },
                label = { Text(template.name) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_checklist), contentDescription = null) },
                modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = startLabel },
            )
        }
    }
}

@Composable
private fun YearFilter(years: List<Int>, selected: Int?, onSelect: (Int?) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            FilterChip(selected = selected == null, onClick = { onSelect(null) }, label = { Text(stringResource(R.string.tours_all_years)) })
        }
        items(years) { year ->
            FilterChip(
                selected = selected == year,
                onClick = { onSelect(if (selected == year) null else year) },
                label = { Text(year.toString()) },
            )
        }
    }
}

/**
 * Baut die Kennzahlenzeile einer Tourkarte aus [metrics]; Felder ohne Wert (z. B. 0 Stationen) fallen weg.
 *
 * @param resources Quelle der Texte
 * @param locale Gerätesprache für Beträge und Ländernamen
 * @param metrics gewählte Felder in Anzeigereihenfolge
 * @param tour die Tour der Karte
 * @param vehicleName Fahrzeugname, nur in der Ansicht aller Fahrzeuge
 * @param stationCount Anzahl der Stationen der Tour
 * @param travelDays Reisetage, bei laufenden Touren live berechnet
 * @param stats aus den Stationen abgeleitete Zusatzkennzahlen
 * @return die Felder mit Wert, getrennt durch " · "; leer, wenn keines einen Wert hat
 */
internal fun tourCardMetricsLine(
    resources: Resources,
    locale: Locale,
    metrics: List<TourCardMetric>,
    tour: Tour,
    vehicleName: String?,
    stationCount: Int,
    travelDays: Int,
    stats: TourCardStats,
): String = metrics.mapNotNull { metric ->
    when (metric) {
        TourCardMetric.TRAVEL_DAYS -> resources.getQuantityString(R.plurals.share_travel_days, travelDays, travelDays)
        TourCardMetric.STATIONS -> stationCount.takeIf { it > 0 }
            ?.let { resources.getQuantityString(R.plurals.tours_row_station_count, it, it) }
        TourCardMetric.VEHICLE -> vehicleName
        TourCardMetric.NIGHTS -> stats.nights.takeIf { it > 0 }
            ?.let { resources.getQuantityString(R.plurals.share_overnight_stays, it, it) }
        TourCardMetric.DISTANCE -> tour.distanceKm.takeIf { it > 0 }?.let { resources.getString(R.string.distance_km, it) }
        TourCardMetric.TOTAL_COST -> stats.costs.takeIf { it.isNotEmpty() }
            ?.let { resources.getString(R.string.tours_card_total_cost, formatAmounts(it, locale)) }
        TourCardMetric.COST_PER_NIGHT -> perNight(stats.costs, stats.nights)
            ?.let { resources.getString(R.string.tours_card_cost_per_night, formatAmounts(listOf(it), locale)) }
        TourCardMetric.COUNTRIES -> stats.countries.takeIf { it.isNotEmpty() }
            ?.map { countryDisplayName(it, locale) }?.sorted()?.joinToString(", ")
        TourCardMetric.TOUR_TYPE -> resources.getString(tour.tourType.labelRes)
    }
}.joinToString(" · ")

@Composable
private fun TourCard(
    tour: Tour,
    vehicleName: String?,
    stationCount: Int,
    metrics: List<TourCardMetric>,
    stats: TourCardStats,
    finishing: Boolean,
    onClick: () -> Unit,
    onFinish: () -> Unit,
) {
    val running = tour.endDate == null
    // Dieselbe Hervorhebung wie die globale TrackRecordingBar, damit "läuft gerade" app-weit eine Farbe hat.
    val metaColor = if (running) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = if (running) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = stringResource(R.string.tours_open_details), onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    tour.displayTitle(stringResource(R.string.detail_fallback_title)),
                    modifier = Modifier.weight(1f, fill = false),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (tour.isDemo) {
                    Spacer(Modifier.width(8.dp))
                    Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.tertiaryContainer) {
                        Text(
                            stringResource(R.string.tour_demo_badge),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                }
            }
            val periodText = if (running) {
                stringResource(R.string.tours_running_since, formatDate(tour.startDate, currentLocale()))
            } else {
                tour.period(currentLocale())
            }
            Text(
                periodText,
                style = MaterialTheme.typography.bodyMedium,
                color = metaColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            // Für laufende Touren live berechnet statt des gespeicherten Werts, der bei neuen Touren 0 ist.
            val travelDays = if (running) {
                travelDaysBetween(tour.startDate, LocalDate.now()).toInt().coerceAtLeast(1)
            } else {
                tour.travelDays
            }
            val resources = LocalResources.current
            val locale = currentLocale()
            val metricsLine = tourCardMetricsLine(resources, locale, metrics, tour, vehicleName, stationCount, travelDays, stats)
            if (metricsLine.isNotEmpty()) {
                Text(
                    metricsLine,
                    style = MaterialTheme.typography.bodyMedium,
                    color = metaColor,
                    maxLines = if (metrics.size >= MAX_TOUR_CARD_METRICS) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (running) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onFinish, enabled = !finishing) {
                        Text(stringResource(R.string.tour_finish))
                    }
                }
            }
        }
    }
}
