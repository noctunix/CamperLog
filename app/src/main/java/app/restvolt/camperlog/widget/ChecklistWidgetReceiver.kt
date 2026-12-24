package app.restvolt.camperlog.widget

import androidx.glance.appwidget.GlanceAppWidget

/** Empfänger des Widgets "Checkliste". */
class ChecklistWidgetReceiver : WidgetReceiver() {

    override val glanceAppWidget: GlanceAppWidget = ChecklistWidget()
}
