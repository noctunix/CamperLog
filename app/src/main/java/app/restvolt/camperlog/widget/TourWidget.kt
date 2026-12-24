package app.restvolt.camperlog.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.components.FilledButton
import androidx.glance.appwidget.components.OutlineButton
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.material3.ColorProviders
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.restvolt.camperlog.CamperLogApp
import app.restvolt.camperlog.R
import app.restvolt.camperlog.domain.supportedLocale
import app.restvolt.camperlog.ui.theme.AccentColor
import app.restvolt.camperlog.ui.theme.ThemeSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import java.time.LocalDate

private val SMALL_SIZE = DpSize(110.dp, 40.dp)
private val FULL_SIZE = DpSize(250.dp, 110.dp)

/**
 * Widget "Aktuelle Tour": die laufende oder zuletzt beendete Tour des aktuellen Fahrzeugs. Es folgt dem
 * Hell-/Dunkelmodus des Systems, nutzt aber die in der App gewählte Akzentfarbe.
 */
class TourWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(setOf(SMALL_SIZE, FULL_SIZE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val state = loadState(context)
        val accent = ThemeSettings(context).accentColor
        provideContent {
            GlanceTheme(colors = accent.widgetColors()) {
                TourWidgetContent(state)
            }
        }
    }

    /** Liest den Inhalt; scheitert der Zugriff auf die Daten, erscheint der leere Zustand und der Fehler wird protokolliert. */
    private suspend fun loadState(context: Context): TourWidgetState {
        val app = context.applicationContext as CamperLogApp
        return try {
            observeTourWidgetState(app.vehicles, app.repository, app.stations, LocalDate::now, context.getString(R.string.detail_fallback_title)).first()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            app.diagnosticsLog.appendWidgetFailure(error)
            TourWidgetState.Empty
        }
    }
}

private fun AccentColor.widgetColors() = ColorProviders(light = light, dark = dark)

@Composable
private fun TourWidgetContent(state: TourWidgetState) {
    val context = LocalContext.current
    val size = LocalSize.current
    val full = size.width >= FULL_SIZE.width && size.height >= FULL_SIZE.height
    val bodyIntent = when (state) {
        is TourWidgetState.Shown -> openTourIntent(context, state.tourId)
        TourWidgetState.Empty -> newTourIntent(context)
    }
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(20.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Column(modifier = GlanceModifier.fillMaxWidth().defaultWeight().clickable(actionStartActivity(bodyIntent))) {
            TourWidgetText(context, state, full)
        }
        if (full) {
            Spacer(GlanceModifier.height(4.dp))
            TourWidgetButtons(context, state)
        }
    }
}

@Composable
private fun TourWidgetText(context: Context, state: TourWidgetState, full: Boolean) {
    val resources = context.resources
    val locale = supportedLocale(resources.configuration.locales[0])
    when (state) {
        TourWidgetState.Empty -> WidgetText(resources.getString(R.string.widget_tour_empty), bold = true)
        is TourWidgetState.Shown -> {
            val lines = tourWidgetLines(resources, locale, state, withNights = full)
            WidgetText(state.title, bold = true)
            WidgetText(lines.status, secondary = true)
            if (full) lines.figures?.let { WidgetText(it, secondary = true) }
        }
    }
}

@Composable
private fun WidgetText(text: String, bold: Boolean = false, secondary: Boolean = false) {
    Text(
        text = text,
        style = TextStyle(
            color = if (secondary) GlanceTheme.colors.onSurfaceVariant else GlanceTheme.colors.onSurface,
            fontSize = if (bold) 16.sp else 13.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        ),
        maxLines = 1,
    )
}

@Composable
private fun TourWidgetButtons(context: Context, state: TourWidgetState) {
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val buttonModifier = GlanceModifier.defaultWeight().height(48.dp)
        when (state) {
            TourWidgetState.Empty -> FilledButton(
                text = context.getString(R.string.tours_new),
                onClick = actionStartActivity(newTourIntent(context)),
                modifier = buttonModifier,
                icon = ImageProvider(R.drawable.ic_add),
            )
            is TourWidgetState.Running -> {
                StopButton(context, buttonModifier)
                Spacer(GlanceModifier.width(8.dp))
                DiaryButton(context, state.tourId, buttonModifier)
            }
            is TourWidgetState.Finished -> {
                FilledButton(
                    text = context.getString(R.string.tours_new),
                    onClick = actionStartActivity(newTourIntent(context)),
                    modifier = buttonModifier,
                    icon = ImageProvider(R.drawable.ic_add),
                )
                Spacer(GlanceModifier.width(8.dp))
                DiaryButton(context, state.tourId, buttonModifier)
            }
        }
    }
}

@Composable
private fun StopButton(context: Context, modifier: GlanceModifier) {
    FilledButton(
        text = context.getString(R.string.widget_add_stop),
        onClick = actionStartActivity(newStopIntent(context)),
        modifier = modifier.semantics { contentDescription = context.getString(R.string.stations_add_stop) },
        icon = ImageProvider(R.drawable.ic_add),
    )
}

@Composable
private fun DiaryButton(context: Context, tourId: Long, modifier: GlanceModifier) {
    OutlineButton(
        text = context.getString(R.string.widget_add_diary),
        contentColor = GlanceTheme.colors.primary,
        onClick = actionStartActivity(newDiaryEntryIntent(context, tourId)),
        modifier = modifier.semantics { contentDescription = context.getString(R.string.diary_add_entry) },
        icon = ImageProvider(R.drawable.ic_add),
    )
}
