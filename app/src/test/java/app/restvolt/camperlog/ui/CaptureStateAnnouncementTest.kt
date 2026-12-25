package app.restvolt.camperlog.ui

import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import app.restvolt.camperlog.domain.FakeLocationPermissionGate
import app.restvolt.camperlog.domain.FakeLocationProvider
import app.restvolt.camperlog.domain.FakeWeatherProvider
import app.restvolt.camperlog.domain.LocationCaptureController
import app.restvolt.camperlog.domain.WeatherCaptureController
import app.restvolt.camperlog.domain.WeatherResult
import app.restvolt.camperlog.ui.theme.CamperLogTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Ergebniszustände der Standort- und Wetterabfrage werden Screenreadern angesagt, nicht nur gezeigt. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "de-rDE-w411dp-h891dp-xxhdpi")
class CaptureStateAnnouncementTest {

    @get:Rule
    val compose = createComposeRule()

    private val polite = SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)

    private fun showLocation(controller: LocationCaptureController) {
        compose.setContent {
            CamperLogTheme {
                LocationCaptureSection(controller, buttonLabel = "Standort", handlers = LocationCaptureHandlers(onTap = {}, onContinueRationale = {}))
            }
        }
    }

    @Test
    fun permanentlyDeniedLocation_isAnnounced() {
        val controller = LocationCaptureController(FakeLocationProvider(), FakeLocationPermissionGate(granted = false, requestedBefore = true), CoroutineScope(Dispatchers.Unconfined))
        controller.onButtonTapped { false }
        showLocation(controller)

        compose.onNodeWithText("Standortzugriff ist für CamperLog gesperrt.", substring = true).assert(polite)
    }

    @Test
    fun locationServicesOff_isAnnounced() {
        val controller = LocationCaptureController(FakeLocationProvider(locationEnabled = false), FakeLocationPermissionGate(granted = true), CoroutineScope(Dispatchers.Unconfined))
        controller.onButtonTapped { false }
        showLocation(controller)

        compose.onNodeWithText("Standort ist auf diesem Gerät ausgeschaltet.").assert(polite)
    }

    @Test
    fun weatherFailure_isAnnounced() {
        val controller = WeatherCaptureController(FakeWeatherProvider(WeatherResult.Offline), CoroutineScope(Dispatchers.Unconfined))
        controller.fetch(68.0912, 13.1023)
        compose.setContent { CamperLogTheme { WeatherFetchRow(controller, label = "Wetter", onFetch = {}) } }

        compose.onNodeWithText("Keine Internetverbindung.", substring = true).assert(polite)
    }
}
