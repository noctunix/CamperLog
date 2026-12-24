package app.restvolt.camperlog.widget

import android.content.Context
import android.content.Intent
import app.restvolt.camperlog.MainActivity
import app.restvolt.camperlog.shortcuts.EXTRA_NEW_DIARY_ENTRY_TOUR_ID
import app.restvolt.camperlog.shortcuts.EXTRA_OPEN_LOGBOOK
import app.restvolt.camperlog.shortcuts.EXTRA_OPEN_NEW_STOP
import app.restvolt.camperlog.shortcuts.EXTRA_OPEN_NEW_TOUR
import app.restvolt.camperlog.shortcuts.EXTRA_OPEN_TOUR_ID

private fun viewIntent(context: Context) = Intent(context, MainActivity::class.java).apply { action = Intent.ACTION_VIEW }

/** Öffnet die Detailseite der Tour [tourId]. */
internal fun openTourIntent(context: Context, tourId: Long): Intent = viewIntent(context).putExtra(EXTRA_OPEN_TOUR_ID, tourId)

/** Öffnet das Bordbuch. */
internal fun openLogbookIntent(context: Context): Intent = viewIntent(context).putExtra(EXTRA_OPEN_LOGBOOK, true)

/** Öffnet die Typauswahl für eine neue Station. */
internal fun newStopIntent(context: Context): Intent = viewIntent(context).putExtra(EXTRA_OPEN_NEW_STOP, true)

/** Öffnet den Editor für einen neuen Tagebucheintrag der Tour [tourId]. */
internal fun newDiaryEntryIntent(context: Context, tourId: Long): Intent =
    viewIntent(context).putExtra(EXTRA_NEW_DIARY_ENTRY_TOUR_ID, tourId)

/** Öffnet das Formular für eine neue Tour. */
internal fun newTourIntent(context: Context): Intent = viewIntent(context).putExtra(EXTRA_OPEN_NEW_TOUR, true)
