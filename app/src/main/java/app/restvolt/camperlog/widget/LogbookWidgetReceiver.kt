package app.restvolt.camperlog.widget

import androidx.glance.appwidget.GlanceAppWidget

/** Empfänger des Widgets "Bordbuch". */
class LogbookWidgetReceiver : WidgetReceiver() {

    override val glanceAppWidget: GlanceAppWidget = LogbookWidget()
}
