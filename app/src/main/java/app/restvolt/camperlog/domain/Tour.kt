package app.restvolt.camperlog.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/**
 * Eine Wohnmobil-Tour. [costs] enthält höchstens einen Betrag je Währung.
 * Eine Tour mit [id] 0 ist noch nicht gespeichert. [uuid] identifiziert die Tour geräteübergreifend
 * (z. B. beim Import); leer bedeutet „noch nicht vergeben“, das Repository vergibt sie beim Anlegen.
 *
 * [manualCountriesAdded] und [manualCountriesRemoved] sind von Hand nachgetragene bzw. ausgeblendete
 * Länder zusätzlich zu den automatisch erkannten (siehe [tourCountries]); dieselbe
 * ISO-3166-1-alpha-2-Code steht nie in beiden Mengen zugleich.
 */
data class Tour(
    val id: Long = 0,
    val uuid: String = "",
    /** 0 bedeutet beim Speichern „aktuelles Fahrzeug" (das Repository löst das auf). */
    val vehicleId: Long = 0,
    val startDate: LocalDate,
    /** Abschlussdatum; `null` kennzeichnet eine laufende Tour. */
    val endDate: LocalDate?,
    /** Uhrzeit zum Start, falls bekannt. */
    val startTime: LocalTime? = null,
    /** Uhrzeit zum Ende, falls bekannt. */
    val endTime: LocalTime? = null,
    val destination: String,
    /** Freitext-Name der Tour; leer bedeutet, dass [displayTitle] auf [destination] zurückfällt. */
    val name: String = "",
    /** URL-/dateinamensicherer Kurzname für Berichte und Exporte; siehe [app.restvolt.camperlog.domain.suggestSlug]. */
    val slug: String = "",
    val tourType: TourType,
    val travelDays: Int,
    val overnightStays: Int,
    val distanceKm: Int,
    val costs: List<Money>,
    val notes: String,
    val mapLink: String?,
    val createdAt: Instant,
    val updatedAt: Instant,
    val manualCountriesAdded: Set<String> = emptySet(),
    val manualCountriesRemoved: Set<String> = emptySet(),
    /** `true` für die simulierte Demo-Tour des Tutorials; wird nie gesichert oder exportiert. */
    val isDemo: Boolean = false,
) {
    /** Jahr der Tour, bestimmt durch das Startdatum. */
    val year: Int get() = startDate.year
}

/** Anzeigename der Tour: [Tour.name] falls gesetzt, sonst [Tour.destination], sonst [fallback]. */
fun Tour.displayTitle(fallback: String): String = name.ifBlank { destination }.ifBlank { fallback }

/**
 * Die laufende (nicht beendete) Tour des Fahrzeugs [vehicleId]; Demo-Touren zählen nie.
 *
 * @param vehicleId id des Fahrzeugs, dessen laufende Tour gesucht wird
 * @return die erste laufende Tour des Fahrzeugs in Listenreihenfolge, oder `null`, wenn keine läuft
 */
fun List<Tour>.runningTourOf(vehicleId: Long): Tour? =
    firstOrNull { it.vehicleId == vehicleId && it.endDate == null && !it.isDemo }

/** Art der Tour mit stabilem Exportwert [csvValue]. */
enum class TourType(val csvValue: String) {
    DAY_TRIP("Tagestour"),
    WEEKEND("Wochenende"),
    VACATION("Urlaub"),
}

/** Ob eine Strompauschale vor Ort galt, mit stabilem Exportwert [csvValue]. */
enum class ElectricityFlatRate(val csvValue: String) {
    YES("ja"),
    NO("nein"),
    NOT_USED("nicht genutzt"),
}

/** Qualität des Mobilfunknetzes am Platz, mit stabilem Exportwert [csvValue]. */
enum class LteQuality(val csvValue: String) {
    GOOD("gut"),
    OK("geht so"),
    BAD("schlecht"),
}

/** Neigung des Standplatzes, mit stabilem Exportwert [csvValue]. */
enum class PitchSlope(val csvValue: String) {
    LEVEL("gerade"),
    SLOPED("abschüssig"),
}

/**
 * Aufsummierte Kennzahlen über eine Menge von Touren; [costs] je Währung, sortiert nach Code.
 * [categoryCosts] ist die Aufschlüsselung der enthaltenen Stationskosten nach Kategorie, für eine
 * aufklappbare Anzeige; manuelle Tourkosten haben keine Kategorie und stecken nur in [costs].
 */
data class TourTotals(
    val tours: Int,
    val distanceKm: Long,
    val travelDays: Long,
    val overnightStays: Long,
    val costs: List<Money>,
    val categoryCosts: Map<CostCategory, List<Money>> = emptyMap(),
)

/** Kennzahlen [totals] aller Touren, die im Jahr [year] beginnen. */
data class YearTotals(val year: Int, val totals: TourTotals)
