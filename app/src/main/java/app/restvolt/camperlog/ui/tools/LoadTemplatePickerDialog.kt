package app.restvolt.camperlog.ui.tools

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.restvolt.camperlog.R
import app.restvolt.camperlog.domain.LOAD_TEMPLATES
import app.restvolt.camperlog.domain.LoadCategory
import app.restvolt.camperlog.domain.LoadTemplate
import app.restvolt.camperlog.ui.BackTopBar
import app.restvolt.camperlog.ui.labelRes
import java.util.Locale

/**
 * Vollbild-Auswahl der Beladungs-Vorlagen, nach Kategorie gruppiert. Vorlagen, deren Name in
 * [existingNames] steht, sind als "schon im Plan" markiert und starten abgewählt.
 *
 * @param existingNames Namen der Gegenstände, die das Fahrzeug bereits hat
 * @param locale bestimmt das Zahlenformat der typischen Massen
 * @param onDismiss schließt die Auswahl ohne Änderung
 * @param onConfirm bekommt die gewählten Vorlagen in Katalogreihenfolge und deren angezeigte Namen je Schlüssel
 */
@Composable
fun LoadTemplatePickerDialog(
    existingNames: Set<String>,
    locale: Locale,
    onDismiss: () -> Unit,
    onConfirm: (List<LoadTemplate>, Map<String, String>) -> Unit,
) {
    val names = LOAD_TEMPLATES.associate { it.key to stringResource(it.nameRes) }
    val existing = remember(existingNames) { existingNames.map { it.trim().lowercase(locale) }.toSet() }
    var selected by remember { mutableStateOf(emptySet<String>()) }
    val chosen = LOAD_TEMPLATES.filter { it.key in selected }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                topBar = { BackTopBar(title = stringResource(R.string.load_templates_title), onBack = onDismiss) },
                bottomBar = {
                    Button(
                        onClick = { onConfirm(chosen, names) },
                        enabled = chosen.isNotEmpty(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                            .heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.load_templates_confirm, chosen.size)) }
                },
            ) { padding ->
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = padding.calculateTopPadding() + 8.dp,
                        bottom = padding.calculateBottomPadding() + 8.dp,
                    ),
                ) {
                    item(key = "hint") {
                        Text(
                            stringResource(R.string.load_templates_hint),
                            modifier = Modifier.padding(bottom = 8.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    LoadCategory.entries.forEach { category ->
                        val templates = LOAD_TEMPLATES.filter { it.category == category }
                        if (templates.isEmpty()) return@forEach
                        item(key = "heading_$category") {
                            Text(
                                stringResource(category.labelRes),
                                modifier = Modifier
                                    .padding(top = 16.dp, bottom = 4.dp)
                                    .semantics { heading() },
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        items(templates.size, key = { templates[it].key }) { index ->
                            val template = templates[index]
                            val name = names.getValue(template.key)
                            TemplateRow(
                                name = name,
                                massGrams = template.massGrams,
                                alreadyInPlan = name.trim().lowercase(locale) in existing,
                                checked = template.key in selected,
                                locale = locale,
                                onCheckedChange = { checked ->
                                    selected = if (checked) selected + template.key else selected - template.key
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TemplateRow(
    name: String,
    massGrams: Long,
    alreadyInPlan: Boolean,
    checked: Boolean,
    locale: Locale,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onCheckedChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge)
            if (alreadyInPlan) {
                Text(
                    stringResource(R.string.load_templates_already_in_plan),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            stringResource(R.string.load_templates_typical_mass, formatMassKg(massGrams, locale)),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Anzeigename der Vorlage; jeder Schlüssel des Katalogs hat eine Ressource. */
@get:StringRes
val LoadTemplate.nameRes: Int
    get() = checkNotNull(TEMPLATE_NAME_RES[key]) { "Keine Ressource für die Vorlage $key" }

private val TEMPLATE_NAME_RES: Map<String, Int> = mapOf(
    "awning" to R.string.load_template_awning,
    "bike_rack" to R.string.load_template_bike_rack,
    "tow_bar" to R.string.load_template_tow_bar,
    "solar_panels" to R.string.load_template_solar_panels,
    "lithium_battery" to R.string.load_template_lithium_battery,
    "agm_battery" to R.string.load_template_agm_battery,
    "satellite_dish" to R.string.load_template_satellite_dish,
    "roof_air_conditioner" to R.string.load_template_roof_air_conditioner,
    "inverter" to R.string.load_template_inverter,
    "bike" to R.string.load_template_bike,
    "e_bike" to R.string.load_template_e_bike,
    "camping_table" to R.string.load_template_camping_table,
    "camping_chair" to R.string.load_template_camping_chair,
    "grill" to R.string.load_template_grill,
    "levelling_ramps" to R.string.load_template_levelling_ramps,
    "cable_reel" to R.string.load_template_cable_reel,
    "water_hose" to R.string.load_template_water_hose,
    "tools" to R.string.load_template_tools,
    "awning_tent" to R.string.load_template_awning_tent,
    "snow_chains" to R.string.load_template_snow_chains,
    "sand_ladders" to R.string.load_template_sand_ladders,
    "gas_bottle_steel_11" to R.string.load_template_gas_bottle_steel_11,
    "gas_bottle_steel_5" to R.string.load_template_gas_bottle_steel_5,
    "gas_bottle_alu_11" to R.string.load_template_gas_bottle_alu_11,
    "food" to R.string.load_template_food,
    "water_crate" to R.string.load_template_water_crate,
    "beer_crate" to R.string.load_template_beer_crate,
    "kitchen" to R.string.load_template_kitchen,
    "clothing" to R.string.load_template_clothing,
    "bedding" to R.string.load_template_bedding,
    "bathroom" to R.string.load_template_bathroom,
    "adult" to R.string.load_template_adult,
    "child" to R.string.load_template_child,
    "toddler" to R.string.load_template_toddler,
    "dog_large" to R.string.load_template_dog_large,
    "dog_medium" to R.string.load_template_dog_medium,
    "dog_small" to R.string.load_template_dog_small,
    "cat" to R.string.load_template_cat,
)
