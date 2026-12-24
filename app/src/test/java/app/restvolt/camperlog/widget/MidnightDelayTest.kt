package app.restvolt.camperlog.widget

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class MidnightDelayTest {

    private val berlin = ZoneId.of("Europe/Berlin")

    private fun at(zone: ZoneId, year: Int, month: Int, day: Int, hour: Int, minute: Int = 0) =
        ZonedDateTime.of(LocalDateTime.of(year, month, day, hour, minute), zone)

    @Test
    fun ordinaryDayWaitsUntilMidnightPlusSlack() {
        val delay = delayUntilNextMidnight(at(berlin, 2026, 7, 10, 22, 30))

        assertEquals(Duration.ofMinutes(90 + 5), delay)
    }

    @Test
    fun justAfterMidnightWaitsAlmostAFullDay() {
        val delay = delayUntilNextMidnight(at(berlin, 2026, 7, 10, 0, 0), slack = Duration.ZERO)

        assertEquals(Duration.ofHours(24), delay)
    }

    @Test
    fun springForwardDayIsOneHourShorter() {
        // Am 29.03.2026 springt Berlin von 02:00 auf 03:00, der Tag hat 23 Stunden.
        val delay = delayUntilNextMidnight(at(berlin, 2026, 3, 29, 1, 0), slack = Duration.ZERO)

        assertEquals(Duration.ofHours(22), delay)
    }

    @Test
    fun fallBackDayIsOneHourLonger() {
        // Am 25.10.2026 springt Berlin von 03:00 auf 02:00, der Tag hat 25 Stunden; 12:00 liegt hinter dem Sprung.
        val delay = delayUntilNextMidnight(at(berlin, 2026, 10, 25, 12, 0), slack = Duration.ZERO)

        assertEquals(Duration.ofHours(12), delay)
    }

    @Test
    fun eveningBeforeTheShiftCountsTheRealHours() {
        val delay = delayUntilNextMidnight(at(berlin, 2026, 3, 28, 22, 0), slack = Duration.ZERO)

        assertEquals(Duration.ofHours(2), delay)
    }

    @Test
    fun midnightInsideADaylightSavingGapStartsAtTheFirstExistingInstant() {
        // Sao Paulo übersprang am 04.11.2018 die Zeit von 00:00 bis 01:00, der Tag beginnt also um 01:00.
        val saoPaulo = ZoneId.of("America/Sao_Paulo")
        val delay = delayUntilNextMidnight(at(saoPaulo, 2018, 11, 3, 23, 0), slack = Duration.ZERO)

        assertEquals(Duration.ofHours(1), delay)
    }
}
