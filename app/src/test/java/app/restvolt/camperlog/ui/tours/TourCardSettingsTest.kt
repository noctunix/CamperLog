package app.restvolt.camperlog.ui.tours

import android.content.Context
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TourCardSettingsTest {

    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    private fun store(value: String?) = context.getSharedPreferences("tour_card", Context.MODE_PRIVATE).edit(commit = true) {
        if (value == null) remove("metrics") else putString("metrics", value)
    }

    @Test
    fun defaultsToTravelDaysStationsAndVehicle() {
        assertEquals(
            listOf(TourCardMetric.TRAVEL_DAYS, TourCardMetric.STATIONS, TourCardMetric.VEHICLE),
            TourCardSettings(context).values.value,
        )
    }

    @Test
    fun persistsTheChoiceInDisplayOrderAcrossInstances() {
        val settings = TourCardSettings(context)

        settings.setEnabled(TourCardMetric.COUNTRIES, true)
        settings.setEnabled(TourCardMetric.NIGHTS, true)
        settings.setEnabled(TourCardMetric.TRAVEL_DAYS, false)

        val expected = listOf(TourCardMetric.STATIONS, TourCardMetric.VEHICLE, TourCardMetric.NIGHTS, TourCardMetric.COUNTRIES)
        assertEquals(expected, settings.values.value)
        assertEquals(expected, TourCardSettings(context).values.value)
    }

    @Test
    fun ignoresUnknownNamesWhenReading() {
        store("COUNTRIES,GONE,TRAVEL_DAYS,,COUNTRIES")

        assertEquals(listOf(TourCardMetric.TRAVEL_DAYS, TourCardMetric.COUNTRIES), TourCardSettings(context).values.value)
    }

    @Test
    fun fallsBackToTheDefaultWhenNothingUsableIsStored() {
        store("GONE,ALSO_GONE")
        assertEquals(DEFAULT_TOUR_CARD_METRICS, TourCardSettings(context).values.value)

        store("")
        assertEquals(DEFAULT_TOUR_CARD_METRICS, TourCardSettings(context).values.value)
    }

    @Test
    fun readingStoredDataKeepsAtMostFourFields() {
        store(TourCardMetric.entries.joinToString(",") { it.name })

        assertEquals(TourCardMetric.entries.take(MAX_TOUR_CARD_METRICS), TourCardSettings(context).values.value)
    }

    @Test
    fun aFifthFieldIsIgnored() {
        val settings = TourCardSettings(context)
        settings.setEnabled(TourCardMetric.NIGHTS, true)
        assertEquals(MAX_TOUR_CARD_METRICS, settings.values.value.size)

        settings.setEnabled(TourCardMetric.DISTANCE, true)

        assertEquals(
            listOf(TourCardMetric.TRAVEL_DAYS, TourCardMetric.STATIONS, TourCardMetric.VEHICLE, TourCardMetric.NIGHTS),
            settings.values.value,
        )
        assertEquals(settings.values.value, TourCardSettings(context).values.value)
    }

    @Test
    fun theLastFieldCannotBeSwitchedOff() {
        val settings = TourCardSettings(context)
        settings.setEnabled(TourCardMetric.TRAVEL_DAYS, false)
        settings.setEnabled(TourCardMetric.STATIONS, false)

        settings.setEnabled(TourCardMetric.VEHICLE, false)

        assertEquals(listOf(TourCardMetric.VEHICLE), settings.values.value)
    }
}
