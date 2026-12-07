package com.example.macronomocon.domain.model

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Basis path testing for PantryItem validation (SRS 3.1.8 Manual pantry entry).
 *
 * Flow graph nodes (line numbers in PantryItem.kt init; line 23 holds two conditions):
 *   21   pantryItemId not blank
 *   22   unit not blank
 *   23a  quantity is finite
 *   23b  quantity >= 0
 *   24   end of init (item created)
 *   X    IllegalArgumentException thrown
 * Cyclomatic complexity V(G) = 4 decision nodes + 1 = 5
 *
 * Independent paths:
 *   P1: 21 -> X
 *   P2: 21 -> 22 -> X
 *   P3: 21 -> 22 -> 23a -> X
 *   P4: 21 -> 22 -> 23a -> 23b -> X
 *   P5: 21 -> 22 -> 23a -> 23b -> 24
 */
class PantryItemTest {
    private val rice = Ingredient("rice", "Rice")
    private val expires = LocalDate.of(2026, 12, 31)

    @Test(expected = IllegalArgumentException::class)
    fun p1_blankId() {
        PantryItem(rice, 100.0, "g", expires, pantryItemId = " ")
    }

    @Test(expected = IllegalArgumentException::class)
    fun p2_blankUnit() {
        PantryItem(rice, 100.0, " ", expires)
    }

    @Test(expected = IllegalArgumentException::class)
    fun p3_nonFiniteQuantity() {
        PantryItem(rice, Double.NaN, "g", expires)
    }

    @Test(expected = IllegalArgumentException::class)
    fun p4_negativeQuantity() {
        PantryItem(rice, -1.0, "g", expires)
    }

    @Test
    fun p5_validItem() {
        val item = PantryItem(rice, 100.0, "g", expires, pantryItemId = "item-1")
        assertEquals(100.0, item.quantity, 0.0)
        assertEquals("g", item.unit)
        assertEquals("item-1", item.pantryItemId)
    }
}
