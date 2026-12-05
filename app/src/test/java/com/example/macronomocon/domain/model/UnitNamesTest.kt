package com.example.macronomocon.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UnitNamesTest {
    @Test
    fun pluralizesUnitsWhenQuantityIsGreaterThanOne() {
        assertEquals("cups", UnitNames.forQuantity("cup", 2.0))
        assertEquals("pieces", UnitNames.forQuantity("piece", 1.5))
        assertEquals("boxes", UnitNames.forQuantity("box", 3.0))
        assertEquals("pinches", UnitNames.forQuantity("pinch", 2.0))
        assertEquals("CANS", UnitNames.forQuantity("CAN", 2.0))
    }

    @Test
    fun keepsUnitWhenQuantityIsOneOrLess() {
        assertEquals("cup", UnitNames.forQuantity("cup", 1.0))
        assertEquals("cup", UnitNames.forQuantity("cup", 0.5))
    }

    @Test
    fun leavesPluralsAndAbbreviationsUnchanged() {
        assertEquals("cups", UnitNames.forQuantity("cups", 2.0))
        assertEquals("g", UnitNames.forQuantity("g", 250.0))
        assertEquals("Tbsp", UnitNames.forQuantity("Tbsp", 2.0))
        assertEquals("fl oz", UnitNames.forQuantity("fl oz", 8.0))
    }

    @Test
    fun matchesSingularAndPluralSpellings() {
        assertTrue(UnitNames.sameUnit("cups", "Cup"))
        assertTrue(UnitNames.sameUnit("pieces", "piece"))
        assertTrue(UnitNames.sameUnit("boxes", "box"))
        assertTrue(UnitNames.sameUnit("Tbsps", "tbsp"))
        assertTrue(UnitNames.sameUnit("glass", "glasses"))
        assertFalse(UnitNames.sameUnit("cup", "g"))
    }

    @Test
    fun liquidVolumesConvertToOuncesWithOneDecimal() {
        assertEquals(8.1, UnitNames.toOunces(240.0, "ml")!!, 0.0)
        assertEquals(33.8, UnitNames.toOunces(1.0, "l")!!, 0.0)
        assertEquals(16.9, UnitNames.toOunces(0.5, "Liters")!!, 0.0)
        assertEquals(4.0, UnitNames.toOunces(4.0, "fl oz")!!, 0.0)
        assertEquals(0.1, UnitNames.toOunces(1.0, "ml")!!, 0.0)
        assertEquals(2.0, UnitNames.toOunces(56.699, "g", liquid = true)!!, 0.0)
        assertNull(UnitNames.toOunces(250.0, "g"))
        assertNull(UnitNames.toOunces(1.0, "cup"))
    }

    @Test
    fun gramAmountsRoundToOneDecimal() {
        assertEquals(56.7, UnitNames.roundGrams(56.699, "g"), 0.0)
        assertEquals(113.4, UnitNames.roundGrams(113.398, "grams"), 0.0)
        assertEquals(0.1, UnitNames.roundGrams(0.02, "g"), 0.0)
        assertEquals(1.25, UnitNames.roundGrams(1.25, "cup"), 0.0)
        assertTrue(UnitNames.usesOneDecimal("g"))
        assertTrue(UnitNames.usesOneDecimal("oz"))
        assertFalse(UnitNames.usesOneDecimal("kg"))
    }
}
