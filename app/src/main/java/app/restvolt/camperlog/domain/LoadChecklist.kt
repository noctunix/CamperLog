package app.restvolt.camperlog.domain

import java.time.Instant

/**
 * Die im Profil aktiven Gegenstände in Planer-Reihenfolge: nach Kategorie, dann nach Name.
 *
 * @param profileId das Profil, dessen Zustand gilt
 * @return die aktiven Gegenstände; leer, wenn keiner aktiv ist
 */
fun LoadPlan.activeItemsOf(profileId: Long): List<LoadItem> =
    items.filter { isItemActive(it, profileId) }.sortedWith(compareBy<LoadItem> { it.category }.thenBy { it.name })

/**
 * Macht aus den im Profil [profileId] aktiven Gegenständen eine Checkliste zum Abhaken beim Packen;
 * Tanks sind nicht enthalten.
 *
 * @param plan Beladungsplan des Fahrzeugs
 * @param profileId Profil, dessen aktive Gegenstände übernommen werden
 * @param vehicleId Fahrzeug der Checkliste
 * @param tourId Tour der Checkliste oder `null` ohne Tourbezug
 * @param title Titel der Checkliste, üblicherweise der Profilname
 * @param formatCounted Text eines Gegenstands mit einer Stückzahl größer als 1, aus Stückzahl und Name
 * @return die noch nicht gespeicherte Checkliste; ohne aktive Gegenstände hat sie keine Punkte
 */
fun profileChecklist(
    plan: LoadPlan,
    profileId: Long,
    vehicleId: Long,
    tourId: Long?,
    title: String,
    formatCounted: (quantity: Int, name: String) -> String,
): Checklist = Checklist(
    vehicleId = vehicleId,
    tourId = tourId,
    title = title,
    items = plan.activeItemsOf(profileId).map { item ->
        ChecklistItem(text = if (item.quantity > 1) formatCounted(item.quantity, item.name) else item.name)
    },
    createdAt = Instant.EPOCH,
    updatedAt = Instant.EPOCH,
)
