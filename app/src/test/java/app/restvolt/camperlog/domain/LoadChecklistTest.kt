package app.restvolt.camperlog.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class LoadChecklistTest {

    private val now = Instant.EPOCH

    private fun item(
        id: Long,
        name: String,
        category: LoadCategory = LoadCategory.EQUIPMENT,
        quantity: Int = 1,
        inWeighing: Boolean = false,
    ) = LoadItem(
        id = id,
        vehicleId = 1,
        name = name,
        category = category,
        massGrams = 1_000,
        quantity = quantity,
        inWeighing = inWeighing,
        createdAt = now,
        updatedAt = now,
    )

    private fun plan(
        items: List<LoadItem>,
        states: List<LoadProfileItemState> = emptyList(),
        tankLevels: List<LoadProfileTankLevel> = emptyList(),
    ) = LoadPlan(
        vehicleId = 1,
        items = items,
        profiles = listOf(LoadProfile(id = 1, vehicleId = 1, name = "Langreise")),
        itemStates = states,
        tankLevels = tankLevels,
        tankSettings = listOf(LoadTankSettings(vehicleId = 1, kind = LoadTankKind.FRESH_WATER, densityGramsPerLitre = 1000)),
    )

    private fun checklist(plan: LoadPlan, profileId: Long = 1, tourId: Long? = null, format: (Int) -> String = Int::toString) =
        profileChecklist(plan, profileId, vehicleId = 1, tourId = tourId, title = "Langreise", formatQuantity = format)

    @Test
    fun profileState_winsOverTheWeighingState() {
        val plan = plan(
            items = listOf(item(1, "Grill", inWeighing = true), item(2, "Tisch", inWeighing = false), item(3, "Markise", inWeighing = true)),
            states = listOf(
                LoadProfileItemState(profileId = 1, itemId = 1, active = false),
                LoadProfileItemState(profileId = 1, itemId = 2, active = true),
                LoadProfileItemState(profileId = 2, itemId = 3, active = false),
            ),
        )

        assertEquals(listOf("Markise", "Tisch"), checklist(plan).items.map(ChecklistItem::text))
    }

    @Test
    fun withoutAProfileRow_theWeighingStateApplies() {
        val plan = plan(items = listOf(item(1, "Grill", inWeighing = true), item(2, "Tisch", inWeighing = false)))

        assertEquals(listOf("Grill"), checklist(plan).items.map(ChecklistItem::text))
    }

    @Test
    fun items_followTheCategoryOrderThenTheName() {
        val plan = plan(
            items = listOf(
                item(1, "Zelt", LoadCategory.OTHER, inWeighing = true),
                item(2, "Wasserkanister", LoadCategory.SUPPLIES, inWeighing = true),
                item(3, "Grill", LoadCategory.EQUIPMENT, inWeighing = true),
                item(4, "Beil", LoadCategory.EQUIPMENT, inWeighing = true),
                item(5, "Markise", LoadCategory.FIXTURE, inWeighing = true),
            ),
        )

        assertEquals(listOf("Markise", "Beil", "Grill", "Wasserkanister", "Zelt"), checklist(plan).items.map(ChecklistItem::text))
    }

    @Test
    fun aQuantityAboveOne_isPrefixedWithTheFormattedCount_otherwiseOnlyTheNameStands() {
        val plan = plan(items = listOf(item(1, "Fahrrad", quantity = 2, inWeighing = true), item(2, "Grill", quantity = 1, inWeighing = true)))

        val texts = checklist(plan) { "<$it>" }.items.map(ChecklistItem::text)

        assertEquals(listOf("<2> × Fahrrad", "Grill"), texts)
    }

    @Test
    fun theQuantity_isFormattedWithTheGivenFormatter() {
        val plan = plan(items = listOf(item(1, "Flasche", quantity = 1_000, inWeighing = true)))

        val text = checklist(plan) { "%,d".format(java.util.Locale.GERMANY, it) }.items.single().text

        assertEquals("1.000 × Flasche", text)
    }

    @Test
    fun tanksAreNotIncluded() {
        val plan = plan(
            items = listOf(item(1, "Grill", inWeighing = true)),
            tankLevels = listOf(LoadProfileTankLevel(profileId = 1, kind = LoadTankKind.FRESH_WATER, levelDl = 500)),
        )

        assertEquals(1, checklist(plan).items.size)
    }

    @Test
    fun aProfileWithoutActiveItems_yieldsAnEmptyChecklist() {
        val plan = plan(items = listOf(item(1, "Grill", inWeighing = false)))

        assertTrue(checklist(plan).items.isEmpty())
        assertTrue(plan.activeItemsOf(1).isEmpty())
    }

    @Test
    fun theChecklist_carriesTitleScopeAndUncheckedItems() {
        val plan = plan(items = listOf(item(1, "Grill", inWeighing = true)))

        val result = checklist(plan, tourId = 7)

        assertEquals("Langreise", result.title)
        assertEquals(1L, result.vehicleId)
        assertEquals(7L, result.tourId)
        assertEquals(0L, result.id)
        assertFalse(result.items.single().checked)
    }
}
