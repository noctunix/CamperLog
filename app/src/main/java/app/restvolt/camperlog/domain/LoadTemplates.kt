package app.restvolt.camperlog.domain

import java.time.Instant

/**
 * Vorlage für einen typischen Beladungsgegenstand. [key] ist ein stabiler Schlüssel (englisch,
 * snake_case), über den die Oberfläche den Namen aus den String-Ressourcen holt; [massGrams] ist die
 * typische Masse eines Stücks.
 */
data class LoadTemplate(val key: String, val category: LoadCategory, val massGrams: Long)

/** Erzeugt aus der Vorlage einen neuen Gegenstand [name] für [vehicleId], ohne Position und mit der Vorgabe für [LoadItem.inWeighing]. */
fun LoadTemplate.toItem(vehicleId: Long, name: String): LoadItem = LoadItem(
    vehicleId = vehicleId,
    name = name,
    category = category,
    massGrams = massGrams,
    quantity = 1,
    positionCm = null,
    inWeighing = defaultInWeighing(category),
    createdAt = Instant.EPOCH,
    updatedAt = Instant.EPOCH,
)

/** Typische Beladungsgegenstände in Anzeigereihenfolge, nach [LoadCategory] gruppiert. */
val LOAD_TEMPLATES: List<LoadTemplate> = listOf(
    LoadTemplate("awning", LoadCategory.FIXTURE, 30_000),
    LoadTemplate("bike_rack", LoadCategory.FIXTURE, 15_000),
    LoadTemplate("tow_bar", LoadCategory.FIXTURE, 35_000),
    LoadTemplate("solar_panels", LoadCategory.FIXTURE, 18_000),
    LoadTemplate("lithium_battery", LoadCategory.FIXTURE, 12_000),
    LoadTemplate("agm_battery", LoadCategory.FIXTURE, 28_000),
    LoadTemplate("satellite_dish", LoadCategory.FIXTURE, 15_000),
    LoadTemplate("roof_air_conditioner", LoadCategory.FIXTURE, 32_000),
    LoadTemplate("inverter", LoadCategory.FIXTURE, 7_000),
    LoadTemplate("bike", LoadCategory.EQUIPMENT, 14_000),
    LoadTemplate("e_bike", LoadCategory.EQUIPMENT, 25_000),
    LoadTemplate("camping_table", LoadCategory.EQUIPMENT, 6_000),
    LoadTemplate("camping_chair", LoadCategory.EQUIPMENT, 4_000),
    LoadTemplate("grill", LoadCategory.EQUIPMENT, 10_000),
    LoadTemplate("levelling_ramps", LoadCategory.EQUIPMENT, 3_000),
    LoadTemplate("cable_reel", LoadCategory.EQUIPMENT, 6_000),
    LoadTemplate("water_hose", LoadCategory.EQUIPMENT, 3_000),
    LoadTemplate("tools", LoadCategory.EQUIPMENT, 10_000),
    LoadTemplate("awning_tent", LoadCategory.EQUIPMENT, 12_000),
    LoadTemplate("snow_chains", LoadCategory.EQUIPMENT, 10_000),
    LoadTemplate("sand_ladders", LoadCategory.EQUIPMENT, 8_000),
    LoadTemplate("gas_bottle_steel_11", LoadCategory.SUPPLIES, 25_000),
    LoadTemplate("gas_bottle_steel_5", LoadCategory.SUPPLIES, 13_000),
    LoadTemplate("gas_bottle_alu_11", LoadCategory.SUPPLIES, 17_000),
    LoadTemplate("food", LoadCategory.SUPPLIES, 15_000),
    LoadTemplate("water_crate", LoadCategory.SUPPLIES, 10_000),
    LoadTemplate("beer_crate", LoadCategory.SUPPLIES, 17_000),
    LoadTemplate("kitchen", LoadCategory.SUPPLIES, 10_000),
    LoadTemplate("clothing", LoadCategory.SUPPLIES, 7_000),
    LoadTemplate("bedding", LoadCategory.SUPPLIES, 4_000),
    LoadTemplate("bathroom", LoadCategory.SUPPLIES, 3_000),
    LoadTemplate("adult", LoadCategory.PERSON, 75_000),
    LoadTemplate("child", LoadCategory.PERSON, 30_000),
    LoadTemplate("toddler", LoadCategory.PERSON, 15_000),
    LoadTemplate("dog_large", LoadCategory.PERSON, 30_000),
    LoadTemplate("dog_medium", LoadCategory.PERSON, 15_000),
    LoadTemplate("dog_small", LoadCategory.PERSON, 7_000),
    LoadTemplate("cat", LoadCategory.PERSON, 4_000),
)
