package app.restvolt.camperlog.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LoadTemplatesTest {

    @Test
    fun keysAreUniqueSnakeCase() {
        val keys = LOAD_TEMPLATES.map { it.key }
        assertEquals(keys.size, keys.toSet().size)
        assertTrue(keys.all { Regex("[a-z][a-z0-9_]*").matches(it) })
    }

    @Test
    fun massesArePositiveAndWithinTheItemLimit() {
        assertTrue(LOAD_TEMPLATES.all { it.massGrams > 0 })
        assertTrue(LOAD_TEMPLATES.all { it.massGrams <= MAX_LOAD_ITEM_MASS_KG * 1000L })
    }

    @Test
    fun everyCategoryExceptOtherHasEntries() {
        LoadCategory.entries.filter { it != LoadCategory.OTHER }.forEach { category ->
            assertTrue("keine Vorlage für $category", LOAD_TEMPLATES.any { it.category == category })
        }
        assertFalse(LOAD_TEMPLATES.any { it.category == LoadCategory.OTHER })
    }

    @Test
    fun entriesAreGroupedByCategoryInEnumOrder() {
        val categories = LOAD_TEMPLATES.map { it.category }
        assertEquals(categories.sortedBy { it.ordinal }, categories)
    }

    @Test
    fun toItemBuildsAnUnpositionedSinglePieceWithTheCategoryDefault() {
        val grill = LOAD_TEMPLATES.single { it.key == "grill" }
        val awning = LOAD_TEMPLATES.single { it.key == "awning" }

        val grillItem = grill.toItem(vehicleId = 7, name = "Grill")
        val awningItem = awning.toItem(vehicleId = 7, name = "Markise")

        assertEquals(0L, grillItem.id)
        assertEquals(7L, grillItem.vehicleId)
        assertEquals("Grill", grillItem.name)
        assertEquals(LoadCategory.EQUIPMENT, grillItem.category)
        assertEquals(10_000L, grillItem.massGrams)
        assertEquals(1, grillItem.quantity)
        assertNull(grillItem.positionCm)
        assertFalse(grillItem.inWeighing)
        assertTrue(awningItem.inWeighing)
        assertEquals(30_000L, awningItem.massGrams)
    }
}
