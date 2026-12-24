package app.restvolt.camperlog.ui.theme

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ThemeSettingsAccentFlowTest {

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun observeAccentColorEmitsTheCurrentValueFirstAndThenEveryChange() = runTest(UnconfinedTestDispatcher()) {
        val settings = ThemeSettings(ApplicationProvider.getApplicationContext<Context>())
        val seen = mutableListOf<AccentColor>()
        val job = launch { settings.observeAccentColor().toList(seen) }

        settings.accentColor = AccentColor.FOREST
        settings.accentColor = AccentColor.FOREST
        settings.accentColor = AccentColor.PLUM
        job.cancel()

        assertEquals(listOf(AccentColor.AZURE, AccentColor.FOREST, AccentColor.PLUM), seen)
    }
}
