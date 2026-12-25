package app.restvolt.camperlog.domain

import java.time.Instant
import java.time.LocalDate
import kotlin.math.abs

/** Abweichung in Prozent der Prognose, ab der eine Kontrollwiegung als deutlich abweichend gilt. */
const val LOAD_CHECK_DEVIATION_THRESHOLD_PERCENT = 5.0

/** Höchstlänge der Notiz einer Kontrollwiegung. */
const val MAX_LOAD_CHECK_NOTE_LENGTH = 1_000

/** Größter Betrag einer gespeicherten Prognose in kg; unplausible Werte werden nicht übernommen. */
const val MAX_LOAD_CHECK_FORECAST_KG = 1_000_000.0

/**
 * Eine echte Wiegung zu einem Beladungsprofil samt Momentaufnahme der damaligen Prognose. Die
 * Grundwiegung des Fahrzeugs bleibt davon unberührt. [profileId] ist `null`, wenn das Profil
 * gelöscht wurde; [profileName] bleibt dann erhalten. Gewogen wurde entweder [measuredTotalKg], beide
 * Achslasten oder beides; die Prognosewerte sind `null`, wenn die Prognose sie nicht liefern konnte.
 */
data class LoadCheckWeighing(
    val id: Long = 0,
    val uuid: String = "",
    val vehicleId: Long,
    val profileId: Long?,
    val profileName: String,
    val weighedOn: LocalDate,
    val measuredFrontAxleKg: Int? = null,
    val measuredRearAxleKg: Int? = null,
    val measuredTotalKg: Int? = null,
    val forecastFrontAxleKg: Double? = null,
    val forecastRearAxleKg: Double? = null,
    val forecastTotalKg: Double? = null,
    val note: String = "",
    val createdAt: Instant,
    val updatedAt: Instant,
)

/**
 * Gewogener Wert samt Prognose derselben Größe. [forecastKg] ist `null`, wenn die Prognose den Wert
 * nicht liefern konnte; dann gibt es keine Abweichung.
 */
data class WeighingComparison(val measuredKg: Int, val forecastKg: Double?) {

    /** Gewogen minus Prognose in kg, oder `null` ohne Prognose. */
    val deviationKg: Double? get() = forecastKg?.let { measuredKg - it }

    /** Abweichung in Prozent der Prognose, oder `null` ohne positive Prognose. */
    val deviationPercent: Double? get() = forecastKg?.takeIf { it > 0 }?.let { (measuredKg - it) / it * 100.0 }

    /** Ob der Betrag der Abweichung über [LOAD_CHECK_DEVIATION_THRESHOLD_PERCENT] liegt. */
    val isLarge: Boolean get() = deviationPercent?.let { abs(it) > LOAD_CHECK_DEVIATION_THRESHOLD_PERCENT } ?: false
}

/** Gewogene Gesamtmasse: die eingegebene, sonst die Summe beider Achslasten; `null`, wenn keines von beiden gewogen wurde. */
val LoadCheckWeighing.totalKg: Int?
    get() = measuredTotalKg ?: if (measuredFrontAxleKg != null && measuredRearAxleKg != null) measuredFrontAxleKg + measuredRearAxleKg else null

/** Vergleich der Gesamtmasse mit der Prognose, oder `null`, wenn sie nicht gewogen wurde. */
val LoadCheckWeighing.totalComparison: WeighingComparison?
    get() = totalKg?.let { WeighingComparison(it, forecastTotalKg) }

/** Vergleich der Vorderachslast mit der Prognose, oder `null`, wenn sie nicht gewogen wurde. */
val LoadCheckWeighing.frontComparison: WeighingComparison?
    get() = measuredFrontAxleKg?.let { WeighingComparison(it, forecastFrontAxleKg) }

/** Vergleich der Hinterachslast mit der Prognose, oder `null`, wenn sie nicht gewogen wurde. */
val LoadCheckWeighing.rearComparison: WeighingComparison?
    get() = measuredRearAxleKg?.let { WeighingComparison(it, forecastRearAxleKg) }

/** Ob mindestens ein gewogener Wert deutlich von seiner Prognose abweicht. */
val LoadCheckWeighing.hasLargeDeviation: Boolean
    get() = listOfNotNull(totalComparison, frontComparison, rearComparison).any { it.isLarge }

/**
 * Ob die gewogenen Werte gültig kombiniert sind: beide Achslasten oder keine, und mindestens die
 * Gesamtmasse oder die Achslasten.
 *
 * @param frontAxleKg gewogene Vorderachslast oder `null`
 * @param rearAxleKg gewogene Hinterachslast oder `null`
 * @param totalKg gewogene Gesamtmasse oder `null`
 * @return `true`, wenn die Kombination zulässig ist
 */
fun isValidCheckWeighingMeasurement(frontAxleKg: Int?, rearAxleKg: Int?, totalKg: Int?): Boolean =
    (frontAxleKg == null) == (rearAxleKg == null) && (totalKg != null || frontAxleKg != null)

/** Unvalidierte Eingaben des Formulars für eine Kontrollwiegung; Gewichte in ganzen kg. */
data class LoadCheckWeighingInput(
    val weighedOn: LocalDate? = null,
    val frontAxleKg: String = "",
    val rearAxleKg: String = "",
    val totalKg: String = "",
    val note: String = "",
)

/** Formularfelder, an denen ein Validierungsfehler auftreten kann. */
enum class LoadCheckWeighingField { DATE, FRONT_AXLE, REAR_AXLE, TOTAL, NOTE }

/** Grund eines Validierungsfehlers. Den Text dazu liefert die UI aus den String-Ressourcen. */
enum class LoadCheckWeighingError {
    REQUIRED,
    DATE_IN_FUTURE,
    INVALID_NUMBER,
    NOT_POSITIVE,
    TOO_LARGE,
    AXLE_MISSING,
    MEASUREMENT_REQUIRED,
    TOO_LONG,
}

/**
 * Prüft alle fachlichen Regeln einer Kontrollwiegungs-Eingabe.
 *
 * @param today Bezugstag; die Wiegung darf nicht danach liegen
 * @return Fehlergrund je fehlerhaftem Feld; leer, wenn die Eingabe gültig ist
 */
fun LoadCheckWeighingInput.validate(today: LocalDate = LocalDate.now()): Map<LoadCheckWeighingField, LoadCheckWeighingError> = buildMap {
    when {
        weighedOn == null -> put(LoadCheckWeighingField.DATE, LoadCheckWeighingError.REQUIRED)
        weighedOn.isAfter(today) -> put(LoadCheckWeighingField.DATE, LoadCheckWeighingError.DATE_IN_FUTURE)
    }
    weightError(frontAxleKg)?.let { put(LoadCheckWeighingField.FRONT_AXLE, it) }
    weightError(rearAxleKg)?.let { put(LoadCheckWeighingField.REAR_AXLE, it) }
    weightError(totalKg)?.let { put(LoadCheckWeighingField.TOTAL, it) }
    val weightFields = setOf(LoadCheckWeighingField.FRONT_AXLE, LoadCheckWeighingField.REAR_AXLE, LoadCheckWeighingField.TOTAL)
    if (keys.none { it in weightFields }) {
        val front = parseWeightKg(frontAxleKg)
        val rear = parseWeightKg(rearAxleKg)
        when {
            front == null && rear != null -> put(LoadCheckWeighingField.FRONT_AXLE, LoadCheckWeighingError.AXLE_MISSING)
            front != null && rear == null -> put(LoadCheckWeighingField.REAR_AXLE, LoadCheckWeighingError.AXLE_MISSING)
            front == null && parseWeightKg(totalKg) == null -> put(LoadCheckWeighingField.TOTAL, LoadCheckWeighingError.MEASUREMENT_REQUIRED)
        }
    }
    if (note.trim().length > MAX_LOAD_CHECK_NOTE_LENGTH) put(LoadCheckWeighingField.NOTE, LoadCheckWeighingError.TOO_LONG)
}

/**
 * Erzeugt aus einer gültigen Eingabe eine neue Kontrollwiegung für [profile] und hält dabei die
 * Prognose [forecast] fest. Vorher muss [validate] leer sein.
 *
 * @param vehicleId das Fahrzeug, zu dem die Wiegung gehört
 * @param profile das Profil, gegen das gewogen wurde
 * @param forecast die Prognose des Profils zum Zeitpunkt der Wiegung, oder `null`, wenn es keine gab
 * @return die Kontrollwiegung mit id 0; Kennung und Zeitstempel vergibt das Repository
 */
fun LoadCheckWeighingInput.toNewWeighing(vehicleId: Long, profile: LoadProfile, forecast: LoadForecast?): LoadCheckWeighing = LoadCheckWeighing(
    vehicleId = vehicleId,
    profileId = profile.id,
    profileName = profile.name,
    weighedOn = checkNotNull(weighedOn) { "Datum muss vor dem Speichern validiert sein" },
    measuredFrontAxleKg = parseWeightKg(frontAxleKg),
    measuredRearAxleKg = parseWeightKg(rearAxleKg),
    measuredTotalKg = parseWeightKg(totalKg),
    forecastFrontAxleKg = forecast?.frontAxleKg?.plausibleForecast(),
    forecastRearAxleKg = forecast?.rearAxleKg?.plausibleForecast(),
    forecastTotalKg = forecast?.totalKg?.plausibleForecast(),
    note = note.trim(),
    createdAt = Instant.EPOCH,
    updatedAt = Instant.EPOCH,
)

/**
 * Übernimmt Datum, gewogene Werte und Notiz einer gültigen Eingabe in [original]; Profil und
 * Prognose bleiben wie festgehalten. Vorher muss [validate] leer sein.
 *
 * @param original die bearbeitete Kontrollwiegung
 * @return die geänderte Kontrollwiegung
 */
fun LoadCheckWeighingInput.applyTo(original: LoadCheckWeighing): LoadCheckWeighing = original.copy(
    weighedOn = checkNotNull(weighedOn) { "Datum muss vor dem Speichern validiert sein" },
    measuredFrontAxleKg = parseWeightKg(frontAxleKg),
    measuredRearAxleKg = parseWeightKg(rearAxleKg),
    measuredTotalKg = parseWeightKg(totalKg),
    note = note.trim(),
)

/** Wandelt eine gespeicherte Kontrollwiegung in editierbare Formulardaten um. */
fun LoadCheckWeighing.toInput(): LoadCheckWeighingInput = LoadCheckWeighingInput(
    weighedOn = weighedOn,
    frontAxleKg = measuredFrontAxleKg?.toString().orEmpty(),
    rearAxleKg = measuredRearAxleKg?.toString().orEmpty(),
    totalKg = measuredTotalKg?.toString().orEmpty(),
    note = note,
)

private fun Double.plausibleForecast(): Double? = takeIf { it.isFinite() && abs(it) <= MAX_LOAD_CHECK_FORECAST_KG }

private fun parseWeightKg(text: String): Int? = text.trim().toIntOrNull()?.takeIf { it > 0 }

private fun weightError(text: String): LoadCheckWeighingError? {
    if (text.isBlank()) return null
    val value = text.trim().toIntOrNull() ?: return LoadCheckWeighingError.INVALID_NUMBER
    return when {
        value <= 0 -> LoadCheckWeighingError.NOT_POSITIVE
        value > MAX_WEIGHT_KG -> LoadCheckWeighingError.TOO_LARGE
        else -> null
    }
}
