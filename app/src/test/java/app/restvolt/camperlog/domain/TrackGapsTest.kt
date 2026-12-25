package app.restvolt.camperlog.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

class TrackGapsTest {

    private val start = Instant.ofEpochSecond(1_600_000_000)

    /** 0,01° Breite sind etwa 1112 m; die Länge bleibt gleich. */
    private fun point(segment: Int, minutes: Long, latitude: Double = 48.0) = TrackPoint(
        tourId = 1,
        segment = segment,
        recordedAt = start.plusSeconds(minutes * 60),
        latitude = latitude,
        longitude = 11.0,
    )

    @Test
    fun twentyMinutesAndFiveKilometres_isAGap() {
        val gaps = trackGaps(listOf(point(1, 0), point(1, 20, latitude = 48.045)))

        assertEquals(1, gaps.size)
        val gap = gaps.single()
        assertEquals(1, gap.segment)
        assertEquals(start, gap.from)
        assertEquals(start.plusSeconds(20 * 60), gap.to)
        assertEquals(Duration.ofMinutes(20), gap.duration)
        assertEquals(5_005.0, gap.distanceMeters, 20.0)
    }

    @Test
    fun stationaryPauseOfTwoHours_isNoGap() {
        assertTrue(trackGaps(listOf(point(1, 0), point(1, 120, latitude = 48.00045))).isEmpty())
    }

    @Test
    fun shortHopOfTenMinutesAndThreeKilometres_isNoGap() {
        assertTrue(trackGaps(listOf(point(1, 0), point(1, 10, latitude = 48.027))).isEmpty())
    }

    @Test
    fun fifteenMinutesAndJustOverOneKilometre_isAGap() {
        val oneKilometre = 1_000.0 / 111_195.0
        val gaps = trackGaps(listOf(point(1, 0), point(1, 15, latitude = 48.0 + oneKilometre + 0.0001)))

        assertEquals(1, gaps.size)
    }

    @Test
    fun segmentBoundary_isNeverAGap() {
        val points = listOf(point(1, 0), point(1, 5, latitude = 48.001), point(2, 300, latitude = 48.5), point(2, 305, latitude = 48.501))

        assertTrue(trackGaps(points).isEmpty())
    }

    @Test
    fun unsortedInput_isOrderedByTimeWithinTheSegment() {
        val points = listOf(point(1, 40, latitude = 48.09), point(1, 0), point(1, 20, latitude = 48.045))

        val gaps = trackGaps(points)

        assertEquals(2, gaps.size)
        assertEquals(start, gaps[0].from)
        assertEquals(start.plusSeconds(20 * 60), gaps[0].to)
        assertEquals(start.plusSeconds(20 * 60), gaps[1].from)
        assertEquals(start.plusSeconds(40 * 60), gaps[1].to)
    }

    @Test
    fun gapsOfSeveralSegments_areListedBySegment() {
        val points = listOf(
            point(2, 0), point(2, 30, latitude = 48.05),
            point(1, 0), point(1, 30, latitude = 48.05),
        )

        assertEquals(listOf(1, 2), trackGaps(points).map { it.segment })
    }

    @Test
    fun emptyOrSinglePoint_hasNoGaps() {
        assertTrue(trackGaps(emptyList()).isEmpty())
        assertTrue(trackGaps(listOf(point(1, 0))).isEmpty())
    }

    @Test
    fun summary_countsLongestAndTotalDistance() {
        val gaps = listOf(
            TrackGap(1, start, start.plusSeconds(20 * 60), 5_000.0),
            TrackGap(1, start.plusSeconds(3_600), start.plusSeconds(3_600 + 80 * 60), 29_000.0),
        )

        val summary = summarizeTrackGaps(gaps)

        assertEquals(2, summary.count)
        assertEquals(Duration.ofMinutes(80), summary.longest)
        assertEquals(34_000.0, summary.totalDistanceMeters, 0.001)
    }

    @Test
    fun summary_ofNoGaps_isEmpty() {
        assertEquals(TrackGapSummary(0, Duration.ZERO, 0.0), summarizeTrackGaps(emptyList()))
    }

    @Test
    fun splitAtGaps_breaksTheLineOnlyWhereAGapIs() {
        val points = listOf(point(1, 0), point(1, 5, latitude = 48.001), point(1, 30, latitude = 48.05), point(1, 35, latitude = 48.051), point(2, 40, latitude = 48.06))
        val segments = trackPointsForMap(points)

        val runs = splitTrackPointsAtGaps(segments, trackGaps(points))

        assertEquals(listOf(listOf(0L, 5L), listOf(30L, 35L), listOf(40L)), runs.map { run -> run.map { (it.recordedAt.epochSecond - start.epochSecond) / 60 } })
    }

    @Test
    fun splitAtGaps_withoutGapsKeepsTheSegments() {
        val points = listOf(point(1, 0), point(1, 5, latitude = 48.001), point(2, 40, latitude = 48.06))
        val segments = trackPointsForMap(points)

        assertEquals(segments, splitTrackPointsAtGaps(segments, emptyList()))
    }
}
