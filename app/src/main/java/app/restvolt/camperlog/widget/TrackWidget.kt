package app.restvolt.camperlog.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.components.CircleIconButton
import androidx.glance.appwidget.components.FilledButton
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.height
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import app.restvolt.camperlog.CamperLogApp
import app.restvolt.camperlog.R
import app.restvolt.camperlog.domain.supportedLocale
import app.restvolt.camperlog.tracking.TrackRecordingSettings
import app.restvolt.camperlog.ui.theme.ThemeSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import java.time.Instant

private val COMPACT_SIZE = DpSize(110.dp, 40.dp)
private val WIDE_SIZE = DpSize(250.dp, 40.dp)

/**
 * Widget "Track-Aufnahme": zeigt den Stand der Trackaufzeichnung der laufenden Tour des aktuellen Fahrzeugs
 * und bietet starten, pausieren, fortsetzen und beenden. Starten und Fortsetzen öffnen die App, weil Android
 * einen Standortdienst nicht aus dem Hintergrund starten lässt. Es folgt dem Hell-/Dunkelmodus des Systems,
 * nutzt aber die in der App gewählte Akzentfarbe.
 */
class TrackWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(setOf(COMPACT_SIZE, WIDE_SIZE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val state = loadState(context)
        val failed = TrackWidgetFeedbackStore.of(context).isFailed(Instant.now())
        val accent = ThemeSettings(context).accentColor
        provideContent {
            GlanceTheme(colors = accent.widgetColors()) {
                TrackWidgetContent(state, failed)
            }
        }
    }

    /** Liest den Inhalt; scheitert der Zugriff auf die Daten, erscheint der Zustand ohne Tour und der Fehler wird protokolliert. */
    private suspend fun loadState(context: Context): TrackWidgetState {
        val app = context.applicationContext as CamperLogApp
        return try {
            observeTrackWidgetState(
                app.vehicles,
                app.repository,
                TrackRecordingSettings.get(context),
                System::currentTimeMillis,
                context.getString(R.string.detail_fallback_title),
            ).first()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            app.diagnosticsLog.appendWidgetFailure(error)
            TrackWidgetState.NoTour
        }
    }
}

/** Eine Schaltfläche des Widgets; [label] erscheint nur, wenn Platz für Text ist. */
private class TrackButton(val label: String, val description: String, val icon: Int, val action: Action)

@Composable
private fun TrackWidgetContent(state: TrackWidgetState, failed: Boolean) {
    val context = LocalContext.current
    val wide = LocalSize.current.width >= WIDE_SIZE.width
    val lines = trackWidgetLines(context.resources, supportedLocale(context.resources.configuration.locales[0]), state)
    val bodyIntent = when (state) {
        TrackWidgetState.NoTour -> newTourIntent(context)
        is TrackWidgetState.OfTour -> openTourIntent(context, state.tourId)
    }
    val (primary, stop) = trackButtons(context, state)
    Row(modifier = GlanceModifier.widgetSurface(verticalPadding = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(
            modifier = GlanceModifier.defaultWeight().fillMaxHeight().clickable(actionStartActivity(bodyIntent)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WidgetText(lines.primary, maxLines = 2)
            when {
                failed -> ErrorText(context.getString(R.string.widget_track_failed))
                wide -> lines.secondary?.let { WidgetText(it, secondary = true) }
            }
        }
        Spacer(GlanceModifier.width(8.dp))
        if (wide && stop == null) {
            FilledButton(
                text = primary.label,
                onClick = primary.action,
                modifier = GlanceModifier.height(48.dp).semantics { contentDescription = primary.description },
                icon = ImageProvider(primary.icon),
            )
        } else {
            TrackIconButton(primary, secondaryStyle = false)
        }
        if (wide && stop != null) {
            Spacer(GlanceModifier.width(8.dp))
            TrackIconButton(stop, secondaryStyle = true)
        }
    }
}

@Composable
private fun TrackIconButton(button: TrackButton, secondaryStyle: Boolean) {
    CircleIconButton(
        imageProvider = ImageProvider(button.icon),
        contentDescription = button.description,
        onClick = button.action,
        backgroundColor = if (secondaryStyle) GlanceTheme.colors.secondaryContainer else GlanceTheme.colors.primary,
        contentColor = if (secondaryStyle) GlanceTheme.colors.onSecondaryContainer else GlanceTheme.colors.onPrimary,
    )
}

/** Hauptknopf und, solange eine Aufzeichnung läuft oder pausiert ist, der Knopf zum Beenden. */
private fun trackButtons(context: Context, state: TrackWidgetState): Pair<TrackButton, TrackButton?> {
    val stop = TrackButton(
        context.getString(R.string.track_notification_stop),
        context.getString(R.string.tour_track_stop),
        R.drawable.ic_stop,
        actionRunCallback<StopTrackRecordingCallback>(),
    )
    return when (state) {
        TrackWidgetState.NoTour -> TrackButton(
            context.getString(R.string.tours_new),
            context.getString(R.string.tours_new),
            R.drawable.ic_add,
            actionStartActivity(newTourIntent(context)),
        ) to null
        is TrackWidgetState.Idle -> TrackButton(
            context.getString(R.string.widget_track_start),
            context.getString(R.string.widget_track_start),
            R.drawable.ic_play_arrow,
            actionStartActivity(startTrackingIntent(context, state.tourId)),
        ) to null
        is TrackWidgetState.Recording -> TrackButton(
            context.getString(R.string.track_notification_pause),
            context.getString(R.string.tour_track_pause),
            R.drawable.ic_pause,
            actionRunCallback<PauseTrackRecordingCallback>(),
        ) to stop
        is TrackWidgetState.Paused -> TrackButton(
            context.getString(R.string.widget_track_resume),
            context.getString(R.string.tour_track_resume),
            R.drawable.ic_play_arrow,
            actionStartActivity(startTrackingIntent(context, state.tourId)),
        ) to stop
    }
}
