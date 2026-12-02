package com.example.macronomocon.domain.model

import java.util.Locale

/** Spelling rules for measurement units: plural display names and plural-insensitive matching. */
object UnitNames {
    /** Abbreviations read the same for any amount ("2 g", not "2 gs"). */
    private val INVARIANT = setOf(
        "g", "kg", "mg", "ml", "l", "oz", "fl oz", "lb", "tsp", "tbsp", "qt", "pt", "gal"
    )
    private val ES_ENDINGS = listOf("s", "x", "z", "ch", "sh")

    /** Adds a plural ending when [quantity] is greater than one and [unit] is not already plural. */
    fun forQuantity(unit: String, quantity: Double): String {
        val trimmed = unit.trim()
        val lower = trimmed.lowercase(Locale.ROOT)
        if (quantity <= 1 ||
            lower in INVARIANT ||
            lower.endsWith("s") ||
            !lower.last().isLetter()
        ) {
            return trimmed
        }
        val ending = if (ES_ENDINGS.any { lower.endsWith(it) }) "es" else "s"
        val allCaps = trimmed.any { it.isLetter() } && trimmed == trimmed.uppercase(Locale.ROOT)
        return trimmed + if (allCaps) ending.uppercase(Locale.ROOT) else ending
    }

    /** Lowercase singular form so "Cups", "cup" and "cups" are treated as the same unit. */
    fun normalize(unit: String): String {
        val lower = unit.trim().lowercase(Locale.ROOT)
        return when {
            lower.length > 3 &&
                lower.endsWith("es") &&
                ES_ENDINGS.any { lower.dropLast(2).endsWith(it) } -> lower.dropLast(2)
            lower.length > 1 && lower.endsWith("s") && !lower.endsWith("ss") -> lower.dropLast(1)
            else -> lower
        }
    }

    fun sameUnit(a: String, b: String): Boolean = normalize(a) == normalize(b)
}
