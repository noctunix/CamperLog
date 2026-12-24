package app.restvolt.camperlog.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.components.FilledButton
import androidx.glance.appwidget.components.OutlineButton
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.restvolt.camperlog.CamperLogApp
import app.restvolt.camperlog.R
import app.restvolt.camperlog.ui.labelRes
import app.restvolt.camperlog.ui.theme.ThemeSettings
import kotlinx.coroutines.CancellationException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private val COMPACT_SIZE = DpSize(110.dp, 110.dp)
private val FULL_SIZE = DpSize(250.dp, 200.dp)

/** Zeilen, die der kompakte Zuschnitt zeigt; neben dem 48-dp-Kopf passt in eine 2x2-Fläche nur eine 48-dp-Zeile. */
private const val COMPACT_ROWS = 1

/**
 * Widget "Bordbuch": je Bordbuch-Art des aktuellen Fahrzeugs das jüngste Datum und ein Knopf, der sie
 * für heute einträgt. Es folgt dem Hell-/Dunkelmodus des Systems, nutzt aber die in der App gewählte Akzentfarbe.
 */
class LogbookWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(setOf(COMPACT_SIZE, FULL_SIZE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val state = loadState(context)
        val accent = ThemeSettings(context).accentColor
        provideContent {
            GlanceTheme(colors = accent.widgetColors()) {
                LogbookWidgetContent(state)
            }
        }
    }

    /** Liest den Inhalt; scheitert der Zugriff auf die Daten, erscheint der leere Zustand und der Fehler wird protokolliert. */
    private suspend fun loadState(context: Context): LogbookWidgetState {
        val app = context.applicationContext as CamperLogApp
        return try {
            loadLogbookWidgetState(
                vehicles = app.vehicles,
                logs = app.logbook,
                feedbackStore = LogbookWidgetFeedbackStore.of(context),
                now = Instant.now(),
                zone = ZoneId.systemDefault(),
                fallbackName = context.getString(R.string.vehicle_default_name),
            )
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            app.diagnosticsLog.appendWidgetFailure(error)
            LogbookWidgetState.Empty
        }
    }
}

@Composable
private fun LogbookWidgetContent(state: LogbookWidgetState) {
    val context = LocalContext.current
    val size = LocalSize.current
    val full = size.width >= FULL_SIZE.width && size.height >= FULL_SIZE.height
    Column(modifier = GlanceModifier.widgetSurface()) {
        val headerModifier = GlanceModifier.fillMaxWidth().clickable(actionStartActivity(openLogbookIntent(context)))
        when (state) {
            LogbookWidgetState.Empty -> Column(modifier = headerModifier.defaultWeight()) {
                WidgetText(context.getString(R.string.logbook_title), bold = true)
                WidgetText(context.getString(R.string.widget_logbook_empty), secondary = true)
            }
            is LogbookWidgetState.Shown -> {
                val title = if (full) context.getString(R.string.widget_logbook_title, state.vehicleName) else context.getString(R.string.logbook_title)
                Row(modifier = headerModifier.height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                    WidgetText(title, bold = true)
                }
                if (full) {
                    LazyColumn(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                        items(state.rows, itemId = { it.type.ordinal.toLong() }) { row -> FullRow(context, state.vehicleId, row) }
                    }
                } else {
                    state.rows.take(COMPACT_ROWS).forEach { row -> CompactRow(context, state.vehicleId, row) }
                }
            }
        }
    }
}

private fun rowParameters(vehicleId: Long, row: LogWidgetRow) =
    actionParametersOf(VehicleIdKey to vehicleId, LogTypeKey to row.type.name)

@Composable
private fun FullRow(context: Context, vehicleId: Long, row: LogWidgetRow) {
    val label = context.getString(row.type.labelRes)
    val parameters = rowParameters(vehicleId, row)
    Row(modifier = GlanceModifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = GlanceModifier.defaultWeight()) {
            WidgetText(label, bold = true)
            StatusText(context, row)
        }
        Spacer(GlanceModifier.width(8.dp))
        when (row.feedback) {
            is LogRowFeedback.Recorded, is LogRowFeedback.UndoFailed -> OutlineButton(
                text = context.getString(R.string.action_undo),
                contentColor = GlanceTheme.colors.primary,
                onClick = actionRunCallback<UndoLogEntryCallback>(parameters),
                modifier = GlanceModifier.height(48.dp).semantics { contentDescription = context.getString(R.string.widget_logbook_undo_named, label) },
            )
            null, is LogRowFeedback.RecordFailed -> FilledButton(
                text = context.getString(R.string.logbook_today),
                onClick = actionRunCallback<RecordLogEntryCallback>(parameters),
                modifier = GlanceModifier.height(48.dp).semantics { contentDescription = context.getString(R.string.logbook_quick_record_today_cd, label) },
            )
        }
    }
}

@Composable
private fun StatusText(context: Context, row: LogWidgetRow) {
    when (row.feedback) {
        is LogRowFeedback.Recorded -> WidgetText(context.getString(R.string.widget_logbook_recorded), secondary = true)
        is LogRowFeedback.RecordFailed -> ErrorText(context.getString(R.string.widget_logbook_record_failed))
        is LogRowFeedback.UndoFailed -> ErrorText(context.getString(R.string.widget_logbook_undo_failed))
        null -> WidgetText(lastRecordedText(context.resources, row.lastDate, LocalDate.now()), secondary = true)
    }
}

@Composable
private fun ErrorText(text: String) {
    Text(text = text, style = TextStyle(color = GlanceTheme.colors.error, fontSize = 13.sp, fontWeight = FontWeight.Normal), maxLines = 1)
}

/** Zeile des kompakten Zuschnitts: ein einziger Knopf, dessen Beschriftung den Zustand der Zeile trägt. */
@Composable
private fun CompactRow(context: Context, vehicleId: Long, row: LogWidgetRow) {
    val label = context.getString(row.type.labelRes)
    val parameters = rowParameters(vehicleId, row)
    val modifier = GlanceModifier.fillMaxWidth().height(48.dp)
    when (row.feedback) {
        is LogRowFeedback.Recorded, is LogRowFeedback.UndoFailed -> {
            val undo = context.getString(R.string.widget_logbook_undo_named, label)
            OutlineButton(
                text = undo,
                contentColor = GlanceTheme.colors.primary,
                onClick = actionRunCallback<UndoLogEntryCallback>(parameters),
                modifier = modifier.semantics { contentDescription = undo },
            )
        }
        null, is LogRowFeedback.RecordFailed -> FilledButton(
            text = if (row.feedback == null) label else context.getString(R.string.widget_logbook_record_failed),
            onClick = actionRunCallback<RecordLogEntryCallback>(parameters),
            modifier = modifier.semantics { contentDescription = context.getString(R.string.logbook_quick_record_today_cd, label) },
        )
    }
}
