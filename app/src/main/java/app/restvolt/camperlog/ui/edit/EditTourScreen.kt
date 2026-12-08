package app.restvolt.camperlog.ui.edit

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.restvolt.camperlog.R
import app.restvolt.camperlog.domain.HomeLocation
import app.restvolt.camperlog.domain.HomeLocationRepository
import app.restvolt.camperlog.domain.TourField
import app.restvolt.camperlog.domain.TourType
import app.restvolt.camperlog.domain.Vehicle
import app.restvolt.camperlog.tracking.TrackRecordingService
import app.restvolt.camperlog.tracking.TrackRecordingSettings
import app.restvolt.camperlog.ui.BackTopBar
import app.restvolt.camperlog.ui.CollapsibleSection
import app.restvolt.camperlog.ui.DateField
import app.restvolt.camperlog.ui.EmptyHint
import app.restvolt.camperlog.ui.LabeledValue
import app.restvolt.camperlog.ui.InactiveFeatureButton
import app.restvolt.camperlog.ui.OptionalFeature
import app.restvolt.camperlog.ui.SectionCard
import app.restvolt.camperlog.ui.TimeField
import app.restvolt.camperlog.ui.guide.guideAnchor
import app.restvolt.camperlog.ui.labelRes
import app.restvolt.camperlog.ui.messageRes
import app.restvolt.camperlog.ui.settings.trackPermissions
import app.restvolt.camperlog.ui.vehicleDisplayName
import app.restvolt.camperlog.ui.vehicleMenuLabel
import java.time.LocalDate
import kotlinx.coroutines.launch

/**
 * Formular zum Anlegen und Bearbeiten einer Tour; jede Eingabe speichert sich implizit selbst.
 * [onDone] ist der einzige Ausstiegspunkt, für beide Fälle - siehe [EditTourViewModel].
 */
@Composable
fun EditTourScreen(
    viewModel: EditTourViewModel,
    trackSettings: TrackRecordingSettings,
    homeLocations: HomeLocationRepository,
    /**
     * Nur innerhalb der Pilot-Tour "Erste Tour anlegen" `true`: pausiert und setzt die geführte Tour
     * automatisch rund um die Standortberechtigungsabfrage fort, die beim Ankreuzen von "GPS-Track
     * aufzeichnen" erscheint (außerhalb der Pilot-Tour bleibt die Barriere dafür einfach bestehen).
     */
    requestTrackPermissionEarly: Boolean = false,
    /** Pausiert bzw. setzt eine laufende geführte Tour rund um die vorgezogene Berechtigungsabfrage fort. */
    onBeforeSystemDialog: () -> Unit = {},
    onAfterSystemDialog: () -> Unit = {},
    /** Bietet ein inline anlegbares Fahrzeug an; sichtbar, solange kein echtes (nicht als Demo markiertes) Fahrzeug existiert. */
    onAddVehicle: () -> Unit = {},
    onDone: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val trackPreferences by trackSettings.values.collectAsStateWithLifecycle()
    val homeLocationsList by homeLocations.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    var showLeaveDialog by rememberSaveable { mutableStateOf(false) }

    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    val context = LocalContext.current

    val trackPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (requestTrackPermissionEarly) onAfterSystemDialog()
        val tourId = state.tourId
        if (tourId != null && state.trackSwitch && TrackRecordingService.hasLocationPermission(context)) {
            TrackRecordingService.startForTour(context, tourId)
        }
    }

    // Startet bzw. stoppt die Aufzeichnung direkt beim Umschalten, gegen die schon beim Öffnen des
    // Formulars angelegte, echte Tour-id - kein Warten mehr auf einen expliziten Speichern-Erfolg.
    LaunchedEffect(state.trackSwitch) {
        val tourId = state.tourId ?: return@LaunchedEffect
        if (state.trackSwitch) {
            if (TrackRecordingService.hasLocationPermission(context)) {
                TrackRecordingService.startForTour(context, tourId)
            } else {
                if (requestTrackPermissionEarly) onBeforeSystemDialog()
                trackPermissionLauncher.launch(trackPermissions())
            }
        } else {
            TrackRecordingService.stopIfTracking(context, tourId)
        }
    }
    LaunchedEffect(state.saveFailed) {
        if (state.saveFailed) {
            snackbar.showSnackbar(resources.getString(R.string.edit_save_failed), withDismissAction = true)
            viewModel.onSaveFailureShown()
        }
    }
    LaunchedEffect(state.runningTourConflict) {
        // Für eine neue Tour zeigt das Formular den Hinweis dauerhaft inline an (siehe TourForm)
        // statt als vorbeiziehende Snackbar, da der Konflikt jederzeit wieder auftreten kann.
        if (state.runningTourConflict && !state.isNew) {
            snackbar.showSnackbar(resources.getString(R.string.edit_running_tour_conflict), withDismissAction = true)
            viewModel.onRunningTourConflictShown()
        }
    }

    val requestBack = {
        if (!state.isFinishing) {
            if (state.needsLeaveConfirmation()) {
                showLeaveDialog = true
            } else if (state.isNew) {
                scope.launch {
                    if (viewModel.discardDraft()) {
                        state.tourId?.let { TrackRecordingService.stopIfTracking(context, it) }
                        onDone()
                    }
                }
            } else {
                onDone()
            }
        }
    }
    val finish = {
        if (!state.isFinishing) scope.launch { if (viewModel.onFinish()) onDone() }
    }
    BackHandler(onBack = requestBack)

    Scaffold(
        topBar = {
            BackTopBar(
                title = stringResource(if (state.isNew) R.string.edit_title_new else R.string.edit_title_existing),
                onBack = requestBack,
                navigationIconModifier = if (state.isNew) Modifier.guideAnchor("edit.tour.back") else Modifier,
                actions = {
                    IconButton(onClick = finish, enabled = !state.isFinishing) {
                        Icon(
                            painterResource(R.drawable.ic_check),
                            contentDescription = stringResource(if (state.isNew) R.string.tour_finish_new else R.string.tour_finish_existing),
                        )
                    }
                },
            )
        },
        // Als bottomBar statt Overlay: Das Formular endet über der Snackbar, der untere Button bleibt frei.
        bottomBar = { SnackbarHost(snackbar, Modifier.navigationBarsPadding()) },
    ) { padding ->
        when {
            state.isLoading -> Unit
            state.notFound -> EmptyHint(stringResource(R.string.tour_not_found), Modifier.padding(padding))
            else -> TourForm(
                state = state,
                viewModel = viewModel,
                showTrackSwitch = state.isNew && state.input.endDate == null && trackPreferences.enabled,
                showTrackActivation = state.isNew && state.input.endDate == null && !trackPreferences.enabled,
                onEnableTrack = { trackSettings.enabled = true },
                showHomeSwitch = state.isNew && homeLocationsList.any { it.hasLocation },
                homeName = homeLocationsList.homeNameAt(state.input.startDate ?: LocalDate.now()),
                onAddVehicle = onAddVehicle,
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .imePadding(),
            )
        }
    }

    if (showLeaveDialog) {
        AlertDialog(
            onDismissRequest = { if (!state.isFinishing) showLeaveDialog = false },
            title = { Text(stringResource(R.string.tour_leave_title)) },
            text = { Text(stringResource(R.string.tour_leave_text)) },
            dismissButton = {
                TextButton(onClick = { showLeaveDialog = false }, enabled = !state.isFinishing) {
                    Text(stringResource(R.string.tour_cancel_leave))
                }
            },
            confirmButton = {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TextButton(onClick = {
                        scope.launch {
                            if (viewModel.discardDraft()) {
                                showLeaveDialog = false
                                state.tourId?.let { TrackRecordingService.stopIfTracking(context, it) }
                                onDone()
                            }
                        }
                    }, enabled = !state.isFinishing) { Text(stringResource(R.string.tour_discard_draft)) }
                    Button(onClick = {
                        scope.launch {
                            if (viewModel.keepDraft()) {
                                showLeaveDialog = false
                                onDone()
                            }
                        }
                    }, enabled = !state.isFinishing) { Text(stringResource(R.string.tour_keep_draft)) }
                }
            },
        )
    }
}

private val METRICS_FIELDS = setOf(TourField.TRAVEL_DAYS, TourField.OVERNIGHT_STAYS, TourField.DISTANCE_KM)

/**
 * Anzeigename der Zuhause-Station: die zu [date] gültige Adresse, sonst eine beliebige mit
 * Koordinate (z. B. solange noch kein Startdatum gewählt ist), sonst der Standardname.
 */
@Composable
private fun List<HomeLocation>.homeNameAt(date: LocalDate): String {
    val current = firstOrNull { it.hasLocation && it.isValidAt(date) } ?: firstOrNull(HomeLocation::hasLocation)
    return current?.name?.ifBlank { stringResource(R.string.home_location_default_name) } ?: stringResource(R.string.home_location_default_name)
}

/** Ob [date] innerhalb des Gültigkeitszeitraums dieser Adresse liegt - dieselbe Regel wie die Datenbankabfrage. */
private fun HomeLocation.isValidAt(date: LocalDate): Boolean =
    (validFrom == null || !validFrom.isAfter(date)) && (validTo == null || !validTo.isBefore(date))

@Composable
private fun TourForm(
    state: EditUiState,
    viewModel: EditTourViewModel,
    showTrackSwitch: Boolean,
    showTrackActivation: Boolean,
    onEnableTrack: () -> Unit,
    showHomeSwitch: Boolean,
    homeName: String,
    onAddVehicle: () -> Unit,
    modifier: Modifier,
) {
    val input = state.input
    val errors = state.errors.mapValues { (field, error) -> stringResource(error.messageRes(field)) }
    val change = viewModel::onInputChange
    val required = stringResource(R.string.edit_required)
    val now = stringResource(R.string.action_now)
    val focus = remember { TourField.entries.associateWith { FocusRequester() } }
    fun focusOf(field: TourField) = Modifier.focusRequester(focus.getValue(field))

    // Initial aufgeklappt, wenn der Abschnitt schon Inhalt hat; ein Fehler klappt ihn zusätzlich
    // reaktiv auf, auch nachträglich - siehe den Fokus-Sprung unten.
    var metricsOverride by rememberSaveable {
        mutableStateOf(input.travelDays.isNotBlank() || input.overnightStays.isNotBlank() || input.distanceKm.isNotBlank())
    }
    var costsOverride by rememberSaveable { mutableStateOf(input.costs.any { it.amount.isNotBlank() }) }
    var advancedOverride by rememberSaveable {
        mutableStateOf(input.slug.isNotBlank() || (state.showLegacyMapLink && input.mapLink.isNotBlank()))
    }
    val metricsExpanded = metricsOverride || state.errors.keys.any { it in METRICS_FIELDS }
    val costsExpanded = costsOverride || TourField.COST in state.errors
    val advancedExpanded = advancedOverride || TourField.MAP_LINK in state.errors

    LaunchedEffect(state.validationAttempt) {
        state.errors.keys.minByOrNull(TourField::ordinal)?.let { field ->
            val _ = runCatching { focus.getValue(field).requestFocus() }
        }
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            stringResource(R.string.tour_draft_notice),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (showTrackActivation) {
            InactiveFeatureButton(stringResource(R.string.edit_track_switch_title), OptionalFeature.TRACK, onEnableTrack)
        }
        if (state.isNew && state.runningTourConflict) {
            RunningTourConflictBanner()
        }
        SectionCard {
            SectionHeading(stringResource(R.string.edit_section_tour))
            val realVehicles = state.vehicles.filterNot { it.isDemo }
            when {
                realVehicles.size > 1 ->
                    VehicleField(realVehicles, input.vehicleId, viewModel::onVehicleChange, modifier = Modifier.guideAnchor("edit.tour.vehicle"))
                realVehicles.isEmpty() ->
                    VehicleCreateHint(onAddVehicle, modifier = Modifier.guideAnchor("edit.tour.vehicle.create"))
                else ->
                    LabeledValue(
                        stringResource(R.string.field_vehicle),
                        vehicleDisplayName(realVehicles.single()),
                        modifier = Modifier.guideAnchor("edit.tour.vehicle"),
                    )
            }
            FormTextField(
                label = stringResource(R.string.field_name),
                value = input.name,
                error = null,
                onValueChange = viewModel::onNameChange,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Next,
                ),
                modifier = Modifier.guideAnchor("edit.tour.name"),
            )
            FormTextField(
                label = stringResource(R.string.field_destination),
                value = input.destination,
                error = errors[TourField.DESTINATION],
                onValueChange = viewModel::onDestinationChange,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Next,
                ),
                modifier = focusOf(TourField.DESTINATION).guideAnchor("edit.tour.destination"),
            )
            ChoiceField(
                stringResource(R.string.field_tour_type),
                TourType.entries,
                input.tourType,
                TourType::labelRes,
                modifier = Modifier.guideAnchor("edit.tour.tourtype"),
            ) { value ->
                change { it.copy(tourType = value) }
            }
        }
        SectionCard(modifier = Modifier.guideAnchor("edit.tour.period")) {
            SectionHeading(stringResource(R.string.edit_section_period))
            DateField(
                stringResource(R.string.field_start_date),
                input.startDate,
                errors[TourField.START_DATE],
                viewModel::onStartDateChange,
                modifier = focusOf(TourField.START_DATE),
                hint = if (input.startDate == null) required else null,
                quickFillLabel = if (state.isNew && input.startDate == null) now else null,
                onQuickFill = if (state.isNew && input.startDate == null) { { viewModel.onStartNow() } } else null,
            )
            TimeField(stringResource(R.string.field_start_time), input.startTime) { time -> viewModel.onStartTimeChange(time) }
            DateField(
                stringResource(R.string.field_end_date),
                input.endDate,
                errors[TourField.END_DATE],
                viewModel::onEndDateChange,
                initialDate = input.startDate,
                minDate = input.startDate,
                modifier = focusOf(TourField.END_DATE),
                onClear = { viewModel.onEndDateChange(null) },
                hint = stringResource(R.string.edit_end_date_hint),
                quickFillLabel = if (input.endDate == null) now else null,
                onQuickFill = if (input.endDate == null) { { viewModel.onEndNow() } } else null,
            )
            if (input.endDate != null) {
                TimeField(stringResource(R.string.field_end_time), input.endTime) { time -> viewModel.onEndTimeChange(time) }
            }
            if (input.endDate == null) {
                val runningHint = state.isNew
                Text(
                    stringResource(if (runningHint) R.string.edit_new_tour_running_hint else R.string.tour_metrics_automatic_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (runningHint) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (input.endDate != null) {
            SectionCard {
                val metricsHint = stringResource(R.string.tour_metrics_editable_hint)
                CollapsibleSection(
                    title = stringResource(R.string.tour_metrics_title),
                    expanded = metricsExpanded,
                    onToggle = { metricsOverride = !metricsExpanded },
                    summary = metricsHint,
                ) {
                    Text(
                        metricsHint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    NumberField(
                        stringResource(R.string.field_travel_days),
                        input.travelDays,
                        errors[TourField.TRAVEL_DAYS],
                        focusOf(TourField.TRAVEL_DAYS),
                    ) { value -> change { it.copy(travelDays = value) } }
                    NumberField(
                        stringResource(R.string.field_overnight_stays),
                        input.overnightStays,
                        errors[TourField.OVERNIGHT_STAYS],
                        focusOf(TourField.OVERNIGHT_STAYS),
                    ) { value -> change { it.copy(overnightStays = value) } }
                    NumberField(
                        stringResource(R.string.field_distance),
                        input.distanceKm,
                        errors[TourField.DISTANCE_KM],
                        focusOf(TourField.DISTANCE_KM),
                    ) { value -> change { it.copy(distanceKm = value) } }
                }
            }
        }
        if (state.isNew && (showTrackSwitch || showHomeSwitch)) {
            SectionCard {
                SectionHeading(stringResource(R.string.edit_section_on_save))
                if (showTrackSwitch) {
                    CheckboxSettingRow(
                        title = stringResource(R.string.edit_track_switch_title),
                        supportingText = stringResource(R.string.edit_track_switch_support),
                        checked = state.trackSwitch,
                        onCheckedChange = viewModel::onTrackSwitchChange,
                        modifier = Modifier.guideAnchor("edit.tour.track.checkbox"),
                    )
                }
                if (showHomeSwitch) {
                    CheckboxSettingRow(
                        title = stringResource(if (input.endDate != null) R.string.edit_home_switch_title_both else R.string.edit_home_switch_title_start),
                        supportingText = stringResource(
                            if (input.endDate != null) R.string.edit_home_switch_support_both else R.string.edit_home_switch_support_start,
                            homeName,
                        ),
                        checked = state.homeSwitch,
                        onCheckedChange = viewModel::onHomeSwitchChange,
                        modifier = Modifier.guideAnchor("edit.tour.home.checkbox"),
                    )
                }
            }
        }
        SectionCard(modifier = Modifier.guideAnchor("edit.tour.other.costs")) {
            CollapsibleSection(
                title = stringResource(R.string.tour_section_other_costs),
                expanded = costsExpanded,
                onToggle = { costsOverride = !costsExpanded },
                summary = input.costs.filter { it.amount.isNotBlank() }
                    .joinToString(", ") { "${it.amount} ${it.currency.currencyCode}" }
                    .ifBlank { null },
            ) {
                CostFields(
                    costs = input.costs,
                    errors = state.costErrors,
                    focusRequester = focus.getValue(TourField.COST),
                    onAmountChange = viewModel::onCostAmountChange,
                    onCurrencyChange = viewModel::onCostCurrencyChange,
                    onAdd = viewModel::onAddCost,
                    onRemove = viewModel::onRemoveCost,
                )
            }
        }
        SectionCard(modifier = Modifier.guideAnchor("edit.tour.advanced")) {
            CollapsibleSection(
                title = stringResource(R.string.edit_section_advanced),
                expanded = advancedExpanded,
                onToggle = { advancedOverride = !advancedExpanded },
                summary = listOfNotNull(
                    input.slug.takeIf(String::isNotBlank),
                    input.mapLink.takeIf { state.showLegacyMapLink && it.isNotBlank() },
                ).joinToString(" · ").ifBlank { null },
            ) {
                FormTextField(
                    label = stringResource(R.string.field_slug),
                    value = input.slug,
                    error = null,
                    onValueChange = viewModel::onSlugChange,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        imeAction = ImeAction.Next,
                    ),
                    hint = stringResource(R.string.edit_slug_hint),
                )
                if (state.showLegacyMapLink) {
                    FormTextField(
                        label = stringResource(R.string.field_map_link),
                        value = input.mapLink,
                        error = errors[TourField.MAP_LINK],
                        onValueChange = { value -> change { it.copy(mapLink = value) } },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                        placeholder = stringResource(R.string.edit_map_link_placeholder),
                        modifier = focusOf(TourField.MAP_LINK),
                    )
                }
            }
        }
        SectionCard {
            FormTextField(
                label = stringResource(R.string.field_notes),
                value = input.notes,
                error = null,
                onValueChange = { value -> change { it.copy(notes = value) } },
                singleLine = false,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
        }
        if (errors.isNotEmpty()) {
            // Nennt die betroffenen Felder; ändert sich die Liste, sagt TalkBack sie erneut an.
            val fields = errors.keys.sortedBy(TourField::ordinal).map { stringResource(it.labelRes) }
            Text(
                stringResource(R.string.edit_check_fields, fields.joinToString(", ")),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

/**
 * Nicht blockierender Hinweis für eine neue Tour: Das gewählte Fahrzeug hat (noch) eine laufende
 * Tour, daher speichert sich diese Eingabe gerade nicht als zweite laufende Tour - der Nutzer kann
 * trotzdem weiter tippen, der Hinweis verschwindet automatisch, sobald der Konflikt sich auflöst.
 */
@Composable
private fun RunningTourConflictBanner() {
    Card(
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_warning), contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
            Spacer(Modifier.width(12.dp))
            Text(
                stringResource(R.string.edit_running_tour_conflict),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
        }
    }
}

/** Überschrift einer nicht aufklappbaren Formulargruppe, z. B. "Tour" oder "Zeitraum". */
@Composable
private fun SectionHeading(text: String) {
    Text(
        text,
        modifier = Modifier.semantics { heading() },
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun FormTextField(
    label: String,
    value: String,
    error: String?,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    keyboardOptions: KeyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
    singleLine: Boolean = true,
    placeholder: String? = null,
    hint: String? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        isError = error != null,
        supportingText = (error ?: hint)?.let { { Text(it) } },
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 3,
        keyboardOptions = keyboardOptions,
        shape = MaterialTheme.shapes.medium,
    )
}

/**
 * Formularoption mit Checkbox statt Schalter: Anders als ein Schalter wirkt sie erst beim Speichern
 * des Formulars, nicht sofort (siehe Material-Konvention für Schalter vs. Checkbox).
 */
@Composable
private fun CheckboxSettingRow(
    title: String,
    supportingText: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onCheckedChange)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 16.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(supportingText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Checkbox(checked = checked, onCheckedChange = null)
    }
}

/** Hinweis statt Fahrzeugauswahl, solange noch kein echtes Fahrzeug existiert; [onAdd] legt eines inline an. */
@Composable
private fun VehicleCreateHint(onAdd: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(R.string.edit_vehicle_create_hint),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onClick = onAdd) { Text(stringResource(R.string.vehicles_add)) }
    }
}

/** Fahrzeugauswahl des Formulars; wird nur bei mehr als einem echten Fahrzeug angezeigt. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VehicleField(vehicles: List<Vehicle>, selectedId: Long, onSelect: (Long) -> Unit, modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(false) }
    val selected = vehicles.firstOrNull { it.id == selectedId } ?: vehicles.first()

    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }, modifier = modifier) {
        OutlinedTextField(
            value = vehicleDisplayName(selected),
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.field_vehicle)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            vehicles.forEach { vehicle ->
                DropdownMenuItem(
                    text = { Text(vehicleMenuLabel(vehicle)) },
                    onClick = {
                        expanded = false
                        onSelect(vehicle.id)
                    },
                )
            }
        }
    }
}

@Composable
private fun NumberField(
    label: String,
    value: String,
    error: String?,
    modifier: Modifier,
    onValueChange: (String) -> Unit,
) {
    FormTextField(
        label = label,
        value = value,
        error = error,
        onValueChange = onValueChange,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> ChoiceField(
    label: String,
    options: List<T>,
    selected: T,
    optionLabel: (T) -> Int,
    modifier: Modifier = Modifier,
    onSelect: (T) -> Unit,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // Die Überschrift steckt in jeder Option (siehe unten), sonst liest TalkBack sie doppelt.
        Text(
            label,
            modifier = Modifier.clearAndSetSemantics {},
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, option ->
                val text = stringResource(optionLabel(option))
                val description = stringResource(R.string.edit_choice_option, label, text)
                SegmentedButton(
                    selected = option == selected,
                    onClick = { onSelect(option) },
                    shape = SegmentedButtonDefaults.itemShape(index, options.size),
                    // Kräftige Füllung plus Standard-Häkchen: Auswahl ist nicht nur am Farbton erkennbar.
                    colors = SegmentedButtonDefaults.colors(
                        activeContainerColor = MaterialTheme.colorScheme.primary,
                        activeContentColor = MaterialTheme.colorScheme.onPrimary,
                        activeBorderColor = MaterialTheme.colorScheme.primary,
                    ),
                    modifier = Modifier.semantics { contentDescription = description },
                ) {
                    Text(text, textAlign = TextAlign.Center)
                }
            }
        }
    }
}
