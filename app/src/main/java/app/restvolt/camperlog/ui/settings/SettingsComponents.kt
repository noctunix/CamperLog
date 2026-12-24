package app.restvolt.camperlog.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.restvolt.camperlog.R
import app.restvolt.camperlog.ui.InactiveFeatureButton
import app.restvolt.camperlog.ui.OptionalFeature
import app.restvolt.camperlog.data.TileHttpCache
import app.restvolt.camperlog.domain.CoordinateSource
import app.restvolt.camperlog.domain.HomeLocation
import app.restvolt.camperlog.domain.LocationCaptureController
import app.restvolt.camperlog.domain.ParsedLocation
import app.restvolt.camperlog.domain.formatCoordinates
import app.restvolt.camperlog.domain.parseLocationText
import app.restvolt.camperlog.domain.tileCacheMegabytes
import app.restvolt.camperlog.share.openNotificationSettings
import app.restvolt.camperlog.ui.DateField
import app.restvolt.camperlog.ui.LocationCaptureHandlers
import app.restvolt.camperlog.ui.LocationCaptureSection
import app.restvolt.camperlog.ui.coordinatesContentDescription
import app.restvolt.camperlog.ui.currentLocale
import app.restvolt.camperlog.ui.rememberLocationCaptureHandlers
import app.restvolt.camperlog.ui.theme.AccentColor
import app.restvolt.camperlog.ui.theme.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.Locale

internal val REMINDER_LEAD_DAYS_OPTIONS = listOf(7, 14, 30, 60, 90)

internal val ThemeMode.label: Int
    get() = when (this) {
        ThemeMode.SYSTEM -> R.string.settings_theme_system
        ThemeMode.LIGHT -> R.string.settings_theme_light
        ThemeMode.DARK -> R.string.settings_theme_dark
    }

internal val AccentColor.label: Int
    get() = when (this) {
        AccentColor.AZURE -> R.string.settings_accent_azure
        AccentColor.FOREST -> R.string.settings_accent_forest
        AccentColor.TEAL -> R.string.settings_accent_teal
        AccentColor.PLUM -> R.string.settings_accent_plum
        AccentColor.BERRY -> R.string.settings_accent_berry
        AccentColor.GRAPHITE -> R.string.settings_accent_graphite
    }

/** Auswahl des Erscheinungsbilds; geteilt zwischen den Einstellungen und der Einführungstour. */
@Composable
internal fun ThemeModeRadioGroup(themeMode: ThemeMode, onThemeModeChange: (ThemeMode) -> Unit) {
    RadioGroup(ThemeMode.entries, themeMode, onThemeModeChange) { stringResource(it.label) }
}

/** Einfache Einfachauswahl aus [options] mit je einer Beschriftung [label] pro Zeile. */
@Composable
internal fun <T> RadioGroup(options: List<T>, selected: T, onSelect: (T) -> Unit, label: @Composable (T) -> String) {
    Column(Modifier.selectableGroup()) {
        options.forEach { option ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectable(selected = option == selected, role = Role.RadioButton) { onSelect(option) }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = option == selected, onClick = null)
                Text(label(option), modifier = Modifier.padding(start = 12.dp))
            }
        }
    }
}

/**
 * Auswahl aus [options] mit Titel und kurzer Erklärung je Zeile (wie [ThemeModeRadioGroup], aber mit
 * zusätzlichem Erklärungstext); geteilt zwischen Einstellungen und einzelnen Tool-Bildschirmen.
 */
@Composable
internal fun <T> RadioOptionGroup(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: @Composable (T) -> String,
    supportingText: @Composable (T) -> String,
) {
    Column(Modifier.selectableGroup()) {
        options.forEach { option ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectable(selected = option == selected, role = Role.RadioButton) { onSelect(option) }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = option == selected, onClick = null)
                Column(Modifier.padding(start = 12.dp)) {
                    Text(label(option), style = MaterialTheme.typography.bodyLarge)
                    Text(supportingText(option), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** Farbige Kreis-Swatches zur Auswahl der Akzentfarbe. */
@Composable
internal fun AccentColorSwatchRow(accentColor: AccentColor, onAccentColorChange: (AccentColor) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        AccentColor.entries.forEach { option ->
            val selected = option == accentColor
            val name = stringResource(option.label)
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .selectable(selected = selected, role = Role.RadioButton) { onAccentColorChange(option) }
                    .semantics {
                        contentDescription = name
                        this.selected = selected
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(option.swatch)
                        .then(
                            if (selected) {
                                Modifier.border(2.dp, MaterialTheme.colorScheme.onBackground, CircleShape)
                            } else {
                                Modifier
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) {
                        Icon(
                            painterResource(R.drawable.ic_check),
                            contentDescription = null,
                            tint = if (option.swatch.luminance() > 0.5f) Color.Black else Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

/** Zeile mit Bezeichnung und aktuellem Wert; das Tippen öffnet die Auswahl. */
@Composable
internal fun ReminderChoiceRow(label: String, valueText: String, onClick: () -> Unit) {
    val description = stringResource(R.string.edit_choice_option, label, valueText)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClickLabel = description, onClick = onClick)
            .semantics { contentDescription = description },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Text(valueText, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
    }
}

/** Vorlauf-Auswahl mit eigenem Dialogzustand; geteilt zwischen den Einstellungen und der Einführungstour. */
@Composable
internal fun ReminderLeadDaysRow(leadDays: Int, onLeadDaysChange: (Int) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    ReminderChoiceRow(
        label = stringResource(R.string.settings_reminder_lead_days),
        valueText = pluralStringResource(R.plurals.settings_reminder_lead_days_option, leadDays, leadDays),
        onClick = { picking = true },
    )
    if (picking) {
        IntChoiceDialog(
            title = stringResource(R.string.settings_reminder_lead_days),
            options = REMINDER_LEAD_DAYS_OPTIONS,
            selected = leadDays,
            optionLabel = { pluralStringResource(R.plurals.settings_reminder_lead_days_option, it, it) },
            onSelect = {
                onLeadDaysChange(it)
                picking = false
            },
            onDismiss = { picking = false },
        )
    }
}

/**
 * Ganze Zeile als Schalter (Role.Switch), Titel und Unterzeile links, [Switch] rechts; geteilt
 * zwischen den Einstellungen und der Einführungstour.
 */
@Composable
internal fun SwitchSettingRow(title: String, supportingText: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 16.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(supportingText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** Hinweis nach abgelehnter Benachrichtigungsberechtigung (Android 13+), mit Link zu den Systemeinstellungen. */
@Composable
internal fun NotificationPermissionDeniedHint() {
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            stringResource(R.string.settings_notifications_denied_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onClick = { context.openNotificationSettings() }) {
            Text(stringResource(R.string.settings_notifications_open_settings))
        }
    }
}

/** Dialog mit einer einfachen Auswahl aus [options]; [selected] ist vorausgewählt. */
@Composable
internal fun IntChoiceDialog(
    title: String,
    options: List<Int>,
    selected: Int,
    optionLabel: @Composable (Int) -> String,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.selectableGroup()) {
                options.forEach { option ->
                    val text = optionLabel(option)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .selectable(selected = option == selected, role = Role.RadioButton) { onSelect(option) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = option == selected, onClick = null)
                        Text(text, modifier = Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** "Was übertragen wird ▸": klappt den genauen Datenschutztext ein/aus. */
@Composable
internal fun WeatherTransferDetailRow() {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val title = stringResource(R.string.settings_weather_detail_toggle)
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(onClick = { expanded = !expanded })
                .semantics { role = Role.Button },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Icon(
                painterResource(R.drawable.ic_arrow_drop_down),
                contentDescription = stringResource(if (expanded) R.string.cd_collapse_section else R.string.cd_expand_section, title),
                modifier = Modifier.rotate(if (expanded) 180f else 0f),
                tint = MaterialTheme.colorScheme.outline,
            )
        }
        if (expanded) {
            Text(
                stringResource(R.string.about_privacy_bullet_weather_map),
                modifier = Modifier.padding(bottom = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** "Kartenspeicher: N MB [Leeren]": löscht den HTTP-Kachel-Cache und den Session-Zwischenspeicher. */
@Composable
internal fun MapStorageRow(snackbar: SnackbarHostState, scope: CoroutineScope) {
    val context = LocalContext.current
    val resources = LocalResources.current
    var sizeMb by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { sizeMb = tileCacheMegabytes(TileHttpCache.sizeBytes(context)) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.settings_map_storage, sizeMb), style = MaterialTheme.typography.bodyLarge)
        TextButton(
            onClick = {
                TileHttpCache.clear(context)
                sizeMb = 0
                scope.launch { snackbar.showSnackbar(resources.getString(R.string.settings_map_storage_cleared_hint)) }
            },
        ) { Text(stringResource(R.string.settings_map_storage_clear)) }
    }
}

/**
 * Historie der Zuhause-Adressen für die automatische Start-/Ende-Station neuer Touren: Name,
 * Koordinate und Gültigkeitszeitraum je Eintrag, plus ein "Hinzufügen"-Button. Die GPS-Erfassung
 * verwendet [locationEnabled]; bei ausgeschalteter Funktion bietet die Zeile ihre Aktivierung an.
 */
@Composable
internal fun HomeLocationSection(viewModel: HomeLocationViewModel, locationEnabled: Boolean, onEnableLocation: () -> Unit) {
    val locations by viewModel.locations.collectAsStateWithLifecycle()
    val capturingForId by viewModel.capturingForId.collectAsStateWithLifecycle()

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        locations.forEach { location ->
            key(location.id) {
                HomeLocationRow(
                    location = location,
                    locationEnabled = locationEnabled,
                    onEnableLocation = onEnableLocation,
                    capturingForId = capturingForId,
                    captureController = viewModel.locationCapture,
                    onCaptureStart = { viewModel.startCapture(location.id) },
                    onChange = viewModel::save,
                    onDelete = { viewModel.delete(location.id) },
                )
            }
        }
        TextButton(onClick = viewModel::addNew) {
            Icon(painterResource(R.drawable.ic_add), contentDescription = null)
            Text(stringResource(R.string.home_location_add), Modifier.padding(start = 8.dp))
        }
    }
}

/** Eine Zuhause-Adresse: Name, Koordinate und Gültigkeitszeitraum, mit eigener Löschen-Aktion. */
@Composable
private fun HomeLocationRow(
    location: HomeLocation,
    locationEnabled: Boolean,
    onEnableLocation: () -> Unit,
    capturingForId: Long?,
    captureController: LocationCaptureController,
    onCaptureStart: () -> Unit,
    onChange: (HomeLocation) -> Unit,
    onDelete: () -> Unit,
) {
    val locale = currentLocale()

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            OutlinedTextField(
                value = location.name,
                onValueChange = { onChange(location.copy(name = it)) },
                label = { Text(stringResource(R.string.field_name)) },
                placeholder = { Text(stringResource(R.string.home_location_default_name)) },
                singleLine = true,
                modifier = Modifier.weight(1f),
                shape = MaterialTheme.shapes.medium,
            )
            IconButton(onClick = onDelete) {
                Icon(painterResource(R.drawable.ic_delete), contentDescription = stringResource(R.string.home_location_delete))
            }
        }

        val latitude = location.latitude
        val longitude = location.longitude
        if (location.coordinateSource == CoordinateSource.GPS && latitude != null && longitude != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val description = coordinatesContentDescription(latitude, longitude, null, locale)
                Text(
                    formatCoordinates(latitude, longitude, locale),
                    modifier = Modifier.weight(1f).semantics { contentDescription = description },
                    style = MaterialTheme.typography.bodyLarge,
                )
                IconButton(onClick = { onChange(location.copy(latitude = null, longitude = null, coordinateSource = null)) }) {
                    Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.location_remove_coordinates))
                }
            }
        } else {
            // Nur die gerade erfassende Zeile (oder, im Ruhezustand, jede) zeigt den geteilten Controller
            // an - sonst würde z. B. eine Berechtigungsrückfrage für alle Zeilen gleichzeitig aufblitzen.
            if (!locationEnabled) {
                InactiveFeatureButton(stringResource(R.string.location_use_current_button), OptionalFeature.LOCATION, onEnableLocation)
            }
            if (locationEnabled && (capturingForId == null || capturingForId == location.id)) {
                val defaultHandlers = rememberLocationCaptureHandlers(captureController)
                val handlers = remember(defaultHandlers) {
                    LocationCaptureHandlers(
                        onTap = {
                            onCaptureStart()
                            defaultHandlers.onTap()
                        },
                        onContinueRationale = defaultHandlers.onContinueRationale,
                    )
                }
                LocationCaptureSection(
                    controller = captureController,
                    buttonLabel = stringResource(R.string.location_use_current_button),
                    handlers = handlers,
                )
            }
            HomeCoordinatesField(latitude, longitude, locale) { lat, lon, source -> onChange(location.copy(latitude = lat, longitude = lon, coordinateSource = source)) }
        }

        DateField(
            label = stringResource(R.string.home_location_valid_from),
            date = location.validFrom,
            error = null,
            onDateSelected = { onChange(location.copy(validFrom = it)) },
            onClear = location.validFrom?.let { { onChange(location.copy(validFrom = null)) } },
            hint = stringResource(R.string.home_location_valid_from_hint),
        )
        DateField(
            label = stringResource(R.string.home_location_valid_to),
            date = location.validTo,
            error = null,
            onDateSelected = { onChange(location.copy(validTo = it)) },
            onClear = location.validTo?.let { { onChange(location.copy(validTo = null)) } },
            hint = stringResource(R.string.home_location_valid_to_hint),
        )
    }
}

/** Freie Texteingabe der Zuhause-Koordinate; übernimmt erkannte Koordinaten offline wie das Stationsformular. */
@Composable
private fun HomeCoordinatesField(latitude: Double?, longitude: Double?, locale: Locale, onChange: (Double?, Double?, CoordinateSource?) -> Unit) {
    var locationText by rememberSaveable { mutableStateOf(if (latitude != null && longitude != null) "$latitude, $longitude" else "") }
    val feedback = when {
        latitude != null && longitude != null -> stringResource(R.string.station_coordinates_recognized, formatCoordinates(latitude, longitude, locale))
        locationText.isBlank() -> null
        parseLocationText(locationText) == ParsedLocation.ShortLinkUnsupported -> stringResource(R.string.station_coordinates_short_link)
        else -> stringResource(R.string.station_coordinates_not_found)
    }
    OutlinedTextField(
        value = locationText,
        onValueChange = { text ->
            locationText = text
            when (val parsed = parseLocationText(text)) {
                is ParsedLocation.Coordinates -> onChange(parsed.latitude, parsed.longitude, CoordinateSource.ENTERED)
                else -> if (text.isBlank()) onChange(null, null, null)
            }
        },
        label = { Text(stringResource(R.string.field_coordinates)) },
        supportingText = feedback?.let { { Text(it) } },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
    )
}
