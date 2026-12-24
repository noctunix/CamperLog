package app.restvolt.camperlog.widget

import androidx.glance.appwidget.GlanceAppWidget

/** Empfänger des Widgets "Track-Aufnahme". */
class TrackWidgetReceiver : WidgetReceiver() {

    override val glanceAppWidget: GlanceAppWidget = TrackWidget()
}
