package app.restvolt.camperlog.ui.settings

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import app.restvolt.camperlog.R
import app.restvolt.camperlog.ui.SectionCard

/** Wahl der Vorlage, die der Checklisten-Shortcut startet: die zuletzt verwendete oder eine feste. */
@Composable
fun ChecklistShortcutSection(state: ChecklistShortcutUiState, onSelect: (Long?) -> Unit) {
    SectionCard {
        Text(
            stringResource(R.string.settings_checklist_shortcut),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            stringResource(R.string.settings_checklist_shortcut_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        RadioGroup(
            options = listOf<Long?>(null) + state.templates.map { it.id },
            selected = state.fixedTemplateId,
            onSelect = onSelect,
            label = { id ->
                if (id == null) stringResource(R.string.settings_checklist_shortcut_last_used) else state.templates.first { it.id == id }.name
            },
        )
    }
}
