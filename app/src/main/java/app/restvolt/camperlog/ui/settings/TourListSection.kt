package app.restvolt.camperlog.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.restvolt.camperlog.R
import app.restvolt.camperlog.ui.SectionCard
import app.restvolt.camperlog.ui.tours.MAX_TOUR_CARD_METRICS
import app.restvolt.camperlog.ui.tours.TourCardMetric

/**
 * Auswahl der Felder in der Kennzahlenzeile der Tourkarten.
 *
 * @param selected die aktiven Felder; mehr als [MAX_TOUR_CARD_METRICS] gibt es nie, weniger als eines auch nicht
 * @param onToggle wird mit dem Feld und dem neuen Zustand aufgerufen
 */
@Composable
fun TourListSection(selected: List<TourCardMetric>, onToggle: (TourCardMetric, Boolean) -> Unit) {
    SectionCard {
        Text(
            stringResource(R.string.settings_tour_list_section),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            stringResource(R.string.settings_tour_list_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TourCardMetric.entries.forEach { metric ->
            val checked = metric in selected
            val enabled = if (checked) selected.size > 1 else selected.size < MAX_TOUR_CARD_METRICS
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(value = checked, enabled = enabled, role = Role.Checkbox) { onToggle(metric, it) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = checked, onCheckedChange = null, enabled = enabled)
                Text(stringResource(metric.labelRes), modifier = Modifier.padding(start = 12.dp))
            }
        }
    }
}

@get:StringRes
private val TourCardMetric.labelRes: Int
    get() = when (this) {
        TourCardMetric.TRAVEL_DAYS -> R.string.field_travel_days
        TourCardMetric.STATIONS -> R.string.stations_title
        TourCardMetric.VEHICLE -> R.string.settings_tour_list_vehicle
        TourCardMetric.NIGHTS -> R.string.field_overnight_stays
        TourCardMetric.DISTANCE -> R.string.label_distance
        TourCardMetric.TOTAL_COST -> R.string.settings_tour_list_total_cost
        TourCardMetric.COST_PER_NIGHT -> R.string.settings_tour_list_cost_per_night
        TourCardMetric.COUNTRIES -> R.string.tour_section_countries
        TourCardMetric.TOUR_TYPE -> R.string.field_tour_type
    }
