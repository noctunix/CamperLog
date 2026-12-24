package app.restvolt.camperlog.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.CheckBox
import androidx.glance.appwidget.CheckboxDefaults
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.components.FilledButton
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.itemsIndexed
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.TextDecoration
import androidx.glance.text.TextStyle
import app.restvolt.camperlog.CamperLogApp
import app.restvolt.camperlog.R
import app.restvolt.camperlog.domain.Checklist
import app.restvolt.camperlog.domain.ChecklistItem
import app.restvolt.camperlog.domain.checkedCount
import app.restvolt.camperlog.domain.isComplete
import app.restvolt.camperlog.ui.theme.ThemeSettings
import kotlinx.coroutines.CancellationException
import java.time.Instant
import java.time.ZoneId

private val COMPACT_SIZE = DpSize(110.dp, 110.dp)
private val FULL_SIZE = DpSize(250.dp, 200.dp)

/**
 * Widget "Checkliste": die begonnene Checkliste der Shortcut-Vorlage im aktuellen Fahrzeug mit abhakbaren
 * Punkten, sonst ein Knopf, der sie startet. Es folgt dem Hell-/Dunkelmodus des Systems, nutzt aber die in der
 * App gewählte Akzentfarbe.
 */
class ChecklistWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(setOf(COMPACT_SIZE, FULL_SIZE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val state = loadState(context)
        val accent = ThemeSettings(context).accentColor
        provideContent {
            GlanceTheme(colors = accent.widgetColors()) {
                ChecklistWidgetContent(state)
            }
        }
    }

    /** Liest den Inhalt; scheitert der Zugriff auf die Daten, erscheint ein Hinweis und der Fehler wird protokolliert. */
    private suspend fun loadState(context: Context): ChecklistWidgetState {
        val app = context.applicationContext as CamperLogApp
        return try {
            loadChecklistWidgetState(
                vehicles = app.vehicles,
                tours = app.repository,
                templates = app.checklistTemplates,
                checklists = app.checklists,
                shortcutSettings = app.checklistShortcutSettings,
                feedbackStore = ChecklistWidgetFeedbackStore.of(context),
                now = Instant.now(),
                zone = ZoneId.systemDefault(),
            )
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            app.diagnosticsLog.appendWidgetFailure(error)
            ChecklistWidgetState.LoadFailed
        }
    }
}

@Composable
private fun ChecklistWidgetContent(state: ChecklistWidgetState) {
    val context = LocalContext.current
    val size = LocalSize.current
    val full = size.width >= FULL_SIZE.width && size.height >= FULL_SIZE.height
    Column(modifier = GlanceModifier.widgetSurface()) {
        when (state) {
            ChecklistWidgetState.NoTemplate -> MessageBody(context, context.getString(R.string.widget_checklist_no_template), openChecklistTemplatesIntent(context))
            ChecklistWidgetState.DemoVehicle -> MessageBody(context, context.getString(R.string.widget_checklist_demo), openAppIntent(context))
            ChecklistWidgetState.LoadFailed -> MessageBody(context, context.getString(R.string.widget_checklist_load_failed), openAppIntent(context))
            is ChecklistWidgetState.Start -> StartBody(context, state)
            is ChecklistWidgetState.Shown -> ShownBody(context, state, full)
        }
    }
}

@Composable
private fun MessageBody(context: Context, text: String, intent: Intent) {
    Column(
        modifier = GlanceModifier.fillMaxSize().clickable(actionStartActivity(intent)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WidgetText(context.getString(R.string.widget_checklist_label), bold = true)
        WidgetText(text, secondary = true)
    }
}

/** Kopfzeile von genau 48 dp: Titel und eine Statuszeile; ein Tipp öffnet [onClick]. */
@Composable
private fun Header(title: String, onClick: Action, status: @Composable () -> Unit) {
    Column(
        modifier = GlanceModifier.fillMaxWidth().height(48.dp).clickable(onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WidgetText(title, bold = true)
        status()
    }
}

@Composable
private fun StartBody(context: Context, state: ChecklistWidgetState.Start) {
    Header(state.templateName, actionStartActivity(startChecklistIntent(context, state.templateId))) {
        if (state.failed) ErrorText(context.getString(R.string.widget_checklist_not_started))
    }
    FilledButton(
        text = context.getString(R.string.widget_checklist_start),
        onClick = actionRunCallback<StartChecklistCallback>(actionParametersOf(TemplateIdKey to state.templateId, VehicleIdKey to state.vehicleId)),
        modifier = GlanceModifier.fillMaxWidth().height(48.dp)
            .semantics { contentDescription = context.getString(R.string.tours_pinned_checklist_start_cd, state.templateName) },
    )
}

@Composable
private fun ColumnScope.ShownBody(context: Context, state: ChecklistWidgetState.Shown, full: Boolean) {
    val checklist = state.checklist
    Header(checklist.title, actionStartActivity(openChecklistIntent(context, checklist.id))) {
        when {
            state.failed -> ErrorText(context.getString(R.string.widget_checklist_not_saved))
            checklist.isComplete -> WidgetText(context.getString(R.string.widget_checklist_all_done), secondary = true)
            else -> WidgetText(context.resources.getQuantityString(R.plurals.widget_checklist_progress, checklist.items.size, checklist.checkedCount, checklist.items.size), secondary = true)
        }
    }
    if (full) {
        LazyColumn(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
            itemsIndexed(checklist.items, itemId = { position, _ -> position.toLong() }) { position, item ->
                ItemRow(context, checklist, position, item)
            }
        }
    } else {
        val next = checklist.items.indexOfFirst { !it.checked }
        if (next >= 0) ItemRow(context, checklist, next, checklist.items[next])
    }
}

@Composable
private fun ItemRow(context: Context, checklist: Checklist, position: Int, item: ChecklistItem) {
    val description = context.getString(if (item.checked) R.string.widget_checklist_item_done_cd else R.string.widget_checklist_item_open_cd, item.text)
    val parameters = actionParametersOf(
        ChecklistIdKey to checklist.id,
        ItemPositionKey to position,
        ItemTextKey to item.text,
        ItemCheckedKey to !item.checked,
    )
    CheckBox(
        checked = item.checked,
        onCheckedChange = actionRunCallback<ToggleChecklistItemCallback>(parameters),
        modifier = GlanceModifier.fillMaxWidth().height(48.dp).semantics { contentDescription = description },
        text = item.text,
        style = TextStyle(
            color = if (item.checked) GlanceTheme.colors.onSurfaceVariant else GlanceTheme.colors.onSurface,
            fontSize = 13.sp,
            textDecoration = if (item.checked) TextDecoration.LineThrough else TextDecoration.None,
        ),
        colors = CheckboxDefaults.colors(checkedColor = GlanceTheme.colors.primary, uncheckedColor = GlanceTheme.colors.onSurfaceVariant),
        maxLines = 2,
    )
}
