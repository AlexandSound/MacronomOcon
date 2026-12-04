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

    const val OUNCE = "oz"
    private const val MILLILITERS_PER_OUNCE = 29.5735
    private val MILLILITERS_PER_UNIT = mapOf(
        "ml" to 1.0, "milliliter" to 1.0, "millilitre" to 1.0,
        "cl" to 10.0, "dl" to 100.0,
        "l" to 1000.0, "liter" to 1000.0, "litre" to 1000.0,
        "fl oz" to MILLILITERS_PER_OUNCE, "fl. oz" to MILLILITERS_PER_OUNCE,
        "fluid ounce" to MILLILITERS_PER_OUNCE
    )

    private const val GRAMS_PER_OUNCE = 28.3495
    private val GRAMS_PER_UNIT = mapOf("g" to 1.0, "gram" to 1.0, "kg" to 1000.0)

    fun isGrams(unit: String): Boolean = normalize(unit) in setOf("g", "gram")

    /** Units shown with exactly one decimal place, e.g. "8.0 oz" or "56.7 g". */
    fun usesOneDecimal(unit: String): Boolean = sameUnit(unit, OUNCE) || isGrams(unit)

    /** Rounds gram amounts to one decimal place (at least 0.1); other units are unchanged. */
    fun roundGrams(amount: Double, unit: String): Double =
        if (isGrams(unit)) maxOf(Math.round(amount * 10) / 10.0, 0.1) else amount

    /**
     * Converts a liquid amount to ounces rounded to one decimal place (at least 0.1),
     * or returns null when it is not a liquid. Volumes always convert. Weights convert only
     * when [liquid] is true, because recipe sources sometimes weigh drinks ("2 oz rum" as 56.7 g).
     */
    fun toOunces(amount: Double, unit: String, liquid: Boolean = false): Double? {
        val key = normalize(unit)
        val ounces = MILLILITERS_PER_UNIT[key]?.let { amount * it / MILLILITERS_PER_OUNCE }
            ?: GRAMS_PER_UNIT[key]?.takeIf { liquid }?.let { amount * it / GRAMS_PER_OUNCE }
            ?: return null
        return maxOf(Math.round(ounces * 10) / 10.0, 0.1)
    }
}
