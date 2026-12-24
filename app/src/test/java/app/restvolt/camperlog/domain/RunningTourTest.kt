package app.restvolt.camperlog.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class RunningTourTest {

    @Test
    fun picksTheUnfinishedTourOfTheGivenVehicle() {
        val tours = listOf(
            tour(1, vehicleId = 1, end = LocalDate.of(2026, 5, 3)),
            tour(2, vehicleId = 2, end = null),
            tour(3, vehicleId = 1, end = null),
        )

        assertEquals(3L, tours.runningTourOf(1)?.id)
        assertEquals(2L, tours.runningTourOf(2)?.id)
    }

    @Test
    fun finishedToursAndOtherVehiclesYieldNothing() {
        val tours = listOf(
            tour(1, vehicleId = 1, end = LocalDate.of(2026, 5, 3)),
            tour(2, vehicleId = 2, end = null),
        )

        assertNull(tours.runningTourOf(1))
        assertNull(tours.runningTourOf(3))
        assertNull(emptyList<Tour>().runningTourOf(1))
    }

    @Test
    fun demoTourNeverCountsAsRunning() {
        val tours = listOf(tour(1, vehicleId = 1, end = null, isDemo = true), tour(2, vehicleId = 1, end = null))

        assertEquals(2L, tours.runningTourOf(1)?.id)
        assertNull(listOf(tour(1, vehicleId = 1, end = null, isDemo = true)).runningTourOf(1))
    }

    private fun tour(id: Long, vehicleId: Long, end: LocalDate?, isDemo: Boolean = false) = Tour(
        id = id,
        vehicleId = vehicleId,
        startDate = LocalDate.of(2026, 5, 1),
        endDate = end,
        destination = "",
        tourType = TourType.VACATION,
        travelDays = 0,
        overnightStays = 0,
        distanceKm = 0,
        costs = emptyList(),
        notes = "",
        mapLink = null,
        createdAt = Instant.EPOCH,
        updatedAt = Instant.EPOCH,
        isDemo = isDemo,
    )
}
