package app.restvolt.camperlog.ui.edit

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.restvolt.camperlog.R
import app.restvolt.camperlog.ui.FormSection
import app.restvolt.camperlog.ui.InactiveFeatureButton
import app.restvolt.camperlog.ui.OptionalFeature
import app.restvolt.camperlog.data.AttachmentFileStore
import app.restvolt.camperlog.domain.AttachmentOwnerType
import app.restvolt.camperlog.domain.AttachmentRepository
import app.restvolt.camperlog.domain.BoardType
import app.restvolt.camperlog.domain.CoordinateSource
import app.restvolt.camperlog.domain.displayTitle
import app.restvolt.camperlog.domain.ElectricityBilling
import app.restvolt.camperlog.domain.fuelServicesFor
import app.restvolt.camperlog.domain.LocationFix
import app.restvolt.camperlog.domain.LodgingAmenity
import app.restvolt.camperlog.domain.LteQuality
import app.restvolt.camperlog.domain.PitchSlope
import app.restvolt.camperlog.domain.SUPPLY_SERVICES
import app.restvolt.camperlog.domain.SiteKind
import app.restvolt.camperlog.domain.PaymentMethodRepository
import app.restvolt.camperlog.domain.StationField
import app.restvolt.camperlog.domain.StationInput
import app.restvolt.camperlog.domain.StationService
import app.restvolt.camperlog.domain.StationType
import app.restvolt.camperlog.domain.SYNCED_SERVICE_LOG_TYPES
import app.restvolt.camperlog.domain.Tour
import app.restvolt.camperlog.domain.Vehicle
import app.restvolt.camperlog.domain.allowedServices
import app.restvolt.camperlog.domain.electricityPreview
import app.restvolt.camperlog.domain.formatAmount
import app.restvolt.camperlog.domain.formatCoordinates
import app.restvolt.camperlog.domain.isApproximateFix
import app.restvolt.camperlog.domain.ParsedLocation
import app.restvolt.camperlog.domain.parseLocationText
import app.restvolt.camperlog.domain.period
import app.restvolt.camperlog.share.openAppDetailsSettings
import app.restvolt.camperlog.ui.BackTopBar
import app.restvolt.camperlog.ui.CollapsibleSection
import app.restvolt.camperlog.ui.CurrencyPicker
import app.restvolt.camperlog.ui.DateField
import app.restvolt.camperlog.ui.EmptyHint
import app.restvolt.camperlog.ui.LeaveDraftDialog
import app.restvolt.camperlog.ui.LocationCaptureSection
import app.restvolt.camperlog.ui.PaymentMethodChips
import app.restvolt.camperlog.ui.SectionCard
import app.restvolt.camperlog.ui.SectionHeading
import app.restvolt.camperlog.ui.TimeField
import app.restvolt.camperlog.ui.WeatherFetchRow
import app.restvolt.camperlog.ui.WeatherRefreshRow
import app.restvolt.camperlog.ui.WeatherSummary
import app.restvolt.camperlog.ui.announceChanges
import app.restvolt.camperlog.ui.attachments.AndroidAttachmentPickers
import app.restvolt.camperlog.ui.attachments.AttachmentPickers
import app.restvolt.camperlog.ui.attachments.PhotoAttachmentsSection
import app.restvolt.camperlog.ui.coordinatesContentDescription
import app.restvolt.camperlog.ui.currentLocale
import app.restvolt.camperlog.ui.guide.guideAnchor
import app.restvolt.camperlog.ui.iconRes
import app.restvolt.camperlog.ui.labelRes
import app.restvolt.camperlog.ui.locationFixSummary
import app.restvolt.camperlog.ui.messageRes
import app.restvolt.camperlog.ui.settings.LocationSettings
import app.restvolt.camperlog.ui.settings.WeatherSettings
import app.restvolt.camperlog.ui.theme.HeartRed
import app.restvolt.camperlog.ui.vehicleDisplayName
import app.restvolt.camperlog.ui.yesNoRes
import java.time.LocalDate
import java.util.Currency
import kotlinx.coroutines.launch

/**
 * Formular zum Anlegen und Bearbeiten einer Station; jede Eingabe speichert sich implizit selbst.
 * [onDone] ist der einzige Ausstiegspunkt, für beide Fälle - siehe [EditStationViewModel].
 */
@Composable
fun EditStationScreen(
    viewModel: EditStationViewModel,
    locationSettings: LocationSettings,
    weatherSettings: WeatherSettings,
    attachments: AttachmentRepository,
    attachmentFileStore: AttachmentFileStore,
    attachmentPickers: AttachmentPickers = AndroidAttachmentPickers,
    paymentMethods: PaymentMethodRepository? = null,
    onDone: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val paymentMethodSuggestions = paymentMethods?.methods?.collectAsStateWithLifecycle()?.value.orEmpty()
    val locationEnabled by locationSettings.values.collectAsStateWithLifecycle()
    val weatherEnabled by weatherSettings.values.collectAsStateWithLifecycle()
    var showLeaveDialog by rememberSaveable { mutableStateOf(false) }

    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current

    LaunchedEffect(state.saveFailed) {
        if (state.saveFailed) {
            snackbar.showSnackbar(resources.getString(R.string.station_edit_save_failed), withDismissAction = true)
            viewModel.onSaveFailureShown()
        }
    }

    val requestBack = {
        if (!state.isFinishing) {
            if (state.needsLeaveConfirmation()) showLeaveDialog = true else onDone()
        }
    }
    val finish = {
        if (!state.isFinishing) scope.launch { if (viewModel.onFinish()) onDone() }
    }
    BackHandler(onBack = requestBack)

    Scaffold(
        topBar = {
            BackTopBar(
                title = stringResource(if (state.isNew) R.string.station_edit_title_new else R.string.station_edit_title_existing),
                onBack = requestBack,
                navigationIconModifier = if (state.isNew) Modifier.guideAnchor("edit.station.back") else Modifier,
                actions = {
                    IconButton(onClick = finish, enabled = !state.isFinishing) {
                        Icon(painterResource(R.drawable.ic_check), contentDescription = stringResource(R.string.action_save))
                    }
                },
            )
        },
        bottomBar = { SnackbarHost(snackbar, Modifier.navigationBarsPadding()) },
    ) { padding ->
        when {
            state.isLoading -> Unit
            state.notFound -> EmptyHint(stringResource(R.string.station_not_found), Modifier.padding(padding))
            else -> StationForm(
                state = state,
                viewModel = viewModel,
                locationEnabled = locationEnabled,
                locationSettings = locationSettings,
                weatherEnabled = weatherEnabled,
                onEnableWeather = { weatherSettings.enabled = true },
                attachments = attachments,
                attachmentFileStore = attachmentFileStore,
                attachmentPickers = attachmentPickers,
                paymentMethodSuggestions = paymentMethodSuggestions,
                snackbarHostState = snackbar,
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .imePadding(),
            )
        }
    }

    if (showLeaveDialog) {
        LeaveDraftDialog(
            onCancel = { showLeaveDialog = false },
            onDiscard = {
                showLeaveDialog = false
                viewModel.onDiscardConfirmed()
                onDone()
            },
            onKeep = {
                showLeaveDialog = false
                onDone()
            },
        )
    }
}

@Composable
private fun StationForm(
    state: StationEditUiState,
    viewModel: EditStationViewModel,
    locationEnabled: Boolean,
    locationSettings: LocationSettings,
    weatherEnabled: Boolean,
    onEnableWeather: () -> Unit,
    attachments: AttachmentRepository,
    attachmentFileStore: AttachmentFileStore,
    attachmentPickers: AttachmentPickers,
    paymentMethodSuggestions: List<String>,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier,
) {
    val input = state.input
    // Kostenzeilen-Fehler brauchen die Währung der jeweiligen Zeile und werden gesondert über state.costErrors gerendert.
    val errors = state.errors.filterKeys { it != StationField.COST }.mapValues { (field, error) -> stringResource(error.messageRes(field)) }
    val change = viewModel::onInputChange
    val required = stringResource(R.string.edit_required)
    val locale = currentLocale()

    val coordinatesFocus = remember { FocusRequester() }
    val focus = remember {
        mapOf(
            StationField.DATE to FocusRequester(),
            StationField.COORDINATES to coordinatesFocus,
            StationField.MAP_LINK to coordinatesFocus,
            StationField.NIGHTS to FocusRequester(),
            StationField.NAME to FocusRequester(),
            StationField.PLACE to FocusRequester(),
            StationField.NOTES to FocusRequester(),
            StationField.TOLL_COUNTRY to FocusRequester(),
            StationField.TOLL_VALID_UNTIL to FocusRequester(),
            StationField.PAYMENT_METHOD to FocusRequester(),
            StationField.FERRY_BOOKING_REFERENCE to FocusRequester(),
            StationField.COST to FocusRequester(),
            StationField.WIFI_COST to FocusRequester(),
            StationField.ODOMETER_KM to FocusRequester(),
            StationField.MANUAL_TEMPERATURE to FocusRequester(),
            StationField.LINK to FocusRequester(),
        )
    }
    fun focusOf(field: StationField) = Modifier.focusRequester(focus.getValue(field))

    val selectedTour = state.tours.firstOrNull { it.id == input.tourId }
    val toursOfVehicle = state.tours.filter { it.vehicleId == input.vehicleId }.sortedByDescending { it.startDate }
    val dateWarning = input.date?.let { date ->
        selectedTour?.takeIf { date < it.startDate || (it.endDate != null && date > it.endDate) }
            ?.let { stringResource(R.string.station_date_outside_tour, it.period(locale)) }
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SectionCard {
            TypeField(input.type, viewModel::onTypeChange, modifier = Modifier.guideAnchor("station.type"))
            FormTextField(
                label = stringResource(R.string.field_name),
                value = input.name,
                error = null,
                onValueChange = { value -> change { it.copy(name = value) } },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
                modifier = focusOf(StationField.NAME),
            )
            DateField(
                stringResource(R.string.field_date),
                input.date,
                errors[StationField.DATE],
                { date -> change { it.copy(date = date) } },
                modifier = focusOf(StationField.DATE),
                initialDate = LocalDate.now(),
                hint = dateWarning ?: required,
            )
            TimeField(stringResource(R.string.field_time), input.time) { time -> change { it.copy(time = time) } }
            TourField(toursOfVehicle, input.tourId, viewModel::onTourChange)
            if (state.vehicles.size > 1 && input.tourId == null) {
                VehicleField(state.vehicles, input.vehicleId) { id -> change { it.copy(vehicleId = id) } }
            }
        }
        var revealCoordinates by rememberSaveable { mutableStateOf(input.locationText.isNotBlank()) }
        var showPlaceSearch by rememberSaveable { mutableStateOf(false) }
        SectionCard {
            FormTextField(
                label = stringResource(R.string.field_place),
                value = input.place,
                error = null,
                onValueChange = { value -> change { it.copy(place = value) } },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                modifier = focusOf(StationField.PLACE),
            )
            if (locationEnabled) {
                if (input.coordinateSource == CoordinateSource.GPS && input.latitude != null && input.longitude != null) {
                    GpsSuccessRow(
                        fix = LocationFix(input.latitude, input.longitude, input.accuracyM),
                        locationSettings = locationSettings,
                        onRemove = viewModel::onRemoveGpsCoordinates,
                    )
                } else {
                    LocationCaptureSection(
                        controller = viewModel.locationCapture,
                        buttonLabel = stringResource(R.string.location_use_current_button),
                        onEnterManually = { revealCoordinates = true },
                    )
                }
            }
            if (!locationEnabled) {
                InactiveFeatureButton(stringResource(R.string.location_use_current_button), OptionalFeature.LOCATION, { locationSettings.enabled = true })
            }
            if (!weatherEnabled) {
                InactiveFeatureButton(stringResource(R.string.station_search_place_button), OptionalFeature.INTERNET, onEnableWeather)
            }
            if (weatherEnabled) {
                TextButton(onClick = { showPlaceSearch = true }) {
                    Icon(painterResource(R.drawable.ic_search), contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.station_search_place_button), modifier = Modifier.padding(start = 8.dp))
                }
            }
            CoordinatesField(
                locationText = input.locationText,
                latitude = input.latitude,
                longitude = input.longitude,
                mapLink = input.mapLink,
                error = errors[StationField.COORDINATES] ?: errors[StationField.MAP_LINK],
                onValueChange = viewModel::onLocationTextChange,
                revealed = revealCoordinates,
                onReveal = { revealCoordinates = true },
                modifier = focusOf(StationField.COORDINATES),
            )
            if (weatherEnabled && input.latitude == null) {
                Text(stringResource(R.string.weather_no_coordinates_hint), style = MaterialTheme.typography.bodySmall)
            }
        }
        if (showPlaceSearch) {
            PlaceSearchSheet(
                controller = viewModel.placeSearch,
                initialQuery = input.place.ifBlank { input.name },
                onSearch = viewModel::onSearchPlace,
                onPick = { hit ->
                    viewModel.onPlaceSearchPick(hit)
                    revealCoordinates = true
                    showPlaceSearch = false
                },
                onDismiss = {
                    viewModel.placeSearch.reset()
                    showPlaceSearch = false
                },
            )
        }
        val servicesError = errors[StationField.SERVICES]
        when (input.type) {
            StationType.OVERNIGHT -> OvernightSection(
                input,
                change,
                focusOf(StationField.NIGHTS),
                focusOf(StationField.LINK),
                errors[StationField.NIGHTS],
                servicesError,
                errors[StationField.ELECTRICITY],
                errors[StationField.LINK],
                errors[StationField.WIFI_COST],
                viewModel::onElectricityBillingChange,
            )
            StationType.SUPPLY -> SectionCard {
                SectionHeading(stringResource(R.string.station_section_used_here), color = Color.Unspecified)
                ServicesChips(SUPPLY_SERVICES, input.services, servicesError) { service -> change { it.copy(services = it.services.toggled(service)) } }
            }
            StationType.FUEL -> FuelSection(input, state.vehicles, change, servicesError, errors[StationField.FUEL_LITERS])
            StationType.TOLL -> TollSection(input, errors, change)
            StationType.FERRY -> FerrySection(input, errors[StationField.FERRY_BOOKING_REFERENCE], change)
            StationType.SIGHT, StationType.FOOD, StationType.OTHER -> Unit
        }
        StationExtrasSection(
            input,
            errors,
            change,
            locationEnabled,
            weatherEnabled,
            viewModel,
            focusOf(StationField.ODOMETER_KM),
            focusOf(StationField.MANUAL_TEMPERATURE),
        )
        if (input.latitude != null && input.longitude != null) {
            if (weatherEnabled) {
                WeatherSection(input, viewModel)
            } else {
                InactiveFeatureButton(stringResource(R.string.station_section_weather), OptionalFeature.INTERNET, onEnableWeather)
            }
        }
        SectionCard {
            SectionHeading(stringResource(R.string.station_section_costs), color = Color.Unspecified)
            StationCostFields(
                costs = input.costs,
                errors = state.costErrors,
                excludeElectricity = input.type == StationType.OVERNIGHT && input.electricityPreview(locale).cost != null,
                focusRequester = focus.getValue(StationField.COST),
                onCategoryChange = viewModel::onCostCategoryChange,
                onAmountChange = viewModel::onCostAmountChange,
                onCurrencyChange = viewModel::onCostCurrencyChange,
                onNoteChange = viewModel::onCostNoteChange,
                onAdd = viewModel::onAddCost,
                onRemove = viewModel::onRemoveCost,
            )
            FormTextField(
                label = stringResource(R.string.field_payment_method),
                value = input.paymentMethod,
                error = errors[StationField.PAYMENT_METHOD],
                onValueChange = { value -> viewModel.onInputChange { it.copy(paymentMethod = value) } },
                modifier = focusOf(StationField.PAYMENT_METHOD),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
            )
            PaymentMethodChips(
                suggestions = paymentMethodSuggestions,
                selected = input.paymentMethod,
                onSelect = { value -> viewModel.onInputChange { it.copy(paymentMethod = value) } },
            )
        }
        PhotoAttachmentsSection(
            ownerType = AttachmentOwnerType.STATION,
            ownerId = state.stationId,
            repository = attachments,
            fileStore = attachmentFileStore,
            snackbarHostState = snackbarHostState,
            stopLocation = if (input.latitude != null && input.longitude != null) input.latitude to input.longitude else null,
            pickers = attachmentPickers,
        )
        SectionCard {
            FormTextField(
                label = stringResource(R.string.field_notes),
                value = input.notes,
                error = errors[StationField.NOTES],
                onValueChange = { value -> change { it.copy(notes = value) } },
                singleLine = false,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = focusOf(StationField.NOTES),
            )
        }
        if (errors.isNotEmpty()) {
            // Nennt die betroffenen Felder; ändert sich die Liste, sagt TalkBack sie erneut an.
            val fields = errors.keys.sortedBy(StationField::ordinal).map { stringResource(it.labelRes) }
            Text(
                stringResource(R.string.edit_check_fields, fields.joinToString(", ")),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

/** Platzarten mit klassischen Stellplatz-Details (Zuweisung, Neigung, Keile). */
private val PITCH_SITE_KINDS: Set<SiteKind> = setOf(SiteKind.CAMPSITE, SiteKind.MOTORHOME_AREA, SiteKind.WILD)

/** Platzarten mit Verpflegung und Ausstattungsmerkmalen statt Stellplatz-Details. */
private val LODGING_SITE_KINDS: Set<SiteKind> = setOf(SiteKind.HOTEL, SiteKind.VACATION_RENTAL, SiteKind.HOSTEL)

/** Ausstattungsmerkmale, gruppiert wie in der "Ausstattung"-Sektion angezeigt. */
private val AMENITY_GROUPS: List<Pair<Int, Set<LodgingAmenity>>> = listOf(
    R.string.amenities_group_leisure to setOf(LodgingAmenity.POOL, LodgingAmenity.SAUNA, LodgingAmenity.FITNESS_ROOM, LodgingAmenity.WELLNESS),
    R.string.amenities_group_room to setOf(
        LodgingAmenity.PRIVATE_BATHROOM,
        LodgingAmenity.AIR_CONDITIONING,
        LodgingAmenity.FRIDGE,
        LodgingAmenity.MINIBAR,
        LodgingAmenity.BALCONY,
        LodgingAmenity.SAFE,
    ),
    R.string.amenities_group_mobility to setOf(LodgingAmenity.PARKING, LodgingAmenity.EV_CHARGING, LodgingAmenity.BIKE_RENTAL),
    R.string.amenities_group_service to setOf(
        LodgingAmenity.RECEPTION_24_7,
        LodgingAmenity.RESTAURANT,
        LodgingAmenity.LAUNDRY_SERVICE,
        LodgingAmenity.ELEVATOR,
    ),
    R.string.amenities_group_rules to setOf(LodgingAmenity.PETS_ALLOWED, LodgingAmenity.NON_SMOKING, LodgingAmenity.SKI_ROOM),
)

@Composable
private fun OvernightSection(
    input: StationInput,
    change: ((StationInput) -> StationInput) -> Unit,
    modifier: Modifier,
    linkModifier: Modifier,
    nightsError: String?,
    servicesError: String?,
    electricityError: String?,
    linkError: String?,
    wifiCostError: String?,
    onElectricityBillingChange: (ElectricityBilling?) -> Unit,
) {
    val locale = currentLocale()
    SectionCard {
        SectionHeading(stringResource(R.string.station_section_overnight), color = Color.Unspecified)
        FormTextField(
            label = stringResource(R.string.field_nights),
            value = input.nights,
            error = nightsError,
            onValueChange = { value -> change { it.copy(nights = value) } },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
            modifier = modifier,
        )
        FormSection(
            key = "station.overnight.connectivity",
            title = stringResource(R.string.station_section_connectivity),
            summary = listOfNotNull(
                input.lteQuality?.let { stringResource(R.string.station_summary_field, stringResource(R.string.field_lte), stringResource(it.labelRes)) },
                input.wifiQuality?.let { stringResource(R.string.station_summary_field, stringResource(R.string.field_wifi), stringResource(it.labelRes)) },
                input.wifiCostAmount.takeIf { it.isNotBlank() }?.let {
                    val status = stringResource(if (input.wifiCostIsExpense) R.string.wifi_expense_status_included else R.string.wifi_expense_status_price_info)
                    "$it ${input.wifiCurrency.currencyCode} · $status"
                },
            ).joinToString(" · ").ifBlank { stringResource(R.string.station_summary_none) },
            hasError = wifiCostError != null,
        ) {
            LteQualityRow(input.lteQuality, stringResource(R.string.field_lte)) { value -> change { it.copy(lteQuality = value) } }
            LteQualityRow(input.wifiQuality, stringResource(R.string.field_wifi)) { value -> change { it.copy(wifiQuality = value) } }
            WifiCostField(
                amount = input.wifiCostAmount,
                currency = input.wifiCurrency,
                isExpense = input.wifiCostIsExpense,
                error = wifiCostError,
                onAmountChange = { value -> change { it.copy(wifiCostAmount = value) } },
                onCurrencyChange = { currency -> change { it.copy(wifiCurrency = currency) } },
                onExpenseChange = { value -> change { it.copy(wifiCostIsExpense = value) } },
            )

        }

        FormSection(
            key = "station.overnight.place",
            title = stringResource(R.string.station_section_place_equipment),
            summary = listOfNotNull(
                input.siteKind?.let { stringResource(it.labelRes) },
                input.favorite.takeIf { it }?.let { stringResource(R.string.station_would_return) },
                input.link.takeIf { it.isNotBlank() },
                input.pitchAssigned?.let { summaryPair(stringResource(R.string.field_pitch_assigned), stringResource(yesNoRes(it))) },
                input.pitchSlope?.let { stringResource(it.labelRes) },
                input.levelingBlocksUsed?.let { summaryPair(stringResource(R.string.field_leveling_blocks), stringResource(yesNoRes(it))) },
                input.boardType?.let { stringResource(it.labelRes) },
                input.lodgingAmenities.takeIf { it.isNotEmpty() }?.let { pluralStringResource(R.plurals.station_amenities_count, it.size, it.size) },
            ).joinToString(" · ").ifBlank { stringResource(R.string.station_summary_none) },
            hasError = linkError != null,
        ) {
            SiteKindField(input.siteKind) { kind -> change { it.copy(siteKind = kind) } }
            FavoriteRow(input.favorite) { value -> change { it.copy(favorite = value) } }
            FormTextField(
                label = stringResource(R.string.field_link),
                value = input.link,
                error = linkError,
                onValueChange = { value -> change { it.copy(link = value) } },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                modifier = linkModifier,
            )

            if (input.siteKind == null || input.siteKind in PITCH_SITE_KINDS) {
                var pitchExpanded by rememberSaveable(input.type) {
                    mutableStateOf(input.pitchAssigned != null || input.pitchSlope != null || input.levelingBlocksUsed != null)
                }
                val pitchSummary = listOfNotNull(
                    input.pitchAssigned?.let { summaryPair(stringResource(R.string.field_pitch_assigned), stringResource(yesNoRes(it))) },
                    input.pitchSlope?.let { summaryPair(stringResource(R.string.field_pitch_slope), stringResource(it.labelRes)) },
                    input.levelingBlocksUsed?.let { summaryPair(stringResource(R.string.field_leveling_blocks), stringResource(yesNoRes(it))) },
                ).let { parts -> if (parts.isEmpty()) stringResource(R.string.station_summary_none) else parts.joinToString(" · ") }

                CollapsibleSection(
                    title = stringResource(R.string.station_section_pitch_details),
                    expanded = pitchExpanded,
                    onToggle = { pitchExpanded = !pitchExpanded },
                    summary = pitchSummary,
                ) {
                    NullableChoiceField(stringResource(R.string.field_pitch_assigned), listOf(true, false), input.pitchAssigned, ::yesNoRes) { value ->
                        change { it.copy(pitchAssigned = value) }
                    }
                    NullableChoiceField(stringResource(R.string.field_pitch_slope), PitchSlope.entries, input.pitchSlope, PitchSlope::labelRes) { value ->
                        change { it.copy(pitchSlope = value) }
                    }
                    NullableChoiceField(stringResource(R.string.field_leveling_blocks), listOf(true, false), input.levelingBlocksUsed, ::yesNoRes) { value ->
                        change { it.copy(levelingBlocksUsed = value) }
                    }
                }
            }

            if (input.siteKind in LODGING_SITE_KINDS) {
                NullableChoiceField(stringResource(R.string.field_board_type), BoardType.entries, input.boardType, BoardType::labelRes) { value ->
                    change { it.copy(boardType = value) }
                }
                AmenitiesSection(input.lodgingAmenities, input.type) { amenities -> change { it.copy(lodgingAmenities = amenities) } }
            }

        }

        var electricityExpanded by rememberSaveable(input.type) { mutableStateOf(input.electricityBilling != null) }
        val electricitySummary = input.electricityBilling?.let { billing ->
            val preview = input.electricityPreview(locale)
            val resultPart = preview.cost?.let { formatAmount(it.minor, it.currency, locale) }
            listOfNotNull(stringResource(billing.labelRes), resultPart).joinToString(" · ")
        } ?: stringResource(R.string.station_summary_none)
        CollapsibleSection(
            title = stringResource(R.string.station_section_electricity),
            expanded = electricityExpanded,
            onToggle = { electricityExpanded = !electricityExpanded },
            summary = electricitySummary,
        ) {
            ElectricityFields(input, electricityError, change, onElectricityBillingChange)
        }

        var usedHereExpanded by rememberSaveable(input.type) { mutableStateOf(input.services.isNotEmpty()) }
        CollapsibleSection(
            title = stringResource(R.string.station_section_used_here),
            expanded = usedHereExpanded,
            onToggle = { usedHereExpanded = !usedHereExpanded },
            summary = servicesSummary(StationType.OVERNIGHT.allowedServices, input.services),
        ) {
            ServicesChips(SUPPLY_SERVICES, input.services, servicesError) { service -> change { it.copy(services = it.services.toggled(service)) } }
        }
    }
}

@Composable
private fun FuelSection(
    input: StationInput,
    vehicles: List<Vehicle>,
    change: ((StationInput) -> StationInput) -> Unit,
    servicesError: String?,
    litersError: String?,
) {
    SectionCard {
        SectionHeading(stringResource(R.string.station_section_fuelled), color = Color.Unspecified)
        ServicesChips(fuelServicesFor(vehicles), input.services, error = null) { service -> change { it.copy(services = it.services.toggled(service)) } }
        FormTextField(
            label = stringResource(R.string.field_fuel_liters),
            value = input.fuelLiters,
            error = litersError,
            onValueChange = { value -> change { it.copy(fuelLiters = value) } },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
        )

        var usedHereExpanded by rememberSaveable(input.type) { mutableStateOf(input.services.any { it in SUPPLY_SERVICES }) }
        CollapsibleSection(
            title = stringResource(R.string.station_section_used_here),
            expanded = usedHereExpanded,
            onToggle = { usedHereExpanded = !usedHereExpanded },
            summary = servicesSummary(SUPPLY_SERVICES, input.services),
        ) {
            ServicesChips(SUPPLY_SERVICES, input.services, servicesError) { service -> change { it.copy(services = it.services.toggled(service)) } }
        }
    }
}

/**
 * Bewertung, Kilometerstand und Temperatur; gelten für jeden Stationstyp. Der
 * Temperatur-Automatik-Button erscheint nur, wenn Standort- und Wetter-Schalter beide an sind und
 * Koordinaten vorliegen - sonst kein toter Button, der ohnehin nichts abfragen könnte.
 */
@Composable
private fun StationExtrasSection(
    input: StationInput,
    errors: Map<StationField, String>,
    change: ((StationInput) -> StationInput) -> Unit,
    locationEnabled: Boolean,
    weatherEnabled: Boolean,
    viewModel: EditStationViewModel,
    modifier: Modifier,
    temperatureModifier: Modifier,
) {
    SectionCard {
        FormSection(
            key = "station.extras",
            title = stringResource(R.string.edit_section_advanced),
            summary = listOfNotNull(input.rating?.let { "$it/5" }, input.odometerKm.takeIf { it.isNotBlank() }?.let { "$it km" }, input.manualTemperatureC.takeIf { it.isNotBlank() }?.let { "$it °C" }).joinToString(" · ").ifBlank { stringResource(R.string.station_summary_none) },
            hasError = errors.keys.any { it == StationField.ODOMETER_KM || it == StationField.MANUAL_TEMPERATURE },
        ) {
            RatingRow(input.rating) { value -> change { it.copy(rating = value) } }
            FormTextField(
                label = stringResource(R.string.field_odometer_km),
                value = input.odometerKm,
                error = errors[StationField.ODOMETER_KM],
                onValueChange = { value -> change { it.copy(odometerKm = value) } },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                modifier = modifier,
            )
            FormTextField(
                label = stringResource(R.string.field_manual_temperature),
                value = input.manualTemperatureC,
                error = errors[StationField.MANUAL_TEMPERATURE],
                onValueChange = { value -> change { it.copy(manualTemperatureC = value) } },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                modifier = temperatureModifier,
            )
            if (locationEnabled && weatherEnabled && input.latitude != null && input.longitude != null) {
                WeatherFetchRow(viewModel.temperatureCapture, stringResource(R.string.station_temperature_fetch_button), onFetch = viewModel::onFetchTemperature)
            }
        }
    }
}

/**
 * Fünf antippbare Camper-Symbole statt Sternen: gefüllt bis [rating], ein erneuter Tipp auf den
 * aktuellen Wert setzt auf "keine Bewertung" zurück.
 */
@Composable
private fun RatingRow(rating: Int?, onRatingChange: (Int?) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            stringResource(R.string.field_rating),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(Modifier.selectableGroup()) {
            (1..5).forEach { value ->
                val filled = rating != null && value <= rating
                val description = stringResource(R.string.station_rating_content_description, value)
                SelectableIconButton(
                    selected = rating == value,
                    resetHint = stringResource(R.string.selection_tap_to_clear),
                    onClick = { onRatingChange(if (rating == value) null else value) },
                ) {
                    Icon(
                        painterResource(if (filled) R.drawable.ic_rv_hookup_filled else R.drawable.ic_rv_hookup),
                        contentDescription = description,
                        tint = if (filled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/**
 * Drei antippbare Smileys statt Text-Chips, ein erneuter Tipp auf den aktuellen Wert setzt auf
 * "keine Angabe" zurück. Dient sowohl der LTE- als auch der WLAN-Qualität, unterschieden über
 * [label]; die Sprechform je Smiley nennt [label] mit, da beide Reihen nebeneinander stehen.
 */
@Composable
private fun LteQualityRow(selected: LteQuality?, label: String, onSelect: (LteQuality?) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(Modifier.selectableGroup()) {
            LteQuality.entries.forEach { quality ->
                val isSelected = quality == selected
                val description = stringResource(R.string.station_summary_field, label, stringResource(quality.labelRes))
                SelectableIconButton(
                    selected = isSelected,
                    resetHint = stringResource(R.string.selection_tap_to_clear),
                    onClick = { onSelect(if (isSelected) null else quality) },
                ) {
                    Icon(
                        painterResource(quality.iconRes),
                        contentDescription = description,
                        tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** Symbol-Option einer Einfachauswahl: 48-dp-Fläche mit Radio-Rolle; die gewählte nennt [resetHint] als Zustand. */
@Composable
private fun SelectableIconButton(selected: Boolean, resetHint: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { if (selected) stateDescription = resetHint },
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** WLAN-Preisinfo mit optionaler Aufnahme in die Stationskosten. */
@Composable
private fun WifiCostField(
    amount: String,
    currency: Currency,
    isExpense: Boolean,
    error: String?,
    onAmountChange: (String) -> Unit,
    onCurrencyChange: (Currency) -> Unit,
    onExpenseChange: (Boolean) -> Unit,
) {
    val locale = currentLocale()
    var showPicker by rememberSaveable { mutableStateOf(false) }
    val currencyDescription = stringResource(R.string.edit_cost_currency, currency.getDisplayName(locale))
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = amount,
            onValueChange = onAmountChange,
            modifier = Modifier.weight(1f),
            label = { Text(stringResource(R.string.field_amount_with_currency, stringResource(R.string.field_wifi_cost), currency.getSymbol(locale))) },
            isError = error != null,
            supportingText = { error?.let { Text(it) } },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
            shape = MaterialTheme.shapes.medium,
        )
        OutlinedButton(
            onClick = { showPicker = true },
            modifier = Modifier
                .padding(top = 8.dp)
                .heightIn(min = 48.dp)
                .semantics { contentDescription = currencyDescription },
        ) { Text(currency.currencyCode) }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = isExpense, role = Role.Checkbox, onValueChange = onExpenseChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = isExpense, onCheckedChange = null)
        Text(stringResource(R.string.field_wifi_expense), style = MaterialTheme.typography.bodyMedium)
    }
    Text(stringResource(R.string.wifi_expense_warning), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (showPicker) {
        CurrencyPicker(
            selected = currency,
            excluded = emptySet(),
            locale = locale,
            onSelect = {
                onCurrencyChange(it)
                showPicker = false
            },
            onDismiss = { showPicker = false },
        )
    }
}

/**
 * Aufklappbarer Abschnitt mit den Ausstattungsmerkmalen einer Hotel-/Ferienwohnungs-/
 * Hostel-Übernachtung, gruppiert nach [AMENITY_GROUPS].
 */
@Composable
private fun AmenitiesSection(selected: Set<LodgingAmenity>, type: StationType, onChange: (Set<LodgingAmenity>) -> Unit) {
    var expanded by rememberSaveable(type) { mutableStateOf(selected.isNotEmpty()) }
    val summary = if (selected.isEmpty()) {
        stringResource(R.string.station_summary_none)
    } else {
        pluralStringResource(R.plurals.station_amenities_count, selected.size, selected.size)
    }
    CollapsibleSection(
        title = stringResource(R.string.station_section_amenities),
        expanded = expanded,
        onToggle = { expanded = !expanded },
        summary = summary,
    ) {
        AMENITY_GROUPS.forEach { (titleRes, group) ->
            Text(stringResource(titleRes), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                group.forEach { amenity ->
                    FilterChip(
                        selected = amenity in selected,
                        onClick = { onChange(selected.toggled(amenity)) },
                        label = { Text(stringResource(amenity.labelRes)) },
                    )
                }
            }
        }
    }
}

/** "Wetter"-Karte; nur sichtbar, wenn der Wetter-Schalter an ist und Koordinaten vorliegen. */
@Composable
private fun WeatherSection(input: StationInput, viewModel: EditStationViewModel) {
    SectionCard {
        SectionHeading(stringResource(R.string.station_section_weather), color = Color.Unspecified)
        if (input.date != LocalDate.now()) {
            Text(stringResource(R.string.weather_date_not_today_body), style = MaterialTheme.typography.bodyMedium)
        } else {
            val weather = input.weather
            if (weather != null) {
                WeatherSummary(weather)
                WeatherRefreshRow(viewModel.weatherCapture, onRefresh = viewModel::onFetchWeather, onRemove = viewModel::onRemoveWeather)
            } else {
                WeatherFetchRow(viewModel.weatherCapture, stringResource(R.string.weather_fetch_button), onFetch = viewModel::onFetchWeather)
            }
        }
    }
}

private fun <T> Set<T>.toggled(item: T): Set<T> = if (item in this) this - item else this + item

@Composable
private fun summaryPair(label: String, value: String): String = stringResource(R.string.station_summary_field, label, value)

@Composable
private fun servicesSummary(allowed: Set<StationService>, selected: Set<StationService>): String {
    val present = allowed.filter { it in selected }
    return if (present.isEmpty()) stringResource(R.string.station_summary_none) else present.map { stringResource(it.labelRes) }.joinToString(", ")
}

@Composable
private fun FavoriteRow(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onCheckedChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(if (checked) R.drawable.ic_favorite_filled else R.drawable.ic_favorite),
            contentDescription = null,
            tint = if (checked) HeartRed else LocalContentColor.current,
        )
        Text(
            stringResource(R.string.station_would_return),
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

/**
 * Chip-Reihe der Ver-/Entsorgung oder des Tankens. Wenn [allowed] mindestens einen mit dem Bordbuch
 * synchronisierten Dienst enthält, zeigt sie darunter den Hinweistext bzw. [error].
 */
@Composable
private fun ServicesChips(allowed: Set<StationService>, selected: Set<StationService>, error: String?, onToggle: (StationService) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        allowed.forEach { service ->
            FilterChip(
                selected = service in selected,
                onClick = { onToggle(service) },
                label = { Text(stringResource(service.labelRes)) },
            )
        }
    }
    if (allowed.any { it in SYNCED_SERVICE_LOG_TYPES }) {
        Text(
            error ?: stringResource(R.string.station_services_logbook_hint),
            modifier = if (error != null) Modifier.announceChanges() else Modifier,
            style = MaterialTheme.typography.bodySmall,
            color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SiteKindField(selected: SiteKind?, onSelect: (SiteKind?) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            stringResource(R.string.field_site_kind),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val groupLabel = stringResource(R.string.field_site_kind)
        FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SiteKind.entries.forEach { kind ->
                val kindLabel = stringResource(kind.labelRes)
                val description = stringResource(R.string.edit_choice_option, groupLabel, kindLabel)
                FilterChip(
                    selected = selected == kind,
                    onClick = { onSelect(if (selected == kind) null else kind) },
                    label = { Text(kindLabel) },
                    modifier = Modifier.semantics { contentDescription = description },
                )
            }
        }
    }
}

@Composable
private fun CoordinatesField(
    locationText: String,
    latitude: Double?,
    longitude: Double?,
    mapLink: String?,
    error: String?,
    onValueChange: (String) -> Unit,
    revealed: Boolean,
    onReveal: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!revealed) {
        TextButton(onClick = onReveal) { Text(stringResource(R.string.station_add_coordinates)) }
        return
    }
    val locale = currentLocale()
    val feedback = error ?: when {
        latitude != null && longitude != null -> stringResource(R.string.station_coordinates_recognized, formatCoordinates(latitude, longitude, locale))
        mapLink != null -> stringResource(R.string.station_coordinates_link_saved)
        locationText.isBlank() -> null
        parseLocationText(locationText) == ParsedLocation.ShortLinkUnsupported -> stringResource(R.string.station_coordinates_short_link)
        else -> stringResource(R.string.station_coordinates_not_found)
    }
    OutlinedTextField(
        value = locationText,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.field_coordinates)) },
        isError = error != null || ((latitude == null || longitude == null) && mapLink == null && locationText.isNotBlank()),
        supportingText = feedback?.let { { Text(it) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
        shape = MaterialTheme.shapes.medium,
    )
}

/**
 * Erfolgszustand der Standortbestimmung: Koordinaten, Genauigkeit und "Koordinaten entfernen".
 * Bei nur ungefährer Genauigkeit zeigt sie einmalig den Hinweis auf "Genauer Standort".
 */
@Composable
private fun GpsSuccessRow(fix: LocationFix, locationSettings: LocationSettings, onRemove: () -> Unit) {
    val locale = currentLocale()
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val description = coordinatesContentDescription(fix.latitude, fix.longitude, fix.accuracyM, locale)
            Text(
                locationFixSummary(fix, locale),
                modifier = Modifier.weight(1f).semantics { contentDescription = description },
                style = MaterialTheme.typography.bodyLarge,
            )
            IconButton(onClick = onRemove) {
                Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.location_remove_coordinates))
            }
        }
        if (isApproximateFix(fix.accuracyM) && !locationSettings.approximateHintShown) {
            LaunchedEffect(Unit) { locationSettings.approximateHintShown = true }
            Text(stringResource(R.string.location_approximate_hint_body), style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = { context.openAppDetailsSettings() }) { Text(stringResource(R.string.location_action_app_settings)) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TypeField(selected: StationType, onSelect: (StationType) -> Unit, modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }, modifier = modifier) {
        OutlinedTextField(
            value = stringResource(selected.labelRes),
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.field_type)) },
            leadingIcon = { Icon(painterResource(selected.iconRes), contentDescription = null) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            StationType.entries.forEach { type ->
                DropdownMenuItem(
                    text = { Text(stringResource(type.labelRes)) },
                    leadingIcon = { Icon(painterResource(type.iconRes), contentDescription = null) },
                    onClick = {
                        expanded = false
                        onSelect(type)
                    },
                )
            }
        }
    }
}

/** Tourauswahl des Formulars; "Keine Tour" steht an erster Stelle. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TourField(tours: List<Tour>, selectedId: Long?, onSelect: (Long?) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val noTourLabel = stringResource(R.string.station_no_tour)
    val fallbackTitle = stringResource(R.string.detail_fallback_title)
    val selected = tours.firstOrNull { it.id == selectedId }

    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = selected?.displayTitle(fallbackTitle) ?: noTourLabel,
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.field_tour)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(noTourLabel) },
                onClick = {
                    expanded = false
                    onSelect(null)
                },
            )
            tours.forEach { tour ->
                DropdownMenuItem(
                    text = { Text(tour.displayTitle(fallbackTitle)) },
                    onClick = {
                        expanded = false
                        onSelect(tour.id)
                    },
                )
            }
        }
    }
}

/** Fahrzeugauswahl des Formulars; wird nur bei mehr als einem Fahrzeug und ohne gewählte Tour angezeigt. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VehicleField(vehicles: List<Vehicle>, selectedId: Long, onSelect: (Long) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val selected = vehicles.firstOrNull { it.id == selectedId } ?: vehicles.first()

    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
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
                    text = { Text(vehicleDisplayName(vehicle)) },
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
internal fun FormTextField(
    label: String,
    value: String,
    error: String?,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    keyboardOptions: KeyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
    singleLine: Boolean = true,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        label = { Text(label) },
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 3,
        keyboardOptions = keyboardOptions,
        shape = MaterialTheme.shapes.medium,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> NullableChoiceField(
    label: String,
    options: List<T>,
    selected: T?,
    optionLabel: (T) -> Int,
    onSelect: (T?) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                    onClick = { onSelect(if (option == selected) null else option) },
                    shape = SegmentedButtonDefaults.itemShape(index, options.size),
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
