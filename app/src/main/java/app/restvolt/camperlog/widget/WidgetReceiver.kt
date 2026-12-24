package app.restvolt.camperlog.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import app.restvolt.camperlog.CamperLogApp

/** Gemeinsame Basis der Widget-Empfänger: Mitternachts-Job und Beobachtung laufen, solange irgendein Widget platziert ist. */
abstract class WidgetReceiver : GlanceAppWidgetReceiver() {

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetMidnightScheduler(context).schedule()
        (context.applicationContext as CamperLogApp).startWidgetUpdates()
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        (context.applicationContext as CamperLogApp).stopWidgetUpdatesIfUnused()
    }
}
