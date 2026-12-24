package app.restvolt.camperlog.widget

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import app.restvolt.camperlog.MainActivity
import app.restvolt.camperlog.shortcuts.EXTRA_NEW_DIARY_ENTRY_TOUR_ID
import app.restvolt.camperlog.shortcuts.EXTRA_OPEN_CHECKLIST_ID
import app.restvolt.camperlog.shortcuts.EXTRA_OPEN_CHECKLIST_TEMPLATES
import app.restvolt.camperlog.shortcuts.EXTRA_OPEN_LOGBOOK
import app.restvolt.camperlog.shortcuts.EXTRA_OPEN_NEW_STOP
import app.restvolt.camperlog.shortcuts.EXTRA_OPEN_NEW_TOUR
import app.restvolt.camperlog.shortcuts.EXTRA_OPEN_TOUR_ID
import app.restvolt.camperlog.shortcuts.EXTRA_START_CHECKLIST_TEMPLATE_ID
import app.restvolt.camperlog.shortcuts.EXTRA_START_TRACKING_TOUR_ID
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WidgetIntentsTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun assertViewIntentWithOnlyExtra(intent: Intent, name: String) {
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals(MainActivity::class.java.name, intent.component?.className)
        assertEquals(setOf(name), intent.extras?.keySet())
    }

    @Test
    fun openTourCarriesOnlyTheTourId() {
        val intent = openTourIntent(context, 7)

        assertViewIntentWithOnlyExtra(intent, EXTRA_OPEN_TOUR_ID)
        assertEquals(7L, intent.getLongExtra(EXTRA_OPEN_TOUR_ID, -1L))
    }

    @Test
    fun newDiaryEntryCarriesOnlyTheTourId() {
        val intent = newDiaryEntryIntent(context, 9)

        assertViewIntentWithOnlyExtra(intent, EXTRA_NEW_DIARY_ENTRY_TOUR_ID)
        assertEquals(9L, intent.getLongExtra(EXTRA_NEW_DIARY_ENTRY_TOUR_ID, -1L))
    }

    @Test
    fun openLogbookCarriesOnlyItsFlag() {
        assertViewIntentWithOnlyExtra(openLogbookIntent(context), EXTRA_OPEN_LOGBOOK)
    }

    @Test
    fun newStopAndNewTourCarryOnlyTheirFlag() {
        assertViewIntentWithOnlyExtra(newStopIntent(context), EXTRA_OPEN_NEW_STOP)
        assertViewIntentWithOnlyExtra(newTourIntent(context), EXTRA_OPEN_NEW_TOUR)
    }

    @Test
    fun openChecklistCarriesOnlyTheChecklistId() {
        val intent = openChecklistIntent(context, 12)

        assertViewIntentWithOnlyExtra(intent, EXTRA_OPEN_CHECKLIST_ID)
        assertEquals(12L, intent.getLongExtra(EXTRA_OPEN_CHECKLIST_ID, -1L))
    }

    @Test
    fun startChecklistCarriesTheTemplateIdOfTheShortcut() {
        val intent = startChecklistIntent(context, 4)

        assertViewIntentWithOnlyExtra(intent, EXTRA_START_CHECKLIST_TEMPLATE_ID)
        assertEquals(4L, intent.getLongExtra(EXTRA_START_CHECKLIST_TEMPLATE_ID, -1L))
    }

    @Test
    fun startTrackingCarriesOnlyTheTourIdAndNeverStartsAServiceItself() {
        val intent = startTrackingIntent(context, 6)

        assertViewIntentWithOnlyExtra(intent, EXTRA_START_TRACKING_TOUR_ID)
        assertEquals(6L, intent.getLongExtra(EXTRA_START_TRACKING_TOUR_ID, -1L))
    }

    @Test
    fun openChecklistTemplatesCarriesOnlyItsFlag() {
        assertViewIntentWithOnlyExtra(openChecklistTemplatesIntent(context), EXTRA_OPEN_CHECKLIST_TEMPLATES)
    }

    @Test
    fun openAppCarriesNoExtra() {
        val intent = openAppIntent(context)

        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals(MainActivity::class.java.name, intent.component?.className)
        assertEquals(null, intent.extras)
    }
}
