package com.example.macronomocon.domain.factory

import com.example.macronomocon.domain.model.Ingredient
import com.example.macronomocon.domain.model.PantryItem
import com.example.macronomocon.domain.model.UnitNames
import java.time.LocalDate

/** Factory: builds a valid [PantryItem] from raw form input, or returns null when any field is invalid. */
class PantryItemFactory(private val today: () -> LocalDate = LocalDate::now) {
    companion object {
        const val MAX_SHELF_LIFE_DAYS = 365
        const val MAX_UNIT_LENGTH = 30
        const val MAX_NUMBER_LENGTH = 24
        private val decimal = Regex("[0-9]+(?:\\.[0-9]+)?")
        private val wholeNumber = Regex("[0-9]+")
    }

    fun create(
        ingredient: Ingredient,
        quantity: String,
        unit: String,
        daysUntilExpiry: String
    ): PantryItem? {
        val cleanQuantity = quantity.trim()
        val cleanDays = daysUntilExpiry.trim()
        if (cleanQuantity.length > MAX_NUMBER_LENGTH ||
            !decimal.matches(cleanQuantity) ||
            cleanDays.length > MAX_NUMBER_LENGTH ||
            !wholeNumber.matches(cleanDays)
        ) {
            return null
        }
        val amount = cleanQuantity.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 }
        val days = daysUntilExpiry.trim().toIntOrNull()?.takeIf { it in 0..MAX_SHELF_LIFE_DAYS }
        val cleanUnit = unit.trim()
        if (amount == null ||
            days == null ||
            cleanUnit.isEmpty() ||
            cleanUnit.length > MAX_UNIT_LENGTH ||
            cleanUnit.any { it.isISOControl() } ||
            ingredient.name.length > 200
        ) {
            return null
        }
        return PantryItem(
            ingredient,
            amount,
            UnitNames.forQuantity(cleanUnit, amount),
            today().plusDays(days.toLong())
        )
    }
}
