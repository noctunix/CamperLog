package app.restvolt.camperlog.domain

/** Reserve in Prozent, unterhalb der eine Achse als knapp gilt und Entlastungshinweise erscheinen. */
private const val TIGHT_RESERVE_PERCENT = 5.0

/** Höchstzahl der Verursacher in einem [AxleRelief]. */
private const val MAX_RELIEF_CONTRIBUTORS = 3

/** Verlagerte Masse in kg, auf die sich [AxleRelief.shiftKgPerTenKgMetre] bezieht. */
private const val LEVER_MASS_KG = 10.0

private const val CM_PER_METRE = 100.0

/** Anzahl der Achsen, für die Entlastungshinweise berechnet werden (vorne und hinten). */
private const val RELIEF_AXLES = 2

/** Woher eine [AxleContribution] kommt. */
sealed interface AxleLoadSource {
    /** Ein Gegenstand des Plans. */
    data class Item(val item: LoadItem) : AxleLoadSource

    /** Der Inhalt eines Tanks. */
    data class Tank(val kind: LoadTankKind) : AxleLoadSource
}

/**
 * Absolute Last eines Gegenstands oder Tankinhalts auf den Achsen.
 *
 * @param source Gegenstand oder Tank
 * @param massKg Masse in kg
 * @param axleKg Anteil je Achse in kg, Index 0 vorne, 1 hinten; kann bei einer Position außerhalb
 *   der Achsen negativ sein
 * @param behindRearAxle `true`, wenn die Position hinter der Hinterachse liegt: Die Hinterachse trägt dann
 *   mehr als [massKg], die Vorderachse wird entlastet
 */
data class AxleContribution(
    val source: AxleLoadSource,
    val massKg: Double,
    val axleKg: List<Double>,
    val behindRearAxle: Boolean,
)

/**
 * Verteilt jeden im Profil aktiven Gegenstand und jeden Tankinhalt mit bekannter Position auf die Achsen.
 *
 * @param vehicle Fahrzeug mit Radstand und Tankkapazitäten
 * @param plan Beladungsplan des Fahrzeugs
 * @param profileId Profil, dessen Aktivierungen und Füllstände gelten
 * @return die Anteile in der Reihenfolge Gegenstände, dann Tanks; leer ohne erfassten Radstand
 */
fun axleContributions(vehicle: Vehicle, plan: LoadPlan, profileId: Long): List<AxleContribution> {
    val wheelbaseCm = vehicle.wheelbaseCm?.takeIf { it > 0 } ?: return emptyList()
    val contributions = mutableListOf<AxleContribution>()

    fun add(source: AxleLoadSource, massKg: Double, positionCm: Int) {
        val delta = axleDelta(massKg, positionCm, wheelbaseCm)
        contributions += AxleContribution(source, massKg, listOf(delta.frontKg, delta.rearKg), positionCm > wheelbaseCm)
    }

    for (item in plan.items) {
        val active = plan.itemStates.firstOrNull { it.profileId == profileId && it.itemId == item.id }?.active ?: item.inWeighing
        val positionCm = item.positionCm
        if (active && positionCm != null) add(AxleLoadSource.Item(item), item.totalMassKg, positionCm)
    }
    for (kind in LoadTankKind.entries) {
        kind.capacityDlOf(vehicle) ?: continue
        val settings = plan.tankSettingsOrDefault(vehicle, kind)
        val positionCm = settings.positionCm ?: continue
        val massKg = plan.tankLevelDl(vehicle, profileId, kind) * settings.densityGramsPerLitre / 10_000.0
        add(AxleLoadSource.Tank(kind), massKg, positionCm)
    }
    return contributions
}

/**
 * Hinweis zur Entlastung einer knappen oder überladenen Achse.
 *
 * @param axleIndex betroffene Achse, 0 vorne, 1 hinten
 * @param reserveKg Reserve der engsten Prüfung (Achslast oder Reifen) in kg, negativ bei Überladung
 * @param contributors die größten Verursacher auf dieser Achse, absteigend nach ihrem Anteil
 * @param shiftKgPerTenKgMetre Wie viel kg die Achse entlastet wird, wenn 10 kg um 1 m zur anderen Achse hin verlagert werden
 */
data class AxleRelief(
    val axleIndex: Int,
    val reserveKg: Double,
    val contributors: List<AxleContribution>,
    val shiftKgPerTenKgMetre: Double,
)

/**
 * Bestimmt, welche Achse zu entlasten ist und wodurch. Gilt nur für Fahrzeuge mit genau zwei Achsen.
 *
 * @param vehicle Fahrzeug mit Radstand
 * @param forecast Hochrechnung mit den Achs- und Reifenprüfungen
 * @param contributions Anteile aus [axleContributions]
 * @return der Hinweis für die Achse mit der geringsten Reserve in kg, sobald deren engste Prüfung
 *   überschritten oder unter 5 % Reserve ist; sonst `null`, auch ohne Radstand
 */
fun axleRelief(vehicle: Vehicle, forecast: LoadForecast, contributions: List<AxleContribution>): AxleRelief? {
    val wheelbaseCm = vehicle.wheelbaseCm?.takeIf { it > 0 } ?: return null
    if (vehicle.axles.size != RELIEF_AXLES) return null
    val checksByAxle = listOf(
        listOfNotNull(forecast.frontAxleCheck, forecast.frontTireCheck),
        listOfNotNull(forecast.rearAxleCheck, forecast.rearTireCheck),
    )
    val (axleIndex, check) = checksByAxle
        .mapIndexedNotNull { index, checks ->
            checks
                .filter { !it.ok || it.reservePercent < TIGHT_RESERVE_PERCENT }
                .minByOrNull { it.reserveKg }
                ?.let { index to it }
        }
        .minByOrNull { (_, check) -> check.reserveKg } ?: return null
    val contributors = contributions
        .filter { it.axleKg[axleIndex] > 0 }
        .sortedByDescending { it.axleKg[axleIndex] }
        .take(MAX_RELIEF_CONTRIBUTORS)
    return AxleRelief(
        axleIndex = axleIndex,
        reserveKg = check.reserveKg,
        contributors = contributors,
        shiftKgPerTenKgMetre = LEVER_MASS_KG * CM_PER_METRE / wheelbaseCm,
    )
}
