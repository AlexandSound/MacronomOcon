package com.example.macronomocon.domain.model

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** "Mark Recipe as Cooked": domain rules for deducting a recipe from the pantry. */
class MealDeductionTest {
    private val today = LocalDate.of(2026, 12, 6)
    private val rice = Ingredient("rice", "Rice")
    private val milk = Ingredient("milk", "Milk")

    private fun item(ingredient: Ingredient, id: String, amount: Double, days: Long, unit: String) =
        PantryItem(ingredient, amount, unit, today.plusDays(days), id)

    private fun recipe(vararg requirements: RecipeIngredient, complete: Boolean = true) = Recipe(
        "recipe", "Rice pudding", listOf("Simmer"), 5, 30, Difficulty.EASY, MealType.DESSERT, "",
        emptyList(), requirements.toList(), requirementsComplete = complete
    )

    @Test
    fun everyDifferentIngredientIsDeducted() {
        val user = User(
            "cook",
            "cook@example.com",
            "Cook",
            pantry = Pantry(
                listOf(item(rice, "rice", 200.0, 3, "g"), item(milk, "milk", 2.0, 3, "cups"))
            )
        )
        user.recordMeal(
            recipe(RecipeIngredient(rice, 50.0, "g"), RecipeIngredient(milk, 1.5, "cup")),
            today
        )
        val left = user.pantry.items.associate { it.pantryItemId to it.quantity }
        assertEquals(mapOf("rice" to 150.0, "milk" to 0.5), left)
    }

    @Test
    fun expiredLotsAreSkippedAndKeptWhileFreshLotsAreUsed() {
        val expired = item(rice, "expired", 100.0, -1, "g")
        val pantry = Pantry(listOf(expired, item(rice, "fresh", 100.0, 4, "g")))
        pantry.deductIngredients(recipe(RecipeIngredient(rice, 60.0, "g")), today)
        assertEquals(expired, pantry.items.single { it.pantryItemId == "expired" })
        assertEquals(40.0, pantry.items.single { it.pantryItemId == "fresh" }.quantity, 0.0)
    }

    @Test
    fun lotExpiringTodayIsStillUsable() {
        val pantry = Pantry(listOf(item(rice, "today", 50.0, 0, "g")))
        val meal = recipe(RecipeIngredient(rice, 50.0, "g"))
        assertTrue(pantry.hasIngredients(meal, today))
        pantry.deductIngredients(meal, today)
        assertTrue(pantry.items.isEmpty())
    }

    @Test
    fun incompleteOrEmptyIngredientListsCannotBeCooked() {
        val stock = listOf(item(rice, "rice", 500.0, 3, "g"))
        for (meal in listOf(
            recipe(RecipeIngredient(rice, 10.0, "g"), complete = false),
            recipe()
        )) {
            val pantry = Pantry(stock)
            assertFalse(pantry.hasIngredients(meal, today))
            assertThrows(IllegalArgumentException::class.java) {
                pantry.deductIngredients(meal, today)
            }
            assertEquals(stock, pantry.items)
        }
    }

    @Test
    fun oneShortIngredientLeavesEveryOtherIngredientUntouched() {
        val stock = listOf(item(rice, "rice", 200.0, 3, "g"), item(milk, "milk", 1.0, 3, "cup"))
        val pantry = Pantry(stock)
        val meal = recipe(RecipeIngredient(rice, 50.0, "g"), RecipeIngredient(milk, 2.0, "cup"))
        assertThrows(IllegalArgumentException::class.java) {
            pantry.deductIngredients(meal, today)
        }
        assertEquals(stock, pantry.items)
    }
}
