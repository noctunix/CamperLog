package app.restvolt.camperlog.ui.tools

import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import app.restvolt.camperlog.domain.LOAD_TEMPLATES
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LoadTemplateResourcesTest {

    private fun namesIn(locale: Locale): List<Pair<String, String>> {
        val base = ApplicationProvider.getApplicationContext<Context>()
        val configuration = Configuration(base.resources.configuration).apply { setLocale(locale) }
        val resources = base.createConfigurationContext(configuration).resources
        return LOAD_TEMPLATES.map { it.key to resources.getString(it.nameRes) }
    }

    @Test
    fun everyTemplateHasANonBlankEnglishName() {
        namesIn(Locale.ENGLISH).forEach { (key, name) -> assertTrue("englischer Name fehlt: $key", name.isNotBlank()) }
    }

    @Test
    fun everyTemplateHasANonBlankGermanName() {
        namesIn(Locale.GERMAN).forEach { (key, name) -> assertTrue("deutscher Name fehlt: $key", name.isNotBlank()) }
    }

    @Test
    fun theWaterCrateNameUsesTheMultiplicationSign() {
        assertTrue(namesIn(Locale.GERMAN).single { it.first == "water_crate" }.second.contains('×'))
        assertTrue(namesIn(Locale.ENGLISH).single { it.first == "water_crate" }.second.contains('×'))
    }
}
