package com.example.macronomocon.domain.factory

import com.example.macronomocon.domain.model.Ingredient
import com.example.macronomocon.domain.model.PantryItem
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

/**
 * Basis path testing for PantryItemFactory.create (SRS 3.1.8 Manual pantry entry), the
 * validation behind the manual-entry form (quantity, unit and days until expiry).
 *
 * Flow graph nodes (line numbers in PantryItemFactory.kt; a, b, c mark separate conditions
 * on one line):
 *   24   trim quantity and days
 *   26   quantity longer than 24 characters
 *   27   quantity is not a decimal number
 *   28   days longer than 24 characters
 *   29   days is not a whole number
 *   31   return null (format rejected)
 *   33a  quantity does not parse          33b  quantity is not finite   33c  quantity <= 0
 *        (any of these sets amount = null)
 *   34a  days does not fit in an Int      34b  days outside 0..365
 *        (either sets days = null)
 *   35   trim unit
 *   36   amount is null
 *   37   days is null
 *   38   unit is empty
 *   39   unit longer than 30 characters
 *   40   unit contains a control character
 *   41   ingredient name longer than 200 characters
 *   43   return null (value rejected)
 *   45   return the new PantryItem
 *
 * Cyclomatic complexity V(G) = 15 decision nodes + 1 = 16
 *
 * Independent paths ("T" = condition true, unlisted conditions take the valid branch):
 *   P1:  24 -> 26 -> 27 -> 28 -> 29 -> 33 -> 34 -> 35 -> 36 ... 41 -> 45   valid input
 *   P2:  24 -> 26T -> 31                                quantity too long
 *   P3:  24 -> 26 -> 27T -> 31                          quantity not a number
 *   P4:  24 -> 26 -> 27 -> 28T -> 31                    days too long
 *   P5:  24 -> 26 -> 27 -> 28 -> 29T -> 31              days not a whole number
 *   P6:  ... -> 33aT -> 34 -> 35 -> 36T -> 43           INFEASIBLE: a quantity that passed 27
 *                                                       always parses
 *   P7:  ... -> 33bT -> 34 -> 35 -> 36T -> 43           INFEASIBLE: 24 digits or fewer is
 *                                                       always finite
 *   P8:  ... -> 33cT -> 34 -> 35 -> 36T -> 43           quantity is zero
 *   P9:  ... -> 33 -> 34aT -> 35 -> 36 -> 37T -> 43     days overflow an Int
 *   P10: ... -> 33 -> 34bT -> 35 -> 36 -> 37T -> 43     days past the 365-day maximum
 *   P11: ... -> 36 -> 37 -> 38T -> 43                   unit is blank
 *   P12: ... -> 36 -> 37 -> 38 -> 39T -> 43             unit too long
 *   P13: ... -> 36 -> 37 -> 38 -> 39 -> 40T -> 43       unit contains a control character
 *   P14: ... -> 36 -> 37 -> 38 -> 39 -> 40 -> 41T -> 43 ingredient name too long
 *   P15: ... -> 33 (amount set) -> 36T -> 43            INFEASIBLE: amount is null only when
 *                                                       33a, 33b or 33c rejects it
 *   P16: ... -> 34 (days set) -> 36 -> 37T -> 43        INFEASIBLE: days is null only when
 *                                                       34a or 34b rejects it
 *
 * P6, P7, P15 and P16 exist in the flow graph but no input can follow them, so the 12
 * feasible paths each have one test below.
 */
class PantryItemFactoryTest {
    private val today = LocalDate.of(2026, 1, 1)
    private val factory = PantryItemFactory { today }
    private val rice = Ingredient("rice", "Rice")

    @Test
    fun p1_validInputCreatesItem() {
        val item = factory.create(rice, "2", "cup", "7")!!
        assertEquals(2.0, item.quantity, 0.0)
        assertEquals("cups", item.unit)
        assertEquals(today.plusDays(7), item.expirationDate)
    }

    @Test
    fun p2_quantityTooLong() = assertNull(factory.create(rice, "1".repeat(25), "g", "7"))

    @Test
    fun p3_quantityNotANumber() = assertNull(factory.create(rice, "1,5", "g", "7"))

    @Test
    fun p4_daysTooLong() = assertNull(factory.create(rice, "1", "g", "1".repeat(25)))

    @Test
    fun p5_daysNotAWholeNumber() = assertNull(factory.create(rice, "1", "g", "1.5"))

    @Test
    fun p8_quantityIsZero() = assertNull(factory.create(rice, "0", "g", "7"))

    @Test
    fun p9_daysOverflowInt() = assertNull(factory.create(rice, "1", "g", "99999999999"))

    @Test
    fun p10_daysPastMaximumShelfLife() = assertNull(
        factory.create(rice, "1", "g", (PantryItemFactory.MAX_SHELF_LIFE_DAYS + 1).toString())
    )

    @Test
    fun p11_unitIsBlank() = assertNull(factory.create(rice, "1", " ", "7"))

    @Test
    fun p12_unitTooLong() = assertNull(
        factory.create(rice, "1", "g".repeat(PantryItemFactory.MAX_UNIT_LENGTH + 1), "7")
    )

    @Test
    fun p13_unitHasControlCharacter() = assertNull(factory.create(rice, "1", "g\ncup", "7"))

    @Test
    fun p14_ingredientNameTooLong() =
        assertNull(factory.create(Ingredient("long", "a".repeat(201)), "1", "g", "7"))

    @Test
    fun rejectsOverlongUnitsControlsAndNonDecimalNumbers() {
        val factory = PantryItemFactory()
        val ingredient = Ingredient("rice", "Rice")
        listOf("NaN", "Infinity", "1e3", "-1", "1,5", "").forEach {
            assertNull(factory.create(ingredient, it, "g", "2"))
        }
        assertNull(factory.create(ingredient, "1", "g".repeat(31), "2"))
        assertNull(factory.create(ingredient, "1", "g\ncup", "2"))
        assertNull(factory.create(ingredient, "1", "g", "1.5"))
        assertNotNull(factory.create(ingredient, " 1.5 ", " g ", " 2 "))
    }

    @Test
    fun validInputIsTrimmedAndDated() {
        val item = factory.create(rice, " 150 ", " g ", "7")!!
        assertEquals(150.0, item.quantity, 0.0)
        assertEquals(PantryItem.UNIT_GRAMS, item.unit)
        assertEquals(today.plusDays(7), item.expirationDate)
    }

    @Test
    fun unitIsPluralizedOnlyWhenQuantityIsGreaterThanOne() {
        assertEquals("cups", factory.create(rice, "2", "cup", "7")!!.unit)
        assertEquals("cups", factory.create(rice, "2", "cups", "7")!!.unit)
        assertEquals("cup", factory.create(rice, "1", "cup", "7")!!.unit)
        assertEquals("g", factory.create(rice, "500", "g", "7")!!.unit)
    }

    @Test
    fun invalidInputIsRejected() {
        assertNull(factory.create(rice, "0", "g", "7"))
        assertNull(factory.create(rice, "NaN", "g", "7"))
        assertNull(factory.create(rice, "1", " ", "7"))
        assertNull(factory.create(rice, "1", "g", "-1"))
        assertNull(
            factory.create(rice, "1", "g", (PantryItemFactory.MAX_SHELF_LIFE_DAYS + 1).toString())
        )
        assertNotNull(
            factory.create(rice, "1", "g", PantryItemFactory.MAX_SHELF_LIFE_DAYS.toString())
        )
    }
}
