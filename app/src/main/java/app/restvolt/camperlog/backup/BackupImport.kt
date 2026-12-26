package app.restvolt.camperlog.backup

/** Wie eine Sicherung mit den vorhandenen Daten verrechnet wird. */
enum class ImportMode {
    /**
     * Touren, Fahrzeuge und Reparaturen werden über ihre UUID abgeglichen: Neue werden angelegt,
     * vorhandene nur ersetzt, wenn die Sicherung eine neuere Fassung enthält; das gilt auch für
     * Anhänge, deren Koordinaten und Größe sich aber nur zusammen mit ihrer Datei ändern (ohne Datei
     * in der Sicherung wird bei geänderten Koordinaten nichts übernommen). Bordbuch-Einträge sind unveränderlich und
     * werden nur angelegt, wenn ihre UUID noch unbekannt ist. Kurse werden
     * nach Kursdatum übernommen. Die Hauptwährung und das aktuelle Fahrzeug bleiben.
     */
    MERGE,

    /**
     * Alle Touren, Fahrzeuge, Reparaturen, Bordbuch-Einträge und Kurse werden gelöscht und durch
     * die Sicherung samt Hauptwährung und aktuellem Fahrzeug ersetzt.
     */
    REPLACE,
}

/**
 * Ergebnis eines Imports; [unchangedTours] zählt Touren, deren gespeicherte Fassung neuer oder
 * gleich alt war. Bordbuch-Einträge sind unveränderlich, daher gibt es für sie keine Zählung
 * aktualisierter oder unveränderter Einträge. [addedStations] zählt auch die aus alten
 * Stellplatz-Feldern abgeleiteten Übernachtungs-Stationen. [importedAttachmentFileNames] sind die
 * Dateinamen der neu angelegten oder samt Datei aktualisierten Anhänge; nur deren Dateien aus einer
 * ZIP-Sicherung gehören an ihren endgültigen Platz. [updatedAttachments] zählt auch Anhänge, bei denen
 * nur Beschriftung und Änderungszeit übernommen wurden, weil die Datei fehlte und die Koordinaten gleich waren.
 */
data class ImportResult(
    val addedTours: Int,
    val updatedTours: Int,
    val unchangedTours: Int,
    val importedRates: Int,
    val addedVehicles: Int = 0,
    val updatedVehicles: Int = 0,
    val addedRepairs: Int = 0,
    val updatedRepairs: Int = 0,
    val addedLogEntries: Int = 0,
    val addedStations: Int = 0,
    val updatedStations: Int = 0,
    val addedDocuments: Int = 0,
    val updatedDocuments: Int = 0,
    val addedDiaryEntries: Int = 0,
    val updatedDiaryEntries: Int = 0,
    val addedChecklistTemplates: Int = 0,
    val updatedChecklistTemplates: Int = 0,
    val addedChecklists: Int = 0,
    val updatedChecklists: Int = 0,
    val addedHomeLocations: Int = 0,
    val updatedHomeLocations: Int = 0,
    val addedAttachments: Int = 0,
    val updatedAttachments: Int = 0,
    val importedAttachmentFileNames: Set<String> = emptySet(),
    val addedTrackPoints: Int = 0,
    val addedLoadItems: Int = 0,
    val updatedLoadItems: Int = 0,
    val addedLoadProfiles: Int = 0,
    val updatedLoadProfiles: Int = 0,
    val addedLoadCheckWeighings: Int = 0,
    val updatedLoadCheckWeighings: Int = 0,
    /** Anzahl der Zahlungsarten, die nach dem Import in der Liste stehen; 0, wenn die Sicherung keine enthielt. */
    val importedPaymentMethods: Int = 0,
    /** Number of imported payment methods dropped because the list is full. */
    val skippedPaymentMethods: Int = 0,
)

/** Spielt eine geprüfte Sicherung ein, vollständig oder gar nicht. */
fun interface BackupImporter {
    /**
     * Spielt [backup] im Modus [mode] ein.
     *
     * @param backup geprüfte Sicherung
     * @param mode Verrechnung mit den vorhandenen Daten
     * @param availableAttachmentFiles Dateinamen der Anhangsdateien, die der Aufrufer nach dem Import
     *   an ihren Platz verschieben kann; leer bei einer Sicherung ohne Dateien
     * @return Zählung und die Dateinamen, deren Dateien zu übernehmen sind
     */
    suspend fun import(backup: Backup, mode: ImportMode, availableAttachmentFiles: Set<String>): ImportResult
}
