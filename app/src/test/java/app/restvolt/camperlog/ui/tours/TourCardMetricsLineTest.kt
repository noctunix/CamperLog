package app.restvolt.camperlog.ui.tours

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.restvolt.camperlog.domain.EUR
import app.restvolt.camperlog.domain.Money
import app.restvolt.camperlog.domain.Tour
import app.restvolt.camperlog.domain.TourType
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.util.Currency
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "de-rDE")
class TourCardMetricsLineTest {

    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    private val tour = Tour(
        id = 1,
        vehicleId = 1,
        startDate = LocalDate.of(2026, 7, 1),
        endDate = LocalDate.of(2026, 7, 5),
        destination = "Ziel",
        tourType = TourType.WEEKEND,
        travelDays = 5,
        overnightStays = 4,
        distanceKm = 1_234,
        costs = emptyList(),
        notes = "",
        mapLink = null,
        createdAt = Instant.EPOCH,
        updatedAt = Instant.EPOCH,
    )

    private fun line(
        metrics: List<TourCardMetric>,
        tour: Tour = this.tour,
        vehicleName: String? = null,
        stationCount: Int = 0,
        stats: TourCardStats = TourCardStats(),
    ) = tourCardMetricsLine(context.resources, Locale.GERMANY, metrics, tour, vehicleName, stationCount, tour.travelDays, stats)
        .replace(' ', ' ')

    @Test
    fun defaultFieldsShowTravelDaysStationsAndTheVehicleName() {
        assertEquals("5 Reisetage · 9 Stationen · Hannes", line(DEFAULT_TOUR_CARD_METRICS, vehicleName = "Hannes", stationCount = 9))
    }

    @Test
    fun fieldsWithoutValueAreLeftOut() {
        assertEquals("5 Reisetage", line(DEFAULT_TOUR_CARD_METRICS))
    }

    @Test
    fun nightsDistanceAndCostsAreFormattedInTheDeviceLocale() {
        val stats = TourCardStats(nights = 4, costs = listOf(Money(123_456, EUR)))

        assertEquals(
            "4 Übernachtungen · 1.234 km · 1.234,56 € gesamt · 308,64 € pro Nacht",
            line(
                listOf(TourCardMetric.NIGHTS, TourCardMetric.DISTANCE, TourCardMetric.TOTAL_COST, TourCardMetric.COST_PER_NIGHT),
                stats = stats,
            ),
        )
    }

    @Test
    fun distanceIsLeftOutAtZeroKilometers() {
        assertEquals("", line(listOf(TourCardMetric.DISTANCE), tour = tour.copy(distanceKm = 0)))
    }

    @Test
    fun costPerNightIsLeftOutForSeveralCurrenciesAndForZeroNights() {
        val severalCurrencies = TourCardStats(nights = 4, costs = listOf(Money(1_000, EUR), Money(5_000, Currency.getInstance("NOK"))))
        val noNights = TourCardStats(nights = 0, costs = listOf(Money(1_000, EUR)))
        val metrics = listOf(TourCardMetric.COST_PER_NIGHT)

        assertEquals("", line(metrics, stats = severalCurrencies))
        assertEquals("", line(metrics, stats = noNights))
    }

    @Test
    fun totalCostListsEveryCurrency() {
        val stats = TourCardStats(costs = listOf(Money(1_000, EUR), Money(5_000, Currency.getInstance("NOK"))))

        assertEquals("10,00 € · 50,00 NOK gesamt", line(listOf(TourCardMetric.TOTAL_COST), stats = stats))
    }

    @Test
    fun countriesAreSortedByTheirLocalizedNameAndTourTypeFollows() {
        val stats = TourCardStats(countries = setOf("SE", "NO", "DK"))

        assertEquals("Dänemark, Norwegen, Schweden · Wochenende", line(listOf(TourCardMetric.COUNTRIES, TourCardMetric.TOUR_TYPE), stats = stats))
    }
}
