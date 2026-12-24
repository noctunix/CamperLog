package app.restvolt.camperlog.widget

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import app.restvolt.camperlog.tracking.TrackRecordingSettings

/**
 * Schaltet den Empfänger des Widgets "Track-Aufnahme" ein oder aus. Ist er aus, bietet ihn die
 * Widget-Auswahl nicht an und eine schon platzierte Instanz verschwindet vom Startbildschirm.
 *
 * @param context beliebiger Context der App
 * @param enabled `true` bei eingeschaltetem Schalter "Trackaufzeichnung"
 */
fun setTrackWidgetEnabled(context: Context, enabled: Boolean) {
    context.packageManager.setComponentEnabledSetting(
        ComponentName(context, TrackWidgetReceiver::class.java),
        if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
        PackageManager.DONT_KILL_APP,
    )
}

/**
 * Gleicht den Empfänger mit dem gespeicherten Schalter "Trackaufzeichnung" ab, etwa nach dem Einspielen einer
 * Sicherung oder einem Update.
 *
 * @param context beliebiger Context der App
 */
fun syncTrackWidgetComponent(context: Context) = setTrackWidgetEnabled(context, TrackRecordingSettings.isSwitchOn(context))
