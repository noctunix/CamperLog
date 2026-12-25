package app.restvolt.camperlog.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class LoadCheckWeighingTest {

    private val today = LocalDate.of(2026, 7, 10)

    private fun weighing(
        front: Int? = null,
        rear: Int? = null,
        total: Int? = null,
        forecastFront: Double? = null,
        forecastRear: Double? = null,
        forecastTotal: Double? = null,
    ) = LoadCheckWeighing(
        vehicleId = 1,
        profileId = 1,
        profileName = "Langreise",
        weighedOn = LocalDate.of(2026, 7, 1),
        measuredFrontAxleKg = front,
        measuredRearAxleKg = rear,
        measuredTotalKg = total,
        forecastFrontAxleKg = forecastFront,
        forecastRearAxleKg = forecastRear,
        forecastTotalKg = forecastTotal,
        createdAt = Instant.EPOCH,
        updatedAt = Instant.EPOCH,
    )

    @Test
    fun deviationIsMeasuredMinusForecastInKgAndPercentOfTheForecast() {
        val comparison = WeighingComparison(measuredKg = 1865, forecastKg = 1820.0)

        assertEquals(45.0, comparison.deviationKg!!, 0.0001)
        assertEquals(2.4725, comparison.deviationPercent!!, 0.001)
        assertFalse(comparison.isLarge)
    }

    @Test
    fun lighterThanForecastGivesANegativeDeviation() {
        val comparison = WeighingComparison(measuredKg = 1700, forecastKg = 1800.0)

        assertEquals(-100.0, comparison.deviationKg!!, 0.0001)
        assertEquals(-5.5556, comparison.deviationPercent!!, 0.001)
        assertTrue(comparison.isLarge)
    }

    @Test
    fun withoutAForecastThereIsNoDeviationAndItIsNeverLarge() {
        val comparison = WeighingComparison(measuredKg = 1865, forecastKg = null)

        assertNull(comparison.deviationKg)
        assertNull(comparison.deviationPercent)
        assertFalse(comparison.isLarge)
    }

    @Test
    fun aForecastOfZeroOrLessHasNoPercentButStillAKgDeviation() {
        val comparison = WeighingComparison(measuredKg = 800, forecastKg = -20.0)

        assertEquals(820.0, comparison.deviationKg!!, 0.0001)
        assertNull(comparison.deviationPercent)
        assertFalse(comparison.isLarge)
    }

    @Test
    fun exactlyFivePercentIsNotLargeButJustAboveIs() {
        assertFalse(WeighingComparison(measuredKg = 2100, forecastKg = 2000.0).isLarge)
        assertFalse(WeighingComparison(measuredKg = 1900, forecastKg = 2000.0).isLarge)
        assertTrue(WeighingComparison(measuredKg = 2101, forecastKg = 2000.0).isLarge)
        assertTrue(WeighingComparison(measuredKg = 1899, forecastKg = 2000.0).isLarge)
    }

    @Test
    fun totalIsTheEnteredTotalOtherwiseTheSumOfBothAxles() {
        assertEquals(1900, weighing(total = 1900, front = 900, rear = 1000).totalKg)
        assertEquals(1900, weighing(front = 900, rear = 1000).totalKg)
        assertEquals(1850, weighing(total = 1850).totalKg)
        assertNull(weighing().totalKg)
    }

    @Test
    fun totalDerivedFromAxlesIsComparedWithTheForecastTotal() {
        val comparison = weighing(front = 900, rear = 1000, forecastTotal = 1800.0).totalComparison!!

        assertEquals(1900, comparison.measuredKg)
        assertEquals(100.0, comparison.deviationKg!!, 0.0001)
    }

    @Test
    fun comparisonsExistOnlyForWhatWasWeighed() {
        val weighing = weighing(total = 1900, forecastFront = 900.0, forecastRear = 1000.0, forecastTotal = 1900.0)

        assertNull(weighing.frontComparison)
        assertNull(weighing.rearComparison)
        assertEquals(0.0, weighing.totalComparison!!.deviationKg!!, 0.0001)
    }

    @Test
    fun aLargeDeviationOnAnySingleValueMarksTheWeighing() {
        val mostlyRight = weighing(
            front = 900,
            rear = 1000,
            forecastFront = 700.0,
            forecastRear = 1000.0,
            forecastTotal = 1900.0,
        )
        val allRight = weighing(front = 900, rear = 1000, forecastFront = 905.0, forecastRear = 1000.0, forecastTotal = 1900.0)

        assertTrue(mostlyRight.hasLargeDeviation)
        assertFalse(allRight.hasLargeDeviation)
        assertFalse(weighing(total = 1900).hasLargeDeviation)
    }

    @Test
    fun measurementNeedsBothAxlesOrNeitherAndAtLeastOneOfAxlesOrTotal() {
        assertTrue(isValidCheckWeighingMeasurement(900, 1000, null))
        assertTrue(isValidCheckWeighingMeasurement(null, null, 1900))
        assertTrue(isValidCheckWeighingMeasurement(900, 1000, 1900))
        assertFalse(isValidCheckWeighingMeasurement(900, null, 1900))
        assertFalse(isValidCheckWeighingMeasurement(null, 1000, null))
        assertFalse(isValidCheckWeighingMeasurement(null, null, null))
    }

    private val validInput = LoadCheckWeighingInput(weighedOn = LocalDate.of(2026, 7, 1), totalKg = "1865")

    @Test
    fun aTotalAloneOrBothAxlesAreValid() {
        assertTrue(validInput.validate(today).isEmpty())
        assertTrue(validInput.copy(totalKg = "", frontAxleKg = "900", rearAxleKg = "1000").validate(today).isEmpty())
        assertTrue(validInput.copy(frontAxleKg = "900", rearAxleKg = "1000").validate(today).isEmpty())
    }

    @Test
    fun theDateIsRequiredAndMustNotBeInTheFuture() {
        assertEquals(LoadCheckWeighingError.REQUIRED, validInput.copy(weighedOn = null).validate(today)[LoadCheckWeighingField.DATE])
        assertEquals(
            LoadCheckWeighingError.DATE_IN_FUTURE,
            validInput.copy(weighedOn = today.plusDays(1)).validate(today)[LoadCheckWeighingField.DATE],
        )
        assertTrue(validInput.copy(weighedOn = today).validate(today).isEmpty())
    }

    @Test
    fun nothingWeighedAskForTheTotalOrBothAxles() {
        val errors = validInput.copy(totalKg = "").validate(today)

        assertEquals(mapOf(LoadCheckWeighingField.TOTAL to LoadCheckWeighingError.MEASUREMENT_REQUIRED), errors)
    }

    @Test
    fun aSingleAxleAsksForTheOtherOne() {
        val frontOnly = validInput.copy(totalKg = "", frontAxleKg = "900").validate(today)
        val rearOnly = validInput.copy(rearAxleKg = "1000").validate(today)

        assertEquals(mapOf(LoadCheckWeighingField.REAR_AXLE to LoadCheckWeighingError.AXLE_MISSING), frontOnly)
        assertEquals(mapOf(LoadCheckWeighingField.FRONT_AXLE to LoadCheckWeighingError.AXLE_MISSING), rearOnly)
    }

    @Test
    fun weightsMustBeWholePositiveNumbersWithinTheVehicleLimit() {
        assertEquals(LoadCheckWeighingError.INVALID_NUMBER, validInput.copy(totalKg = "abc").validate(today)[LoadCheckWeighingField.TOTAL])
        assertEquals(LoadCheckWeighingError.INVALID_NUMBER, validInput.copy(totalKg = "1865,5").validate(today)[LoadCheckWeighingField.TOTAL])
        assertEquals(LoadCheckWeighingError.NOT_POSITIVE, validInput.copy(totalKg = "0").validate(today)[LoadCheckWeighingField.TOTAL])
        assertEquals(LoadCheckWeighingError.NOT_POSITIVE, validInput.copy(totalKg = "-5").validate(today)[LoadCheckWeighingField.TOTAL])
        assertEquals(
            LoadCheckWeighingError.TOO_LARGE,
            validInput.copy(totalKg = (MAX_WEIGHT_KG + 1).toString()).validate(today)[LoadCheckWeighingField.TOTAL],
        )
        assertTrue(validInput.copy(totalKg = MAX_WEIGHT_KG.toString()).validate(today).isEmpty())
    }

    @Test
    fun anInvalidAxleNumberIsReportedWithoutAnAdditionalMissingAxleError() {
        val errors = validInput.copy(frontAxleKg = "x", rearAxleKg = "1000").validate(today)

        assertEquals(mapOf(LoadCheckWeighingField.FRONT_AXLE to LoadCheckWeighingError.INVALID_NUMBER), errors)
    }

    @Test
    fun theNoteIsLimitedAfterTrimming() {
        assertEquals(
            LoadCheckWeighingError.TOO_LONG,
            validInput.copy(note = "x".repeat(MAX_LOAD_CHECK_NOTE_LENGTH + 1)).validate(today)[LoadCheckWeighingField.NOTE],
        )
        assertTrue(validInput.copy(note = "  " + "x".repeat(MAX_LOAD_CHECK_NOTE_LENGTH) + "  ").validate(today).isEmpty())
    }

    @Test
    fun aNewWeighingKeepsTheProfileAndASnapshotOfTheForecast() {
        val forecast = forecast(total = 1820.0, front = 900.0, rear = 920.0)
        val profile = LoadProfile(id = 7, vehicleId = 1, name = "Langreise")

        val created = validInput.copy(totalKg = "", frontAxleKg = "905", rearAxleKg = "960", note = " Waage Süd ")
            .toNewWeighing(vehicleId = 1, profile = profile, forecast = forecast)

        assertEquals(1L, created.vehicleId)
        assertEquals(7L, created.profileId)
        assertEquals("Langreise", created.profileName)
        assertEquals(LocalDate.of(2026, 7, 1), created.weighedOn)
        assertEquals(905, created.measuredFrontAxleKg)
        assertEquals(960, created.measuredRearAxleKg)
        assertNull(created.measuredTotalKg)
        assertEquals(900.0, created.forecastFrontAxleKg!!, 0.0001)
        assertEquals(920.0, created.forecastRearAxleKg!!, 0.0001)
        assertEquals(1820.0, created.forecastTotalKg!!, 0.0001)
        assertEquals("Waage Süd", created.note)
    }

    @Test
    fun aForecastWithoutValuesIsStoredAsNullAndNonsenseValuesAreDropped() {
        val profile = LoadProfile(id = 7, vehicleId = 1, name = "Langreise")

        val withoutValues = validInput.toNewWeighing(1, profile, forecast(total = null, front = null, rear = null))
        val nonsense = validInput.toNewWeighing(1, profile, forecast(total = Double.NaN, front = MAX_LOAD_CHECK_FORECAST_KG * 2, rear = 100.0))
        val withoutForecast = validInput.toNewWeighing(1, profile, forecast = null)

        assertNull(withoutValues.forecastTotalKg)
        assertNull(nonsense.forecastTotalKg)
        assertNull(nonsense.forecastFrontAxleKg)
        assertEquals(100.0, nonsense.forecastRearAxleKg!!, 0.0001)
        assertNull(withoutForecast.forecastTotalKg)
    }

    @Test
    fun editingKeepsProfileSnapshotAndTimestamps() {
        val original = weighing(total = 1865, forecastTotal = 1820.0, forecastFront = 900.0, forecastRear = 920.0).copy(
            id = 4,
            uuid = "u",
            createdAt = Instant.parse("2026-07-01T10:00:00Z"),
            updatedAt = Instant.parse("2026-07-02T10:00:00Z"),
        )

        val edited = LoadCheckWeighingInput(weighedOn = LocalDate.of(2026, 7, 2), frontAxleKg = "950", rearAxleKg = "960", note = "neu").applyTo(original)

        assertEquals(original.copy(weighedOn = LocalDate.of(2026, 7, 2), measuredFrontAxleKg = 950, measuredRearAxleKg = 960, measuredTotalKg = null, note = "neu"), edited)
    }

    @Test
    fun inputRoundTripsThroughTheStoredWeighing() {
        val stored = weighing(front = 900, rear = 1000, total = 1900).copy(note = "Notiz")

        val input = stored.toInput()

        assertEquals(LoadCheckWeighingInput(LocalDate.of(2026, 7, 1), "900", "1000", "1900", "Notiz"), input)
        assertEquals(stored, input.applyTo(stored))
    }

    private fun forecast(total: Double?, front: Double?, rear: Double?) = LoadForecast(
        deltaKg = 0.0,
        totalKg = total,
        frontAxleKg = front,
        rearAxleKg = rear,
        centerOfGravityCm = null,
        totalCheck = null,
        frontAxleCheck = null,
        rearAxleCheck = null,
        frontTireCheck = null,
        rearTireCheck = null,
        warnings = emptyList(),
    )
}
