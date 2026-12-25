package app.restvolt.camperlog.domain

import java.time.Duration
import java.time.Instant

/** Ab diesem Zeitabstand zwischen zwei Punkten eines Segments kommt eine Lücke in Frage. */
val TRACK_GAP_MIN_DURATION: Duration = Duration.ofMinutes(15)

/** Ab dieser Luftlinie zwischen zwei Punkten gilt der Zeitabstand als Lücke; darunter stand das Fahrzeug nur. */
const val TRACK_GAP_MIN_DISTANCE_M: Double = 1_000.0

/**
 * Eine Lücke im Track: zwischen [from] und [to] liegt im [segment] kein Punkt, obwohl sich die Position
 * um [distanceMeters] (Luftlinie) geändert hat.
 */
data class TrackGap(val segment: Int, val from: Instant, val to: Instant, val distanceMeters: Double) {
    val duration: Duration get() = Duration.between(from, to)
}

/** Kennzahlen mehrerer [TrackGap]: Anzahl, längste Dauer und Summe der überbrückten Luftlinie. */
data class TrackGapSummary(val count: Int, val longest: Duration, val totalDistanceMeters: Double)

/**
 * Findet Lücken im Track: aufeinanderfolgende Punkte desselben Segments (nach Zeit sortiert) mit
 * mindestens [TRACK_GAP_MIN_DURATION] Abstand und mindestens [TRACK_GAP_MIN_DISTANCE_M] Luftlinie.
 * Zwischen Segmenten gibt es nie eine Lücke, und ein Stillstand (viel Zeit, kaum Weg) ist keine.
 *
 * @param points die Punkte der Tour in beliebiger Reihenfolge
 * @return die Lücken aufsteigend nach Segment und Beginn
 */
fun trackGaps(points: List<TrackPoint>): List<TrackGap> =
    points.groupBy { it.segment }.toSortedMap().flatMap { (segment, inSegment) ->
        inSegment.sortedBy { it.recordedAt }.zipWithNext().mapNotNull { (a, b) ->
            val distance = distanceMeters(a.latitude, a.longitude, b.latitude, b.longitude)
            val gap = TrackGap(segment, a.recordedAt, b.recordedAt, distance)
            gap.takeIf { it.duration >= TRACK_GAP_MIN_DURATION && distance >= TRACK_GAP_MIN_DISTANCE_M }
        }
    }

/**
 * Fasst [gaps] zusammen.
 *
 * @param gaps die Lücken, auch leer
 * @return Anzahl, längste Dauer (bei keiner Lücke null Sekunden) und Summe der Luftlinien
 */
fun summarizeTrackGaps(gaps: List<TrackGap>): TrackGapSummary = TrackGapSummary(
    count = gaps.size,
    longest = gaps.maxOfOrNull { it.duration } ?: Duration.ZERO,
    totalDistanceMeters = gaps.sumOf { it.distanceMeters },
)

/**
 * Teilt die Linienzüge der Karte an den [gaps], damit die Lücke nicht als durchgezogene Strecke
 * erscheint. Die Reihenfolge bleibt erhalten; ohne Lücke ist das Ergebnis [segments].
 *
 * @param segments die Punkte je Segment, nach Zeit sortiert (siehe [trackPointsForMap])
 * @param gaps die Lücken derselben Punkte
 * @return die Teilstücke; direkt aufeinanderfolgende Teilstücke desselben Segments grenzen an eine Lücke
 */
fun splitTrackPointsAtGaps(segments: List<List<TrackPoint>>, gaps: List<TrackGap>): List<List<TrackPoint>> {
    val gapStarts = gaps.map { it.segment to it.from }.toSet()
    return segments.flatMap { segment ->
        val runs = mutableListOf<MutableList<TrackPoint>>()
        for (point in segment) {
            val previous = runs.lastOrNull()?.last()
            if (previous == null || (point.segment to previous.recordedAt) in gapStarts) {
                runs += mutableListOf(point)
            } else {
                runs.last() += point
            }
        }
        runs
    }
}
