package app.restvolt.camperlog.widget

import androidx.glance.appwidget.GlanceAppWidget

/** Empfänger des Widgets "Aktuelle Tour". */
class TourWidgetReceiver : WidgetReceiver() {

    override val glanceAppWidget: GlanceAppWidget = TourWidget()
}
