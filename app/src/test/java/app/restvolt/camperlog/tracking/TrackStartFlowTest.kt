package app.restvolt.camperlog.tracking

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.restvolt.camperlog.data.LocationPermissionRevoker
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private object NoRevoker : LocationPermissionRevoker {
    override fun revokeOnKill() = Unit
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TrackStartFlowTest {

    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val settings by lazy { TrackRecordingSettings(context, NoRevoker) }
    private val started = mutableListOf<Long>()

    @After
    fun clear() {
        context.getSharedPreferences(TrackRecordingSettings.PREFERENCES_NAME, Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun flow(permission: Boolean = true, ignoringBattery: Boolean = false) =
        TrackStartFlow(settings, { permission }, { ignoringBattery }, { started += it })

    @Test
    fun withoutPermission_doesNotStartAndKeepsTheBatteryHintForLater() {
        assertEquals(TrackStartResult.PERMISSION_REQUIRED, flow(permission = false).begin(5))

        assertTrue(started.isEmpty())
        assertFalse(settings.batteryHintShown)
    }

    @Test
    fun firstStart_startsAndAsksForTheBatteryHintOnce() {
        val flow = flow()

        assertEquals(TrackStartResult.STARTED_WITH_BATTERY_HINT, flow.begin(5))
        assertTrue(settings.batteryHintShown)
        assertEquals(TrackStartResult.STARTED, flow.begin(5))
        assertEquals(listOf(5L, 5L), started)
    }

    @Test
    fun exemptFromBatteryOptimization_startsWithoutAHint() {
        assertEquals(TrackStartResult.STARTED, flow(ignoringBattery = true).begin(7))

        assertEquals(listOf(7L), started)
        assertFalse(settings.batteryHintShown)
    }
}
