package app.restvolt.camperlog.ui.vehicle

import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.restvolt.camperlog.R
import app.restvolt.camperlog.ui.InactiveFeatureButton
import app.restvolt.camperlog.ui.OptionalFeature
import app.restvolt.camperlog.domain.Checklist
import app.restvolt.camperlog.domain.LogType
import app.restvolt.camperlog.domain.Reminder
import app.restvolt.camperlog.domain.ReminderKind
import app.restvolt.camperlog.domain.Repair
import app.restvolt.camperlog.domain.Vehicle
import app.restvolt.camperlog.domain.VehicleDocument
import app.restvolt.camperlog.domain.documentReminders
import app.restvolt.camperlog.domain.dueReminders
import app.restvolt.camperlog.domain.formatAh
import app.restvolt.camperlog.domain.formatAmount
import app.restvolt.camperlog.domain.formatBar
import app.restvolt.camperlog.domain.formatCm
import app.restvolt.camperlog.domain.formatDate
import app.restvolt.camperlog.domain.formatKg
import app.restvolt.camperlog.domain.formatLitres
import app.restvolt.camperlog.domain.formatPower
import app.restvolt.camperlog.domain.formatWp
import app.restvolt.camperlog.domain.tireLoadCheck
import app.restvolt.camperlog.share.copyToClipboard
import app.restvolt.camperlog.share.tryStart
import app.restvolt.camperlog.ui.EmptyHint
import app.restvolt.camperlog.ui.LabeledValue
import app.restvolt.camperlog.ui.SectionCard
import app.restvolt.camperlog.ui.TabTopBar
import app.restvolt.camperlog.ui.VehicleSwitcherTitle
import app.restvolt.camperlog.ui.currentLocale
import app.restvolt.camperlog.ui.iconRes
import app.restvolt.camperlog.ui.labelRes
import app.restvolt.camperlog.ui.logDateText
import app.restvolt.camperlog.ui.text
import app.restvolt.camperlog.ui.theme.ReminderSettings
import app.restvolt.camperlog.ui.vehicleDisplayName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs

/** Fahrzeug-Reiter: Datenblatt des aktuellen Fahrzeugs mit Erinnerungen und Reparaturen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VehicleScreen(
    viewModel: VehicleViewModel,
    whereAmIViewModel: WhereAmIViewModel,
    locationEnabled: Boolean,
    onEnableLocation: () -> Unit,
    reminderSettings: ReminderSettings,
    onOpenSearch: () -> Unit,
    onOpenData: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenVehicles: () -> Unit,
    onEditVehicle: (Long) -> Unit,
    onPlanLoad: (Long) -> Unit,
    onAddRepair: (Long) -> Unit,
    onOpenRepair: (Long, Long) -> Unit,
    onAddDocument: (Long) -> Unit,
    onOpenDocument: (Long, Long) -> Unit,
    onOpenChecklists: (Long) -> Unit,
    bottomBar: @Composable () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val vehicle = state.currentVehicle
    val today = LocalDate.now()
    val reminderPreferences by reminderSettings.values.collectAsStateWithLifecycle()
    val reminders = vehicle?.let {
        dueReminders(it, today, reminderPreferences.leadDays, reminderPreferences.oilChangeIntervalMonths) +
            documentReminders(state.documents, today, reminderPreferences.leadDays)
    }.orEmpty()

    val snackbar = remember { SnackbarHostState() }
    val resources = LocalResources.current
    val message by viewModel.message.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val noDialerApp = stringResource(R.string.vehicle_no_dialer)
    val copyNumber = stringResource(R.string.vehicle_copy_number)
    var showWhereAmI by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TabTopBar(
                titleContent = {
                    VehicleSwitcherTitle(
                        vehicles = state.vehicles,
                        currentVehicleId = state.currentVehicleId,
                        title = vehicle?.let { vehicleDisplayName(it) } ?: stringResource(R.string.vehicle_title),
                        onSelectVehicle = viewModel::onSelectVehicle,
                        onManageVehicles = onOpenVehicles,
                    )
                },
                extraActions = {
                    if (vehicle != null) {
                        IconButton(onClick = { onEditVehicle(vehicle.id) }) {
                            Icon(painterResource(R.drawable.ic_edit), contentDescription = stringResource(R.string.vehicle_edit_action))
                        }
                    }
                },
                overflowMenu = { closeMenu -> VehicleOverflowMenu(onManageVehicles = onOpenVehicles, closeMenu = closeMenu) },
                onOpenSearch = onOpenSearch,
                onOpenData = onOpenData,
                onOpenSettings = onOpenSettings,
            )
        },
        bottomBar = bottomBar,
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        if (vehicle != null) {
            VehicleSheet(
                vehicle = vehicle,
                reminders = reminders,
                today = today,
                repairs = state.repairs,
                documents = state.documents,
                checklistsWithoutTour = state.checklistsWithoutTour,
                logbookLatest = state.logbookLatest,
                locationEnabled = locationEnabled,
                onEnableLocation = onEnableLocation,
                onWhereAmI = { showWhereAmI = true },
                onAddDetails = { onEditVehicle(vehicle.id) },
                onPlanLoad = { onPlanLoad(vehicle.id) },
                onOpenReminder = { reminder ->
                    val documentId = reminder.documentId
                    if (reminder.kind == ReminderKind.DOCUMENT_EXPIRY && documentId != null) {
                        onOpenDocument(vehicle.id, documentId)
                    } else {
                        onEditVehicle(vehicle.id)
                    }
                },
                onAddRepair = { onAddRepair(vehicle.id) },
                onOpenRepair = { repair -> onOpenRepair(vehicle.id, repair.id) },
                onAddDocument = { onAddDocument(vehicle.id) },
                onOpenDocument = { document -> onOpenDocument(vehicle.id, document.id) },
                onOpenChecklists = { onOpenChecklists(vehicle.id) },
                onCall = { phone -> dialOrOfferCopy(scope, context, snackbar, noDialerApp, copyNumber, phone) },
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize(),
            )
        }
    }

    if (showWhereAmI) {
        WhereAmISheet(viewModel = whereAmIViewModel, onDismiss = { showWhereAmI = false })
    }

    LaunchedEffect(message) {
        val current = message ?: return@LaunchedEffect
        when (current) {
            is VehicleMessage.RepairDeleted -> {
                val result = snackbar.showSnackbar(
                    message = resources.getString(R.string.vehicle_repair_deleted),
                    actionLabel = resources.getString(R.string.action_undo),
                    withDismissAction = true,
                    duration = SnackbarDuration.Long,
                )
                if (result == SnackbarResult.ActionPerformed) viewModel.undoDeleteRepair(current.repair)
            }
            is VehicleMessage.Failed -> snackbar.showSnackbar(resources.getString(current.text), withDismissAction = true)
        }
        viewModel.onMessageShown(current)
    }
}

@Composable
private fun VehicleSheet(
    vehicle: Vehicle,
    reminders: List<Reminder>,
    today: LocalDate,
    repairs: List<Repair>,
    documents: List<VehicleDocument>,
    checklistsWithoutTour: List<Checklist>,
    logbookLatest: Map<LogType, LocalDate>,
    locationEnabled: Boolean,
    onEnableLocation: () -> Unit,
    onWhereAmI: () -> Unit,
    onAddDetails: () -> Unit,
    onPlanLoad: () -> Unit,
    onOpenReminder: (Reminder) -> Unit,
    onAddRepair: () -> Unit,
    onOpenRepair: (Repair) -> Unit,
    onAddDocument: () -> Unit,
    onOpenDocument: (VehicleDocument) -> Unit,
    onOpenChecklists: () -> Unit,
    onCall: (String) -> Unit,
    modifier: Modifier,
) {
    val locale = currentLocale()
    val soldLine = vehicle.saleDate?.let { stringResource(R.string.vehicle_sold_on, formatDate(it, locale)) }
    val purchaseSale = purchaseSaleRows(vehicle, locale)
    val dimensionsWeightTitle = stringResource(R.string.section_dimensions_weight)
    val sections = listOf(
        stringResource(R.string.section_general) to generalRows(vehicle, locale),
        stringResource(R.string.section_insurance_tax) to insuranceTaxRows(vehicle, locale),
        dimensionsWeightTitle to dimensionsRows(vehicle, locale),
        stringResource(R.string.section_engine) to engineRows(vehicle, locale),
        stringResource(R.string.section_tires) to tireRows(vehicle, locale),
        stringResource(R.string.section_tanks) to tankRows(vehicle, locale),
        stringResource(R.string.section_energy) to energyRows(vehicle, locale),
        stringResource(R.string.section_maintenance) to maintenanceRows(vehicle, locale),
    )
    val hasAnyValue = sections.any { it.second.isNotEmpty() } ||
        purchaseSale.isNotEmpty() || soldLine != null || vehicle.notes.isNotBlank()

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (vehicle.hasBreakdownInfo) BreakdownAssistanceCard(vehicle, onCall, locationEnabled, onEnableLocation, onWhereAmI)
        reminders.forEach { reminder -> ReminderCard(reminder, today, onClick = { onOpenReminder(reminder) }) }
        DocumentsSection(documents, today, onAddDocument, onOpenDocument)
        ChecklistsSummaryCard(checklistsWithoutTour, onOpenChecklists)
        RepairsSection(repairs, onAddRepair, onOpenRepair)
        if (!hasAnyValue) {
            EmptyHint(stringResource(R.string.vehicle_sheet_empty_hint))
            Button(
                onClick = onAddDetails,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
            ) { Text(stringResource(R.string.vehicle_sheet_add_details)) }
        } else {
            if (sections[0].second.isNotEmpty()) {
                SectionCard {
                    SectionHeading(sections[0].first)
                    sections[0].second.forEach { (label, value) -> LabeledValue(label, value) }
                }
            }
            if (purchaseSale.isNotEmpty() || soldLine != null) {
                SectionCard {
                    SectionHeading(stringResource(R.string.section_purchase_sale))
                    soldLine?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
                    purchaseSale.forEach { (label, value) -> LabeledValue(label, value) }
                }
            }
            sections.drop(1).forEach { (title, rows) ->
                if (rows.isNotEmpty()) {
                    SectionCard {
                        SectionHeading(title)
                        rows.forEach { (label, value) -> LabeledValue(label, value) }
                        if (title == dimensionsWeightTitle) {
                            vehicle.remainingPayloadKg?.takeIf { it < 0 }?.let { over ->
                                OverweightWarning(formatKg(abs(over), locale))
                            }
                            AxleLoadStatus(vehicle, locale)
                            TextButton(onClick = onPlanLoad) { Text(stringResource(R.string.vehicle_plan_load_action)) }
                        }
                    }
                }
            }
            if (vehicle.notes.isNotBlank()) {
                SectionCard {
                    SectionHeading(stringResource(R.string.field_notes))
                    Text(vehicle.notes, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        LogbookSummaryCard(logbookLatest, today)
    }
}

/** Übersicht über die letzte Erfassung jeder Bordbuch-Art; rein lesend, Erfassung bleibt dem Bordbuch-Reiter vorbehalten. */
@Composable
private fun LogbookSummaryCard(logbookLatest: Map<LogType, LocalDate>, today: LocalDate) {
    val locale = currentLocale()
    SectionCard {
        SectionHeading(stringResource(R.string.vehicle_logbook_summary_title))
        LogType.entries.forEach { type -> LogbookSummaryRow(type, logbookLatest[type], today, locale) }
    }
}

@Composable
private fun LogbookSummaryRow(type: LogType, lastDate: LocalDate?, today: LocalDate, locale: Locale) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(painterResource(type.iconRes), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Text(stringResource(type.labelRes), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        val dateText = lastDate?.let { logDateText(it, today, locale) } ?: stringResource(R.string.logbook_not_recorded)
        Text(dateText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ChecklistsSummaryCard(checklists: List<Checklist>, onOpen: () -> Unit) {
    val openLabel = stringResource(R.string.vehicle_checklists_open)
    SectionCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(onClickLabel = openLabel, onClick = onOpen),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(painterResource(R.drawable.ic_checklist), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                SectionHeading(stringResource(R.string.section_checklists))
                Text(
                    pluralStringResource(R.plurals.vehicle_checklists_open_count, checklists.size, checklists.size),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun DocumentsSection(documents: List<VehicleDocument>, today: LocalDate, onAdd: () -> Unit, onOpen: (VehicleDocument) -> Unit) {
    val locale = currentLocale()
    SectionCard {
        SectionHeading(stringResource(R.string.section_documents))
        if (documents.isEmpty()) {
            Text(
                stringResource(R.string.vehicle_documents_empty),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            // Bereits nach Ablaufdatum sortiert, siehe VehicleDocumentRepository.observeForVehicle.
            documents.forEach { document -> DocumentRow(document, today, locale, onClick = { onOpen(document) }) }
        }
        TextButton(onClick = onAdd) {
            Icon(painterResource(R.drawable.ic_add), contentDescription = null)
            Text(stringResource(R.string.vehicle_documents_add), Modifier.padding(start = 8.dp))
        }
    }
}

@Composable
private fun DocumentRow(document: VehicleDocument, today: LocalDate, locale: Locale, onClick: () -> Unit) {
    val overdue = document.expiryDate?.isBefore(today) == true
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = stringResource(R.string.document_detail_edit), onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(painterResource(document.kind.iconRes), contentDescription = null)
        Column(Modifier.weight(1f)) {
            Text(document.title, style = MaterialTheme.typography.bodyLarge)
            document.expiryDate?.let { expiry ->
                Text(
                    stringResource(R.string.document_expiry_value, formatDate(expiry, locale)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ReminderCard(reminder: Reminder, today: LocalDate, onClick: () -> Unit) {
    val colors = if (reminder.overdue) {
        CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        )
    } else {
        CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        )
    }
    val editLabel = stringResource(R.string.vehicle_edit_action)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = editLabel, onClick = onClick),
        shape = MaterialTheme.shapes.large,
        colors = colors,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Text(
            reminder.text(today, currentLocale()),
            modifier = Modifier.padding(16.dp),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

@Composable
private fun RepairsSection(repairs: List<Repair>, onAddRepair: () -> Unit, onOpenRepair: (Repair) -> Unit) {
    val locale = currentLocale()
    SectionCard {
        SectionHeading(stringResource(R.string.section_repairs))
        if (repairs.isEmpty()) {
            Text(
                stringResource(R.string.vehicle_repairs_empty),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            repairs.forEach { repair -> RepairRow(repair, locale, onClick = { onOpenRepair(repair) }) }
        }
        TextButton(onClick = onAddRepair) {
            Icon(painterResource(R.drawable.ic_add), contentDescription = null)
            Text(stringResource(R.string.vehicle_repairs_add), Modifier.padding(start = 8.dp))
        }
    }
}

@Composable
private fun RepairRow(repair: Repair, locale: Locale, onClick: () -> Unit) {
    val supportingParts = listOfNotNull(
        repair.odometerKm?.let { stringResource(R.string.distance_km, it) },
        repair.cost?.let { formatAmount(it.minor, it.currency, locale) },
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = stringResource(R.string.vehicle_repair_edit_action), onClick = onClick)
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(formatDate(repair.date, locale), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(repair.description, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (supportingParts.isNotEmpty()) {
            Text(
                supportingParts.joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Karte „Panne & Unfall" am Kopf des Datenblatts; nur sichtbar, wenn [Vehicle.hasBreakdownInfo] gilt.
 * Zeigt Kontakte, Notfallhinweise und „Wo bin ich?“. Ohne [locationEnabled] bietet die Aktion die Freigabe an.
 */
@Composable
private fun BreakdownAssistanceCard(vehicle: Vehicle, onCall: (String) -> Unit, locationEnabled: Boolean, onEnableLocation: () -> Unit, onWhereAmI: () -> Unit) {
    val showBreakdown = vehicle.breakdownProvider.isNotBlank() || vehicle.breakdownMembershipNumber.isNotBlank() ||
        vehicle.breakdownPhone.isNotBlank()
    val showTravelProtection = vehicle.travelProtectionProvider.isNotBlank() ||
        vehicle.travelProtectionContractNumber.isNotBlank() || vehicle.travelProtectionPhone.isNotBlank()
    val showInsurerClaims = vehicle.insurerClaimsPhone.isNotBlank()

    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(painterResource(R.drawable.ic_car_crash), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            SectionHeading(stringResource(R.string.section_breakdown_accident))
        }
        if (showBreakdown) {
            AssistanceGroup(
                groupTitle = stringResource(R.string.vehicle_breakdown_group),
                provider = vehicle.breakdownProvider,
                extraLine = vehicle.breakdownMembershipNumber.takeIf(String::isNotBlank)
                    ?.let { stringResource(R.string.vehicle_breakdown_membership_line, it) },
                phone = vehicle.breakdownPhone,
                fallbackSubject = stringResource(R.string.field_breakdown_phone),
                onCall = onCall,
            )
        }
        if (showBreakdown && (showTravelProtection || showInsurerClaims)) HorizontalDivider()
        if (showTravelProtection) {
            AssistanceGroup(
                groupTitle = stringResource(R.string.vehicle_travel_protection_group),
                provider = vehicle.travelProtectionProvider,
                extraLine = vehicle.travelProtectionContractNumber.takeIf(String::isNotBlank)
                    ?.let { stringResource(R.string.vehicle_travel_protection_contract_line, it) },
                phone = vehicle.travelProtectionPhone,
                fallbackSubject = stringResource(R.string.field_travel_protection_phone),
                onCall = onCall,
            )
        }
        if (showTravelProtection && showInsurerClaims) HorizontalDivider()
        if (showInsurerClaims) {
            AssistanceGroup(
                groupTitle = stringResource(R.string.field_insurer_claims_phone),
                provider = vehicle.insurer,
                extraLine = null,
                phone = vehicle.insurerClaimsPhone,
                fallbackSubject = stringResource(R.string.field_insurer_claims_phone),
                onCall = onCall,
            )
        }
        HorizontalDivider()
        Text(stringResource(R.string.vehicle_emergency_heading), style = MaterialTheme.typography.titleSmall)
        Text(stringResource(R.string.vehicle_emergency_body), style = MaterialTheme.typography.bodyMedium)
        if (!locationEnabled) {
            InactiveFeatureButton(stringResource(R.string.vehicle_where_am_i), OptionalFeature.LOCATION, onEnableLocation)
        }
        if (locationEnabled) {
            TextButton(onClick = onWhereAmI) {
                Icon(painterResource(R.drawable.ic_my_location), contentDescription = null)
                Text(stringResource(R.string.vehicle_where_am_i), Modifier.padding(start = 8.dp))
            }
        }
    }
}

/** Ein Block der Panne-&-Unfall-Karte: Titel mit Anbieter, optionale Zusatzzeile, Telefonzeile. */
@Composable
private fun AssistanceGroup(
    groupTitle: String,
    provider: String,
    extraLine: String?,
    phone: String,
    fallbackSubject: String,
    onCall: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            if (provider.isNotBlank()) "$groupTitle · $provider" else groupTitle,
            style = MaterialTheme.typography.bodyLarge,
        )
        extraLine?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (phone.isNotBlank()) {
            PhoneRow(subject = provider.ifBlank { fallbackSubject }, phone = phone, onCall = { onCall(phone) })
        }
    }
}

/** Telefonnummer mit Wähl-Symbol; die ganze Zeile ist der 48 dp hohe Tippbereich mit zusammengefasster Semantik. */
@Composable
private fun PhoneRow(subject: String, phone: String, onCall: () -> Unit) {
    val callLabel = stringResource(R.string.vehicle_call_action, subject, phone)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClickLabel = callLabel, onClick = onCall),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(phone, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Icon(painterResource(R.drawable.ic_call), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
    }
}

/** Warnung bei negativer Restzuladung: Symbol und Fehlertext, nicht nur Farbe. */
@Composable
private fun OverweightWarning(overweightText: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(painterResource(R.drawable.ic_warning), contentDescription = null, tint = MaterialTheme.colorScheme.error)
        Text(
            stringResource(R.string.vehicle_overloaded_by, overweightText),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

/** Eine Zeile der Achslast-Ampel; [reserveKg] ist negativ bei Überladung. */
private data class AxleStatusRow(
    @StringRes val reserveRes: Int,
    @StringRes val overloadedRes: Int,
    val label: String,
    val reserveKg: Int,
)

/**
 * Ampel je Achse: grün mit Reservetext, rot mit Überladungstext. Eine Achse erscheint nur, wenn für
 * sie sowohl die zulässige als auch die gemessene Last erfasst sind; sonst wird sie weggelassen.
 * Ist zusätzlich ein Lastindex der Reifen erfasst, folgt direkt darunter die Reifenprüfung der Achse.
 * Erscheint mindestens eine Zeile, folgt darunter der Pflichthinweis zum echten Wiegen.
 */
@Composable
private fun AxleLoadStatus(vehicle: Vehicle, locale: Locale) {
    val frontLabel = stringResource(R.string.vehicle_axle_front)
    val rearLabel = stringResource(R.string.vehicle_axle_rear)
    val rows = listOfNotNull(
        vehicle.frontAxleReserveKg?.let { AxleStatusRow(R.string.vehicle_axle_reserve, R.string.vehicle_axle_overloaded, frontLabel, it) },
        vehicle.tireLoadCheck(0, vehicle.measuredFrontAxleKg?.toDouble())
            ?.let { AxleStatusRow(R.string.vehicle_tires_reserve, R.string.vehicle_tires_overloaded, frontLabel, it.reserveKg.toInt()) },
        vehicle.rearAxleReserveKg?.let { AxleStatusRow(R.string.vehicle_axle_reserve, R.string.vehicle_axle_overloaded, rearLabel, it) },
        vehicle.tireLoadCheck(1, vehicle.measuredRearAxleKg?.toDouble())
            ?.let { AxleStatusRow(R.string.vehicle_tires_reserve, R.string.vehicle_tires_overloaded, rearLabel, it.reserveKg.toInt()) },
    )
    if (rows.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        rows.forEach { (reserveRes, overloadedRes, axleLabel, reserveKg) ->
            val overloaded = reserveKg < 0
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    painterResource(if (overloaded) R.drawable.ic_warning else R.drawable.ic_check),
                    contentDescription = null,
                    tint = if (overloaded) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
                val text = if (overloaded) {
                    stringResource(overloadedRes, axleLabel, formatKg(abs(reserveKg), locale))
                } else {
                    stringResource(reserveRes, axleLabel, formatKg(reserveKg, locale))
                }
                Text(
                    text,
                    color = if (overloaded) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
        Text(
            stringResource(R.string.vehicle_axle_load_disclaimer),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Öffnet den Wähler für [phone] über `ACTION_DIAL`; ohne Telefon-App bietet die Snackbar das Kopieren an. */
private fun dialOrOfferCopy(
    scope: CoroutineScope,
    context: Context,
    snackbar: SnackbarHostState,
    noDialerApp: String,
    copyNumber: String,
    phone: String,
) {
    val intent = Intent(Intent.ACTION_DIAL, "tel:${phone.replace(" ", "")}".toUri())
    if (!context.tryStart(intent)) {
        scope.launch {
            val result = snackbar.showSnackbar(message = noDialerApp, actionLabel = copyNumber, withDismissAction = true)
            if (result == SnackbarResult.ActionPerformed) context.copyToClipboard(phone, phone)
        }
    }
}

@Composable
private fun SectionHeading(text: String) {
    Text(
        text,
        modifier = Modifier.semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun generalRows(vehicle: Vehicle, locale: Locale): List<Pair<String, String>> = buildList {
    if (vehicle.licensePlate.isNotBlank()) add(stringResource(R.string.field_license_plate) to vehicle.licensePlate)
    if (vehicle.manufacturer.isNotBlank()) add(stringResource(R.string.field_manufacturer) to vehicle.manufacturer)
    if (vehicle.model.isNotBlank()) add(stringResource(R.string.field_model) to vehicle.model)
    if (vehicle.vin.isNotBlank()) add(stringResource(R.string.field_vin) to vehicle.vin)
    vehicle.firstRegistration?.let { add(stringResource(R.string.field_first_registration) to formatDate(it, locale)) }
}

@Composable
private fun purchaseSaleRows(vehicle: Vehicle, locale: Locale): List<Pair<String, String>> = buildList {
    vehicle.purchaseDate?.let { add(stringResource(R.string.field_purchase_date) to formatDate(it, locale)) }
    vehicle.purchasePrice?.let { add(stringResource(R.string.field_purchase_price) to formatAmount(it.minor, it.currency, locale)) }
    vehicle.purchaseOdometerKm?.let { add(stringResource(R.string.field_purchase_odometer) to stringResource(R.string.distance_km, it)) }
    if (vehicle.sellerName.isNotBlank()) add(stringResource(R.string.field_seller_name) to vehicle.sellerName)
    vehicle.salePrice?.let { add(stringResource(R.string.field_sale_price) to formatAmount(it.minor, it.currency, locale)) }
    vehicle.saleOdometerKm?.let { add(stringResource(R.string.field_sale_odometer) to stringResource(R.string.distance_km, it)) }
    if (vehicle.buyerName.isNotBlank()) add(stringResource(R.string.field_buyer_name) to vehicle.buyerName)
}

@Composable
private fun insuranceTaxRows(vehicle: Vehicle, locale: Locale): List<Pair<String, String>> = buildList {
    if (vehicle.insurer.isNotBlank()) add(stringResource(R.string.field_insurer) to vehicle.insurer)
    if (vehicle.insurancePolicyNumber.isNotBlank()) {
        add(stringResource(R.string.field_insurance_policy_number) to vehicle.insurancePolicyNumber)
    }
    vehicle.insurancePremiumPerYear?.let { add(stringResource(R.string.field_insurance_premium) to formatAmount(it.minor, it.currency, locale)) }
    vehicle.vehicleTaxPerYear?.let { add(stringResource(R.string.field_vehicle_tax) to formatAmount(it.minor, it.currency, locale)) }
}

@Composable
private fun dimensionsRows(vehicle: Vehicle, locale: Locale): List<Pair<String, String>> = buildList {
    vehicle.lengthCm?.let { add(stringResource(R.string.field_length) to formatCm(it, locale)) }
    vehicle.widthCm?.let { add(stringResource(R.string.field_width) to formatCm(it, locale)) }
    vehicle.heightCm?.let { add(stringResource(R.string.field_height) to formatCm(it, locale)) }
    vehicle.wheelbaseCm?.let { add(stringResource(R.string.field_wheelbase) to formatCm(it, locale)) }
    vehicle.frontOverhangCm?.let { add(stringResource(R.string.field_front_overhang) to formatCm(it, locale)) }
    vehicle.grossWeightKg?.let { add(stringResource(R.string.field_gross_weight) to formatKg(it, locale)) }
    vehicle.measuredEmptyWeightKg?.let { add(stringResource(R.string.field_measured_empty_weight) to formatKg(it, locale)) }
    vehicle.remainingPayloadKg?.let { add(stringResource(R.string.field_remaining_payload) to formatKg(abs(it), locale)) }
    vehicle.allowedFrontAxleKg?.let { add(stringResource(R.string.field_allowed_front_axle) to formatKg(it, locale)) }
    vehicle.allowedRearAxleKg?.let { add(stringResource(R.string.field_allowed_rear_axle) to formatKg(it, locale)) }
    vehicle.measuredFrontAxleKg?.let { add(stringResource(R.string.field_measured_front_axle) to formatKg(it, locale)) }
    vehicle.measuredRearAxleKg?.let { add(stringResource(R.string.field_measured_rear_axle) to formatKg(it, locale)) }
    vehicle.weighingDate?.let { add(stringResource(R.string.field_weighing_date) to formatDate(it, locale)) }
}

@Composable
private fun engineRows(vehicle: Vehicle, locale: Locale): List<Pair<String, String>> = buildList {
    vehicle.powerKw?.let { add(stringResource(R.string.field_power) to formatPower(it, locale)) }
    vehicle.displacementCc?.let { add(stringResource(R.string.field_displacement) to stringResource(R.string.vehicle_displacement_value, it)) }
    vehicle.transmission?.let { add(stringResource(R.string.field_transmission) to stringResource(it.labelRes)) }
}

/** Reifengröße und Lastindex als "225/75 R16 C · LI 116"; leer, wenn beides fehlt. */
@Composable
private fun tireLabel(size: String, loadIndex: Int?): String = listOfNotNull(
    size.takeIf(String::isNotBlank),
    loadIndex?.let { stringResource(R.string.vehicle_tire_load_index, it) },
).joinToString(" · ")

@Composable
private fun tireRows(vehicle: Vehicle, locale: Locale): List<Pair<String, String>> = buildList {
    vehicle.axles.forEachIndexed { index, axle ->
        val first = tireLabel(axle.tireSize, axle.loadIndex)
        if (first.isEmpty()) return@forEachIndexed
        val second = if (axle.dualTires) tireLabel(axle.secondTireSize, axle.secondLoadIndex) else ""
        val value = if (second.isNotEmpty()) stringResource(R.string.vehicle_axle_dual_value, first, second) else first
        add(stringResource(R.string.vehicle_axle_heading, index + 1) to value)
    }
    vehicle.tirePressureFrontMbar?.let { add(stringResource(R.string.field_tire_pressure_front) to formatBar(it, locale)) }
    vehicle.tirePressureRearMbar?.let { add(stringResource(R.string.field_tire_pressure_rear) to formatBar(it, locale)) }
}

@Composable
private fun tankRows(vehicle: Vehicle, locale: Locale): List<Pair<String, String>> = buildList {
    vehicle.fuelTankDl?.let { add(stringResource(R.string.field_fuel_tank) to formatLitres(it, locale)) }
    vehicle.adBlueTankDl?.let { add(stringResource(R.string.field_ad_blue_tank) to formatLitres(it, locale)) }
    vehicle.freshWaterTankDl?.let { add(stringResource(R.string.field_fresh_water_tank) to formatLitres(it, locale)) }
    vehicle.greyWaterTankDl?.let { add(stringResource(R.string.field_grey_water_tank) to formatLitres(it, locale)) }
    vehicle.boilerDl?.let { add(stringResource(R.string.field_boiler) to formatLitres(it, locale)) }
    vehicle.cassetteDl?.let { add(stringResource(R.string.field_cassette) to formatLitres(it, locale)) }
}

@Composable
private fun energyRows(vehicle: Vehicle, locale: Locale): List<Pair<String, String>> = buildList {
    vehicle.batteryCapacityAh?.let { add(stringResource(R.string.field_battery_capacity) to formatAh(it, locale)) }
    vehicle.solarPowerWp?.let { add(stringResource(R.string.field_solar_power) to formatWp(it, locale)) }
}

@Composable
private fun maintenanceRows(vehicle: Vehicle, locale: Locale): List<Pair<String, String>> = buildList {
    vehicle.nextInspectionDate?.let { add(stringResource(R.string.field_next_inspection) to formatDate(it, locale)) }
    vehicle.nextGasCheckDate?.let { add(stringResource(R.string.field_next_gas_check) to formatDate(it, locale)) }
    vehicle.nextLeakTestDate?.let { add(stringResource(R.string.field_next_leak_test) to formatDate(it, locale)) }
    vehicle.lastOilChangeDate?.let { add(stringResource(R.string.field_last_oil_change) to formatDate(it, locale)) }
    vehicle.lastOilChangeOdometerKm?.let { add(stringResource(R.string.field_last_oil_change_odometer) to stringResource(R.string.distance_km, it)) }
}

@Composable
private fun VehicleOverflowMenu(onManageVehicles: () -> Unit, closeMenu: () -> Unit) {
    DropdownMenuItem(
        text = { Text(stringResource(R.string.vehicle_switcher_manage)) },
        onClick = {
            closeMenu()
            onManageVehicles()
        },
    )
}
