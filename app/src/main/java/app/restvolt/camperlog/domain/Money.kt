package app.restvolt.camperlog.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormatSymbols
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/** Euro, die Vorgabewährung. */
val EUR: Currency = Currency.getInstance("EUR")

/** Häufige Reisewährungen, die in der Auswahl oben stehen. */
val QUICK_CURRENCIES: List<Currency> =
    listOf("EUR", "DKK", "NOK", "SEK", "CHF", "GBP", "PLN", "CZK", "HUF", "ISK").map(Currency::getInstance)

/** Alle Währungen nach ISO 4217 außer Rechnungseinheiten wie Gold (XAU), sortiert nach Code. */
val ALL_CURRENCIES: List<Currency> by lazy {
    Currency.getAvailableCurrencies().filter { it.defaultFractionDigits >= 0 }.sortedBy { it.currencyCode }
}

/** Betrag [minor] in der kleinsten Einheit von [currency], z. B. Cent. */
data class Money(val minor: Long, val currency: Currency)

/** Summiert Beträge je Währung, sortiert nach Währungscode. Summen von 0 fallen weg. */
fun Iterable<Money>.sumByCurrency(): List<Money> =
    groupBy(Money::currency)
        .map { (currency, amounts) -> Money(amounts.sumMinor(), currency) }
        .filter { it.minor != 0L }
        .sortedBy { it.currency.currencyCode }

/**
 * Summiert die Beträge in der kleinsten Einheit, ohne auf die Währung zu achten.
 *
 * @throws ArithmeticException statt still überzulaufen, wenn die Summe nicht in [Long] passt
 */
fun Iterable<Money>.sumMinor(): Long = fold(0L) { sum, money -> Math.addExact(sum, money.minor) }

/** Formatiert Beträge mehrerer Währungen, z. B. `1.234,56 € · 3.200,00 NOK`; ohne Beträge `0,00 €`. */
fun formatAmounts(amounts: List<Money>, locale: Locale): String =
    if (amounts.isEmpty()) {
        formatAmount(0, EUR, locale)
    } else {
        amounts.joinToString(" · ") { formatAmount(it.minor, it.currency, locale) }
    }

/**
 * Durchschnitt von [amounts] je Nacht, kaufmännisch auf die kleinste Einheit gerundet.
 *
 * @param amounts Beträge je Währung, wie sie [sumByCurrency] liefert
 * @param nights Anzahl der Nächte
 * @return der Betrag je Nacht, oder `null` bei keinem oder mehreren Währungen und bei weniger als einer Nacht
 */
fun perNight(amounts: List<Money>, nights: Int): Money? {
    val total = amounts.singleOrNull() ?: return null
    if (nights <= 0) return null
    val average = BigDecimal.valueOf(total.minor).divide(BigDecimal(nights), 0, RoundingMode.HALF_UP)
    return Money(average.toLong(), total.currency)
}

/** Nachkommastellen von [currency], z. B. 2 für EUR und 0 für ISK. */
val Currency.fractionDigits: Int
    get() = defaultFractionDigits.coerceAtLeast(0)

/**
 * Wandelt einen Betrag wie `12`, `12,5`, `1.234,56`, `1,234.56` oder `12.50` verlustfrei in die
 * kleinste Einheit von [currency] um (Cent bei EUR).
 *
 * Komma und Punkt werden beide akzeptiert. Kommen beide vor, ist das letzte Zeichen das
 * Dezimaltrennzeichen. Steht nur ein einzelnes Trennzeichen vor genau drei Ziffern, entscheidet
 * [locale]: Ist es dort das Dezimaltrennzeichen, wäre der Betrag zu genau und ist ungültig, sonst
 * ist es ein Tausendertrennzeichen. Leerzeichen, Apostrophe, Währungssymbol und -code werden ignoriert.
 *
 * @return Betrag in der kleinsten Einheit oder `null`, wenn die Eingabe kein gültiger, nicht
 *   negativer Betrag ist
 */
fun parseAmount(input: String, currency: Currency, locale: Locale): Long? =
    (readAmount(input, currency, locale) as? AmountReading.Valid)?.minor

/**
 * Höchstbetrag eines Kostenpostens in der kleinsten Einheit: 100 Mrd. €, 10 Mrd. KWD, 10 Billionen ¥.
 * So bleibt jede Summe einer Währung bis rund 900.000 Posten im Wertebereich von [Long].
 */
const val MAX_AMOUNT_MINOR = 10_000_000_000_000L

/** Ergebnis von [readAmount]: gültig, zu groß oder kein Betrag. */
sealed interface AmountReading {
    data class Valid(val minor: Long) : AmountReading
    data object TooLarge : AmountReading
    data object Invalid : AmountReading
}

/** Wie [parseAmount], unterscheidet aber zu große von ungültigen Eingaben. */
fun readAmount(input: String, currency: Currency, locale: Locale): AmountReading {
    val text = input
        .replace(currency.currencyCode, "", ignoreCase = true)
        .replace(currency.getSymbol(locale), "")
        .replace("€", "")
    val digits = currency.fractionDigits
    val value = parseDecimal(text, locale, maxFractionDigits = digits) ?: return AmountReading.Invalid
    return amountReading(value.movePointRight(digits))
}

/** Prüft einen Betrag in der kleinsten Einheit gegen [MAX_AMOUNT_MINOR]. */
internal fun amountReading(minor: BigDecimal): AmountReading =
    if (minor > BigDecimal.valueOf(MAX_AMOUNT_MINOR)) AmountReading.TooLarge else AmountReading.Valid(minor.longValueExact())

/**
 * Liest eine nicht negative Dezimalzahl nach den Trennzeichen-Regeln von [parseAmount].
 * Leerzeichen und Apostrophe als Tausendertrennzeichen werden ignoriert.
 *
 * @return Zahl mit der eingegebenen Anzahl Nachkommastellen oder `null`, wenn die Eingabe ungültig
 *   ist oder mehr als [maxFractionDigits] Nachkommastellen hat
 */
internal fun parseDecimal(input: String, locale: Locale, maxFractionDigits: Int): BigDecimal? {
    val text = input.filterNot { it.isWhitespace() || Character.isSpaceChar(it) || it == '\'' || it == '’' }
    if (text.isEmpty() || text.any { !it.isDigit() && it != '.' && it != ',' }) return null

    val lastSeparator = text.indexOfLast { it == '.' || it == ',' }
    if (lastSeparator < 0) return decimalOf(text, "")

    val separator = text[lastSeparator]
    val tail = text.substring(lastSeparator + 1)
    val head = text.substring(0, lastSeparator)
    val mixed = head.any { it != separator && (it == '.' || it == ',') }
    val single = separator !in head
    val isDecimal = when {
        mixed -> true
        !single -> false
        tail.length != 3 -> true
        else -> separator == DecimalFormatSymbols.getInstance(locale).decimalSeparator
    }
    return if (isDecimal) {
        val integer = if (mixed) ungroup(head, head.first { !it.isDigit() }) else head
        if (tail.isEmpty() || tail.length > maxFractionDigits) null else integer?.let { decimalOf(it, tail) }
    } else {
        ungroup(text, separator)?.let { decimalOf(it, "") }
    }
}

/** Entfernt Tausendertrennzeichen [separator]; `null`, wenn die Gruppen nicht dreistellig sind. */
private fun ungroup(text: String, separator: Char): String? {
    val groups = text.split(separator)
    val valid = groups.first().length in 1..3 && groups.drop(1).all { it.length == 3 } &&
        groups.all { group -> group.all(Char::isDigit) }
    return if (valid) groups.joinToString("") else null
}

private fun decimalOf(integer: String, fraction: String): BigDecimal? {
    if (integer.isEmpty()) return null
    return BigDecimal(if (fraction.isEmpty()) integer else "$integer.$fraction")
}

/** Formatiert [minor] für die Anzeige nach den Regeln von [locale], z. B. `1.234,56 €`. */
fun formatAmount(minor: Long, currency: Currency, locale: Locale): String =
    NumberFormat.getCurrencyInstance(locale).apply {
        this.currency = currency
        minimumFractionDigits = currency.fractionDigits
        maximumFractionDigits = currency.fractionDigits
    }.format(BigDecimal.valueOf(minor, currency.fractionDigits))

/** Formatiert [minor] als editierbaren Eingabewert ohne Tausendertrennzeichen, z. B. `1234,56`. */
fun amountToInput(minor: Long, currency: Currency, locale: Locale): String =
    amountToDecimal(minor, currency).replace('.', DecimalFormatSymbols.getInstance(locale).decimalSeparator)

/** Formatiert [minor] als maschinenlesbare Dezimalzahl mit Punkt, z. B. `1234.56`. */
fun amountToDecimal(minor: Long, currency: Currency): String =
    BigDecimal.valueOf(minor, currency.fractionDigits).toPlainString()
