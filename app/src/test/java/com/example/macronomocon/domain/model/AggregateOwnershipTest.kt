package com.example.macronomocon.domain.model

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class AggregateOwnershipTest {
    private val today = LocalDate.of(2026, 11, 29)
    private val rice = Ingredient("rice", "Rice")
    private val requirement = RecipeIngredient(rice, 100.0, "g")
    private val recipe = Recipe(
        "bowl", "Rice bowl", listOf("Cook"), 5, 10, Difficulty.EASY,
        MealType.DINNER, "", emptyList(), listOf(requirement)
    )

    @Test
    fun usersHaveIndependentPantries() {
        val first = User("first", "", "")
        val second = User("second", "", "")
        first.addPantryItem(PantryItem(rice, 150.0, "g", today, "lot"))
        first.recordMeal(recipe, today)
        assertTrue(second.pantry.items.isEmpty())
        assertEquals(50.0, first.pantry.items.single().quantity, 0.0)
    }

    @Test
    fun failedMealLeavesUserInventoryUnchanged() {
        val user = User("cook", "", "")
        user.addPantryItem(PantryItem(rice, 50.0, "g", today, "lot"))
        assertThrows(IllegalArgumentException::class.java) { user.recordMeal(recipe, today) }
        assertEquals(50.0, user.pantry.items.single().quantity, 0.0)
    }

    @Test
    fun removingExpiredItemsPreservesStockExpiringToday() {
        val user = User("cook", "", "")
        user.addPantryItem(PantryItem(rice, 50.0, "g", today.minusDays(1), "old"))
        user.addPantryItem(PantryItem(rice, 50.0, "g", today, "today"))
        user.removeExpiredPantryItems(today)
        assertEquals(listOf("today"), user.pantry.items.map { it.pantryItemId })
    }

    @Test
    fun removingSelectedItemsLeavesOtherLotsUnchanged() {
        val user = User("cook", "", "")
        user.addPantryItem(PantryItem(rice, 50.0, "g", today, "one"))
        user.addPantryItem(PantryItem(rice, 80.0, "g", today, "two"))
        user.removePantryItems(setOf("one"))
        assertEquals("two", user.pantry.items.single().pantryItemId)
        assertEquals(80.0, user.pantry.items.single().quantity, 0.0)
    }

    @Test
    fun recipeEditsTargetOneOfRepeatedIngredientsAndPreserveOriginal() {
        val repeated = recipe.addIngredient(requirement.copy(quantity = 20.0))
        val edited = repeated.updateIngredient(1, requirement.copy(quantity = 30.0))
        assertEquals(listOf(100.0, 30.0), edited.requirements.map { it.quantity })
        assertEquals(listOf(100.0, 20.0), repeated.requirements.map { it.quantity })
        assertEquals(listOf(30.0), edited.removeIngredient(0).requirements.map { it.quantity })
        assertEquals(1, recipe.requirements.size)
    }

    @Test
    fun unknownRecipeIngredientCannotBeSilentlyEdited() {
        assertThrows(IllegalArgumentException::class.java) {
            recipe.updateIngredient(1, requirement)
        }
        assertThrows(IllegalArgumentException::class.java) { recipe.removeIngredient(-1) }
    }
}
