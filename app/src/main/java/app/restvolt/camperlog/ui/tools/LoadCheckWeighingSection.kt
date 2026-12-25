package app.restvolt.camperlog.ui.tools

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.restvolt.camperlog.R
import app.restvolt.camperlog.domain.LoadCheckWeighing
import app.restvolt.camperlog.domain.WeighingComparison
import app.restvolt.camperlog.domain.formatDate
import app.restvolt.camperlog.domain.formatKg
import app.restvolt.camperlog.domain.frontComparison
import app.restvolt.camperlog.domain.hasLargeDeviation
import app.restvolt.camperlog.domain.rearComparison
import app.restvolt.camperlog.domain.totalComparison
import app.restvolt.camperlog.ui.SectionCard
import app.restvolt.camperlog.ui.SectionHeading
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private const val PERCENT_DISPLAY_THRESHOLD = 0.05

/**
 * Liste der Kontrollwiegungen, die neueste zuerst, mit dem Knopf zum Eintragen.
 *
 * @param weighings die Kontrollwiegungen in der anzuzeigenden Reihenfolge
 * @param canAdd ob eine neue erfasst werden kann; `false`, solange kein Profil gewählt ist
 * @param locale Sprache für Zahlen und Datum
 * @param onAdd öffnet das Formular für eine neue Kontrollwiegung
 * @param onEdit öffnet das Formular der angetippten Kontrollwiegung
 * @param onEditVehicle öffnet das Fahrzeugformular für eine neue Grundwiegung
 */
@Composable
internal fun CheckWeighingsSection(
    weighings: List<LoadCheckWeighing>,
    canAdd: Boolean,
    locale: Locale,
    onAdd: () -> Unit,
    onEdit: (LoadCheckWeighing) -> Unit,
    onEditVehicle: () -> Unit,
) {
    SectionCard {
        SectionHeading(stringResource(R.string.load_check_title))
        Text(
            stringResource(R.string.load_check_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (weighings.isEmpty()) {
            Text(stringResource(R.string.load_check_empty), style = MaterialTheme.typography.bodyLarge)
        }
        weighings.forEach { weighing ->
            CheckWeighingRow(weighing, locale, onClick = { onEdit(weighing) }, onEditVehicle = onEditVehicle)
        }
        Button(onClick = onAdd, enabled = canAdd) { Text(stringResource(R.string.load_check_add)) }
    }
}

@Composable
private fun CheckWeighingRow(weighing: LoadCheckWeighing, locale: Locale, onClick: () -> Unit, onEditVehicle: () -> Unit) {
    val comparisons = listOfNotNull(
        weighing.totalComparison?.let { stringResource(R.string.load_result_total) to it },
        weighing.frontComparison?.let { stringResource(R.string.vehicle_axle_front) to it },
        weighing.rearComparison?.let { stringResource(R.string.vehicle_axle_rear) to it },
    )
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(onClickLabel = stringResource(R.string.load_check_dialog_title_edit), onClick = onClick),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                stringResource(R.string.load_check_row_header, formatDate(weighing.weighedOn, locale), weighing.profileName),
                style = MaterialTheme.typography.titleSmall,
            )
            comparisons.forEach { (label, comparison) ->
                Text(comparisonText(label, comparison, locale), style = MaterialTheme.typography.bodyMedium)
            }
            if (weighing.note.isNotBlank()) {
                Text(
                    weighing.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (weighing.hasLargeDeviation) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    painterResource(R.drawable.ic_warning),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
                Text(
                    stringResource(R.string.load_check_large_deviation),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            TextButton(onClick = onEditVehicle) { Text(stringResource(R.string.vehicle_edit_action)) }
        }
    }
}

@Composable
private fun comparisonText(label: String, comparison: WeighingComparison, locale: Locale): String {
    val measured = formatKg(comparison.measuredKg, locale)
    val forecast = comparison.forecastKg
    val deviation = comparison.deviationKg
    if (forecast == null || deviation == null) return stringResource(R.string.load_check_value_measured_only, label, measured)
    val forecastText = formatKg(forecast.roundToInt(), locale)
    val deviationText = formatSignedKg(deviation, locale)
    val percent = comparison.deviationPercent
        ?: return stringResource(R.string.load_check_value_no_percent, label, forecastText, measured, deviationText)
    return stringResource(R.string.load_check_value, label, forecastText, measured, deviationText, formatSignedPercent(percent, locale))
}

/** Signierte Prozentzahl mit einer Nachkommastelle ohne Prozentzeichen, z. B. `+2,5` oder `-6,0`; Werte unter 0,05 zeigen `0,0`. */
private fun formatSignedPercent(percent: Double, locale: Locale): String {
    val format = NumberFormat.getNumberInstance(locale).apply {
        minimumFractionDigits = 1
        maximumFractionDigits = 1
    }
    if (abs(percent) < PERCENT_DISPLAY_THRESHOLD) return format.format(0.0)
    val text = format.format(percent)
    return if (percent > 0) "+$text" else text
}
