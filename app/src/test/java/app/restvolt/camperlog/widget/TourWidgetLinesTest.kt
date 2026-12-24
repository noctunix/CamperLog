package app.restvolt.camperlog.widget

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.restvolt.camperlog.domain.EUR
import app.restvolt.camperlog.domain.Money
import app.restvolt.camperlog.domain.formatAmounts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.util.Currency
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "de-rDE")
class TourWidgetLinesTest {

    private val resources = ApplicationProvider.getApplicationContext<Context>().resources
    private val locale = Locale.GERMANY
    private val nok = Currency.getInstance("NOK")

    private val running = TourWidgetState.Running(
        tourId = 1,
        title = "Lofoten",
        nights = 3,
        costs = listOf(Money(60_00, EUR), Money(300_00, nok)),
        distanceKm = 1_234,
        day = 3,
    )

    private val finished = TourWidgetState.Finished(
        tourId = 2,
        title = "Harz",
        nights = 8,
        costs = emptyList(),
        distanceKm = null,
        startDate = LocalDate.of(2026, 6, 1),
        endDate = LocalDate.of(2026, 6, 9),
    )

    @Test
    fun runningTourShowsDayNightsMultiCurrencyCostsAndDistanceInTheDeviceLocale() {
        val lines = tourWidgetLines(resources, locale, running, withNights = true)

        assertEquals("Unterwegs · Tag 3 · 3 Übernachtungen", lines.status)
        assertEquals("${formatAmounts(running.costs, locale)} gesamt · 1.234 km", lines.figures)
    }

    @Test
    fun smallLayoutLeavesTheNightsOut() {
        assertEquals("Unterwegs · Tag 3", tourWidgetLines(resources, locale, running, withNights = false).status)
    }

    @Test
    fun finishedTourShowsThePeriodAndNothingElseWithoutCostsAndDistance() {
        val lines = tourWidgetLines(resources, locale, finished, withNights = true)

        assertEquals("01.06.2026 – 09.06.2026 · 8 Übernachtungen", lines.status)
        assertNull(lines.figures)
    }

    @Test
    fun zeroNightsAreNotShown() {
        val lines = tourWidgetLines(resources, locale, running.copy(nights = 0), withNights = true)

        assertEquals("Unterwegs · Tag 3", lines.status)
    }
}
