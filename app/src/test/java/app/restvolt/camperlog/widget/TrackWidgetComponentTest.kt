package app.restvolt.camperlog.widget

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import app.restvolt.camperlog.data.LocationPermissionRevoker
import app.restvolt.camperlog.tracking.TrackRecordingSettings
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private object ComponentTestRevoker : LocationPermissionRevoker {
    override fun revokeOnKill() = Unit
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TrackWidgetComponentTest {

    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val component get() = ComponentName(context, TrackWidgetReceiver::class.java)
    private val state get() = context.packageManager.getComponentEnabledSetting(component)

    @After
    fun clear() {
        context.getSharedPreferences(TrackRecordingSettings.PREFERENCES_NAME, Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun receiverIsDeclaredAsDisabledInTheManifest() {
        val info = context.packageManager.getReceiverInfo(component, PackageManager.ComponentInfoFlags.of(PackageManager.MATCH_DISABLED_COMPONENTS.toLong()))

        assertFalse(info.enabled)
    }

    @Test
    fun theComponentFollowsTheTrackRecordingSwitch() {
        val settings = TrackRecordingSettings(context, ComponentTestRevoker)

        settings.enabled = true
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_ENABLED, state)

        settings.enabled = false
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DISABLED, state)
    }

    @Test
    fun syncRepairsTheComponentFromTheStoredSwitch() {
        context.getSharedPreferences(TrackRecordingSettings.PREFERENCES_NAME, Context.MODE_PRIVATE).edit().putBoolean("enabled", true).commit()
        setTrackWidgetEnabled(context, false)

        syncTrackWidgetComponent(context)
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_ENABLED, state)

        context.getSharedPreferences(TrackRecordingSettings.PREFERENCES_NAME, Context.MODE_PRIVATE).edit().putBoolean("enabled", false).commit()
        syncTrackWidgetComponent(context)
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DISABLED, state)
    }
}
