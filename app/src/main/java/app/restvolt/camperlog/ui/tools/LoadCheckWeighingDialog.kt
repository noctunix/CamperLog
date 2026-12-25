package app.restvolt.camperlog.ui.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.restvolt.camperlog.R
import app.restvolt.camperlog.domain.LoadCheckWeighing
import app.restvolt.camperlog.domain.LoadCheckWeighingError
import app.restvolt.camperlog.domain.LoadCheckWeighingField
import app.restvolt.camperlog.domain.LoadCheckWeighingInput
import app.restvolt.camperlog.domain.MAX_WEIGHT_KG
import app.restvolt.camperlog.domain.formatKg
import app.restvolt.camperlog.domain.toInput
import app.restvolt.camperlog.domain.validate
import app.restvolt.camperlog.ui.DateField
import app.restvolt.camperlog.ui.currentLocale
import java.text.NumberFormat
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Formular einer Kontrollwiegung als Dialog. Gespeichert wird erst, wenn die Eingabe gültig ist.
 *
 * @param original die bearbeitete Kontrollwiegung, `null` erfasst eine neue
 * @param profileName Name des Profils, für das gewogen wird bzw. gewogen wurde
 * @param forecastTotalKg Prognose der Gesamtmasse dieses Profils, oder `null` ohne Prognose
 * @param onDismiss schließt den Dialog
 * @param onSave übernimmt die gültige Eingabe
 * @param onDelete löscht die Kontrollwiegung; nur beim Bearbeiten gesetzt
 */
@Composable
fun LoadCheckWeighingDialog(
    original: LoadCheckWeighing?,
    profileName: String,
    forecastTotalKg: Double?,
    onDismiss: () -> Unit,
    onSave: (LoadCheckWeighingInput) -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    val locale = currentLocale()
    var input by remember { mutableStateOf(original?.toInput() ?: LoadCheckWeighingInput(weighedOn = LocalDate.now())) }
    var touched by remember { mutableStateOf(false) }
    val errors = if (touched) input.validate() else emptyMap()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(if (original == null) R.string.load_check_dialog_title_add else R.string.load_check_dialog_title_edit))
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = forecastTotalKg?.let { stringResource(R.string.load_check_dialog_forecast, profileName, formatKg(it.roundToInt(), locale)) }
                        ?: stringResource(R.string.load_check_dialog_no_forecast, profileName),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                DateField(
                    label = stringResource(R.string.field_weighing_date),
                    date = input.weighedOn,
                    error = errors[LoadCheckWeighingField.DATE]?.let { checkWeighingErrorText(it, locale) },
                    onDateSelected = { input = input.copy(weighedOn = it) },
                )
                Text(
                    stringResource(R.string.load_check_dialog_weights_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                WeightField(
                    label = stringResource(R.string.load_result_total),
                    value = input.totalKg,
                    error = errors[LoadCheckWeighingField.TOTAL]?.let { checkWeighingErrorText(it, locale) },
                    onValueChange = { input = input.copy(totalKg = it) },
                )
                WeightField(
                    label = stringResource(R.string.vehicle_axle_front),
                    value = input.frontAxleKg,
                    error = errors[LoadCheckWeighingField.FRONT_AXLE]?.let { checkWeighingErrorText(it, locale) },
                    onValueChange = { input = input.copy(frontAxleKg = it) },
                )
                WeightField(
                    label = stringResource(R.string.vehicle_axle_rear),
                    value = input.rearAxleKg,
                    error = errors[LoadCheckWeighingField.REAR_AXLE]?.let { checkWeighingErrorText(it, locale) },
                    onValueChange = { input = input.copy(rearAxleKg = it) },
                )
                OutlinedTextField(
                    value = input.note,
                    onValueChange = { input = input.copy(note = it) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.field_notes)) },
                    isError = errors.containsKey(LoadCheckWeighingField.NOTE),
                    supportingText = errors[LoadCheckWeighingField.NOTE]?.let { { Text(checkWeighingErrorText(it, locale)) } },
                    maxLines = 4,
                )
                if (onDelete != null) {
                    TextButton(onClick = onDelete) { Text(stringResource(R.string.load_check_delete_action)) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                touched = true
                if (input.validate().isEmpty()) {
                    onSave(input)
                    onDismiss()
                }
            }) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun WeightField(label: String, value: String, error: String?, onValueChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        trailingIcon = { Text("kg", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) },
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
        shape = MaterialTheme.shapes.medium,
    )
}

@Composable
private fun checkWeighingErrorText(error: LoadCheckWeighingError, locale: Locale): String = when (error) {
    LoadCheckWeighingError.REQUIRED -> stringResource(R.string.error_date_required)
    LoadCheckWeighingError.DATE_IN_FUTURE -> stringResource(R.string.load_check_error_date_future)
    LoadCheckWeighingError.INVALID_NUMBER -> stringResource(R.string.error_invalid_number)
    LoadCheckWeighingError.NOT_POSITIVE -> stringResource(R.string.error_must_be_positive, "kg")
    LoadCheckWeighingError.TOO_LARGE -> stringResource(R.string.error_value_too_large, "${NumberFormat.getIntegerInstance(locale).format(MAX_WEIGHT_KG)} kg")
    LoadCheckWeighingError.AXLE_MISSING -> stringResource(R.string.load_check_error_axle_missing)
    LoadCheckWeighingError.MEASUREMENT_REQUIRED -> stringResource(R.string.load_check_error_measurement_required)
    LoadCheckWeighingError.TOO_LONG -> stringResource(R.string.error_text_too_long)
}
