package app.restvolt.camperlog.domain

/** Kleinster Lastindex der Tabelle in [loadIndexToKg]. */
const val MIN_LOAD_INDEX = 50

/** Größter Lastindex der Tabelle in [loadIndexToKg]. */
const val MAX_LOAD_INDEX = 150

/** Anzahl der Achsen, für die eine Reifenprüfung berechnet wird (vorne und hinten). */
private const val TIRE_CHECK_AXLES = 2

/** Tragfähigkeit je Reifen in kg nach ISO/ETRTO für die Lastindizes [MIN_LOAD_INDEX] bis [MAX_LOAD_INDEX] in Reihenfolge. */
private val LOAD_INDEX_KG = intArrayOf(
    190, 195, 200, 206, 212, 218, 224, 230, 236, 243,
    250, 257, 265, 272, 280, 290, 300, 307, 315, 325,
    335, 345, 355, 365, 375, 387, 400, 412, 425, 437,
    450, 462, 475, 487, 500, 515, 530, 545, 560, 580,
    600, 615, 630, 650, 670, 690, 710, 730, 750, 775,
    800, 825, 850, 875, 900, 925, 950, 975, 1000, 1030,
    1060, 1090, 1120, 1150, 1180, 1215, 1250, 1285, 1320, 1360,
    1400, 1450, 1500, 1550, 1600, 1650, 1700, 1750, 1800, 1850,
    1900, 1950, 2000, 2060, 2120, 2180, 2240, 2300, 2360, 2430,
    2500, 2575, 2650, 2725, 2800, 2900, 3000, 3075, 3150, 3250,
    3350,
)

/**
 * Tragfähigkeit eines einzelnen Reifens.
 *
 * @param loadIndex Lastindex (LI) des Reifens
 * @return Tragfähigkeit in kg, oder `null`, wenn [loadIndex] außerhalb von [MIN_LOAD_INDEX]..[MAX_LOAD_INDEX] liegt
 */
fun loadIndexToKg(loadIndex: Int): Int? = LOAD_INDEX_KG.getOrNull(loadIndex - MIN_LOAD_INDEX)

/**
 * Gesamttragfähigkeit der Reifen einer Achse: zwei Reifen, bei [Axle.dualTires] vier. Ohne
 * [Axle.secondLoadIndex] gilt für die inneren Zwillingsreifen der Lastindex der äußeren.
 *
 * @return Tragfähigkeit in kg, oder `null`, wenn kein gültiger Lastindex erfasst ist
 */
fun Axle.tireCapacityKg(): Int? {
    val outerKg = loadIndex?.let(::loadIndexToKg) ?: return null
    if (!dualTires) return 2 * outerKg
    val innerKg = (secondLoadIndex ?: loadIndex).let(::loadIndexToKg) ?: return null
    return 2 * outerKg + 2 * innerKg
}

/**
 * Prüft die Last einer Achse gegen die Tragfähigkeit ihrer Reifen. Nur für Fahrzeuge mit genau
 * zwei Achsen (vorne, hinten).
 *
 * @param axleIndex 0 für die Vorder-, 1 für die Hinterachse
 * @param axleKg Last der Achse in kg, oder `null`, wenn sie nicht bekannt ist
 * @return Prüfergebnis, oder `null` ohne Achslast, ohne gültigen Lastindex oder bei einer anderen Achsenzahl
 */
fun Vehicle.tireLoadCheck(axleIndex: Int, axleKg: Double?): LoadLimitCheck? {
    if (axleKg == null || axles.size != TIRE_CHECK_AXLES) return null
    return checkLimit(axleKg, axles[axleIndex].tireCapacityKg())
}
