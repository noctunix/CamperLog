package app.restvolt.camperlog.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import app.restvolt.camperlog.CamperLogApp

/** Empfänger des Widgets "Aktuelle Tour"; steuert Mitternachts-Job und Beobachtung nach dem ersten und letzten Widget. */
class TourWidgetReceiver : GlanceAppWidgetReceiver() {

    override val glanceAppWidget: GlanceAppWidget = TourWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        TourWidgetMidnightScheduler(context).schedule()
        (context.applicationContext as CamperLogApp).startTourWidgetUpdates()
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        TourWidgetMidnightScheduler(context).cancel()
        (context.applicationContext as CamperLogApp).stopTourWidgetUpdates()
    }
}
