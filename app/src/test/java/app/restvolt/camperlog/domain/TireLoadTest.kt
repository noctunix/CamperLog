package app.restvolt.camperlog.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class TireLoadTest {

    @Test
    fun tableMatchesTheStandardAnchors() {
        mapOf(
            50 to 190, 60 to 250, 70 to 335, 80 to 450, 90 to 600, 100 to 800, 104 to 900, 108 to 1000,
            110 to 1060, 112 to 1120, 114 to 1180, 115 to 1215, 116 to 1250, 118 to 1320, 120 to 1400,
            121 to 1450, 125 to 1650, 130 to 1900, 140 to 2500, 150 to 3350,
        ).forEach { (loadIndex, kg) -> assertEquals("LI $loadIndex", kg, loadIndexToKg(loadIndex)) }
    }

    @Test
    fun tableIsStrictlyIncreasingAndCoversTheWholeRange() {
        val values = (MIN_LOAD_INDEX..MAX_LOAD_INDEX).map { checkNotNull(loadIndexToKg(it)) }
        assertEquals(101, values.size)
        assertTrue(values.zipWithNext().all { (a, b) -> a < b })
    }

    @Test
    fun loadIndexOutsideTheTableHasNoCapacity() {
        assertNull(loadIndexToKg(MIN_LOAD_INDEX - 1))
        assertNull(loadIndexToKg(MAX_LOAD_INDEX + 1))
        assertNull(loadIndexToKg(-1))
    }

    @Test
    fun singleTyresCarryTwiceTheTyreCapacity() {
        assertEquals(2500, Axle(loadIndex = 116).tireCapacityKg())
    }

    @Test
    fun dualTyresAddTheInnerPair() {
        assertEquals(2 * 1250 + 2 * 1180, Axle(loadIndex = 116, dualTires = true, secondLoadIndex = 114).tireCapacityKg())
    }

    @Test
    fun dualTyresWithoutSecondIndexReuseTheFirst() {
        assertEquals(4 * 1250, Axle(loadIndex = 116, dualTires = true).tireCapacityKg())
    }

    @Test
    fun secondIndexIsIgnoredWithoutDualTyres() {
        assertEquals(2500, Axle(loadIndex = 116, secondLoadIndex = 100).tireCapacityKg())
    }

    @Test
    fun noCapacityWithoutValidLoadIndex() {
        assertNull(Axle().tireCapacityKg())
        assertNull(Axle(loadIndex = 200).tireCapacityKg())
        assertNull(Axle(loadIndex = 116, dualTires = true, secondLoadIndex = 200).tireCapacityKg())
    }

    private fun vehicle(axles: List<Axle>) = Vehicle(id = 1, axles = axles, createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH)

    @Test
    fun tireCheckComparesAxleLoadWithCapacity() {
        val vehicle = vehicle(listOf(Axle(loadIndex = 116), Axle(loadIndex = 112)))

        val front = checkNotNull(vehicle.tireLoadCheck(0, 2000.0))
        assertEquals(2500, front.limitKg)
        assertEquals(500.0, front.reserveKg, 0.001)
        assertTrue(front.ok)

        val rear = checkNotNull(vehicle.tireLoadCheck(1, 2300.0))
        assertEquals(2240, rear.limitKg)
        assertEquals(-60.0, rear.reserveKg, 0.001)
        assertEquals(false, rear.ok)
    }

    @Test
    fun tireCheckNeedsAxleLoadAndLoadIndex() {
        val vehicle = vehicle(listOf(Axle(loadIndex = 116), Axle()))

        assertNull(vehicle.tireLoadCheck(0, null))
        assertNull(vehicle.tireLoadCheck(1, 1800.0))
    }

    @Test
    fun noTireCheckWithMoreThanTwoAxles() {
        val vehicle = vehicle(listOf(Axle(loadIndex = 116), Axle(loadIndex = 116), Axle(loadIndex = 116)))

        assertNull(vehicle.tireLoadCheck(0, 1000.0))
        assertNull(vehicle.tireLoadCheck(1, 1000.0))
    }
}
