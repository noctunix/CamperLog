package app.restvolt.camperlog.widget

import java.time.Duration
import java.time.ZonedDateTime

/** Puffer nach Mitternacht, damit der ungenau geplante Job sicher im neuen Tag läuft. */
val MIDNIGHT_SLACK: Duration = Duration.ofMinutes(5)

/**
 * Wartezeit bis kurz nach dem nächsten Mitternacht der Zeitzone von [now]; Zeitumstellungen zählen als
 * echte Dauer, und fällt Mitternacht in eine Lücke, gilt der erste existierende Zeitpunkt des Tages.
 *
 * @param now der aktuelle Zeitpunkt in der Ortszeit des Geräts
 * @param slack Aufschlag nach Mitternacht
 * @return Dauer von [now] bis zum nächsten Tagesbeginn plus [slack]
 */
fun delayUntilNextMidnight(now: ZonedDateTime, slack: Duration = MIDNIGHT_SLACK): Duration {
    val nextMidnight = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
    return Duration.between(now, nextMidnight).plus(slack)
}
