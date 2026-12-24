package app.restvolt.camperlog.domain

import kotlinx.coroutines.flow.first
import java.time.LocalDate

/**
 * Legt einen Ein-Klick-Bordbuch-Eintrag an. Kassette, Grauwasser und Gasflasche erweitern die
 * Ver-/Entsorgungs-Station des Tages oder legen sie an, Tanken legt eine neue Station an; alle
 * übrigen Arten bleiben unverknüpfte Einträge.
 *
 * @param logs Zugriff auf das Bordbuch
 * @param stations Zugriff auf die Stationen
 * @param vehicleId das Fahrzeug des Eintrags
 * @param type die erfasste Art
 * @param date der Tag der Erfassung
 * @return der angelegte Eintrag, bei Arten mit Station mit dieser verknüpft
 * @throws android.database.SQLException wenn das Speichern scheitert
 */
suspend fun recordQuickLogEntry(logs: LogRepository, stations: StationRepository, vehicleId: Long, type: LogType, date: LocalDate): LogEntry {
    val service = quickSupplyService(type)
    return when {
        service != null -> {
            val existing = stations.findSupplyStation(vehicleId, date)
            val tourId = stations.defaultTourId(vehicleId, date)
            val stationId = stations.save(quickSupplyStation(existing, vehicleId, service, date, tourId))
            linkedEntryOf(logs, stationId, type)
        }
        type == LogType.FUELED -> {
            val tourId = stations.defaultTourId(vehicleId, date)
            val stationId = stations.save(quickFuelStation(vehicleId, date, tourId))
            linkedEntryOf(logs, stationId, type)
        }
        else -> logs.add(vehicleId, type, date)
    }
}

private suspend fun linkedEntryOf(logs: LogRepository, stationId: Long, type: LogType): LogEntry =
    checkNotNull(logs.linkedEntry(stationId, type)) { "Speichern der Station muss den verknüpften Eintrag anlegen" }

/**
 * Macht einen mit [recordQuickLogEntry] angelegten Eintrag wieder rückgängig; eine dabei leer
 * gewordene Station verschwindet mit ihm.
 *
 * @param logs Zugriff auf das Bordbuch
 * @param stations Zugriff auf die Stationen
 * @param entry der zu entfernende Eintrag
 * @throws android.database.SQLException wenn das Entfernen scheitert
 */
suspend fun undoQuickLogEntry(logs: LogRepository, stations: StationRepository, entry: LogEntry) {
    val station = entry.stationId?.let { stations.observeStation(it).first() }
    if (station == null) logs.delete(entry.id) else removeLinkedLogEntry(stations, logs, station, entry)
}
