package com.example.macronomocon.ui.recipe

import com.example.macronomocon.domain.model.Difficulty
import com.example.macronomocon.domain.model.Ingredient
import com.example.macronomocon.domain.model.MealType
import com.example.macronomocon.domain.model.Recipe
import com.example.macronomocon.domain.model.RecipeIngredient
import org.junit.Assert.*
import org.junit.Test

class CustomRecipeDraftTest {
    private val valid = CustomRecipeDraft(
        title = "  Lemon rice ",
        mealType = MealType.LUNCH,
        difficulty = Difficulty.MEDIUM,
        prepMinutes = "5",
        cookMinutes = "20",
        servings = "2",
        cuisine = " Indian ",
        imageUrl = " https://example.com/rice.jpg ",
        ingredients = listOf(
            IngredientDraft("Rice", "200", "g"),
            IngredientDraft(),
            IngredientDraft("lemon", "1,5", "piece")
        ),
        steps = listOf(" Rinse the rice ", "", "Simmer with lemon"),
        tools = "Pot, knife, , pot"
    )

    @Test
    fun validDraftBuildsTrimmedRecipeAndIgnoresBlankRows() {
        assertTrue(valid.validate().isEmpty)
        val recipe = valid.toRecipe("")
        assertEquals("Lemon rice", recipe.name)
        assertEquals(listOf("Rinse the rice", "Simmer with lemon"), recipe.instructions)
        assertEquals(25, recipe.totalTime())
        assertEquals(MealType.LUNCH, recipe.mealType)
        assertEquals(Difficulty.MEDIUM, recipe.difficulty)
        assertEquals("Indian", recipe.cuisine)
        assertEquals(2, recipe.servings)
        assertEquals("https://example.com/rice.jpg", recipe.imageUrl)
        assertEquals(listOf("Pot", "knife"), recipe.toolsNeeded)
        assertEquals(listOf(200.0, 1.5), recipe.requirements.map { it.quantity })
        assertEquals(listOf("g", "piece"), recipe.requirements.map { it.unit })
        assertTrue(recipe.hasRequiredInfo(new = true))
    }

    @Test
    fun blankOptionalFieldsAndTimesUseDefaults() {
        val recipe = valid.copy(prepMinutes = "", cookMinutes = " ", servings = "", imageUrl = "")
            .toRecipe("")
        assertEquals(0, recipe.totalTime())
        assertNull(recipe.servings)
        assertNull(recipe.imageUrl)
    }

    @Test
    fun emptyFormReportsTitleIngredientsAndSteps() {
        val errors = CustomRecipeDraft().validate()
        assertEquals(
            setOf(DraftField.TITLE, DraftField.INGREDIENTS, DraftField.STEPS),
            errors.fields
        )
        assertTrue(errors.ingredientRows.isEmpty())
        assertTrue(
            runCatching { CustomRecipeDraft().toRecipe("") }.exceptionOrNull()
                is IllegalArgumentException
        )
    }

    @Test
    fun outOfRangeNumbersAndBadLinksAreRejected() {
        val errors = valid.copy(
            title = "x".repeat(CustomRecipeDraft.MAX_TITLE + 1),
            prepMinutes = "-1",
            cookMinutes = "10081",
            servings = "0",
            cuisine = "c".repeat(CustomRecipeDraft.MAX_CUISINE + 1),
            imageUrl = "http://example.com/a.jpg"
        ).validate()
        assertEquals(
            setOf(
                DraftField.TITLE,
                DraftField.PREP_TIME,
                DraftField.COOK_TIME,
                DraftField.SERVINGS,
                DraftField.CUISINE,
                DraftField.IMAGE_URL
            ),
            errors.fields
        )
        for (link in listOf("not a url", "https://", "ftp://example.com/a.jpg")) {
            assertTrue(DraftField.IMAGE_URL in valid.copy(imageUrl = link).validate().fields)
        }
        assertTrue(DraftField.PREP_TIME in valid.copy(prepMinutes = "1.5").validate().fields)
        assertTrue(DraftField.SERVINGS in valid.copy(servings = "101").validate().fields)
    }

    @Test
    fun partlyFilledIngredientRowsAreReportedByIndex() {
        val draft = valid.copy(
            ingredients = listOf(
                IngredientDraft("Rice", "200", "g"),
                IngredientDraft("Salt", "", "g"),
                IngredientDraft("Water", "0", "ml"),
                IngredientDraft("Oil", "NaN", "ml"),
                IngredientDraft("", "1", "cup"),
                IngredientDraft("Milk", "1", "u".repeat(CustomRecipeDraft.MAX_UNIT + 1))
            )
        )
        val errors = draft.validate()
        assertEquals(setOf(1, 2, 3, 4, 5), errors.ingredientRows)
        assertFalse(DraftField.INGREDIENTS in errors.fields)
        assertFalse(errors.isEmpty)
    }

    @Test
    fun overlongStepIsReportedByIndex() {
        val errors = valid.copy(
            steps = listOf("Cook", "s".repeat(CustomRecipeDraft.MAX_STEP + 1))
        ).validate()
        assertEquals(setOf(1), errors.stepRows)
    }

    @Test
    fun ingredientIdsReuseExistingThenPantryThenStableCustomIds() {
        val rice = Ingredient("20444", "rice", category = "Grains")
        val existing = Recipe(
            "3f2b8c1e-6a4d-4e0f-9b7a-2c5d8e1f0a3b", "Old", listOf("Cook"), 0, 0,
            Difficulty.EASY, MealType.DINNER, "", emptyList(),
            listOf(RecipeIngredient(Ingredient("9150", "Lemon"), 1.0, "piece"))
        )
        val recipe = valid.copy(
            ingredients = valid.ingredients + IngredientDraft("Fresh Basil", "3", "leaf")
        ).toRecipe(existing.recipeId, listOf(rice), existing)
        assertEquals(
            listOf("20444", "9150", "custom:fresh basil"),
            recipe.requirements.map { it.ingredient.ingredientId }
        )
        assertEquals("Grains", recipe.requirements.first().ingredient.category)
        assertEquals("Rice", recipe.requirements.first().ingredient.name)
        assertEquals(existing.recipeId, recipe.recipeId)
    }

    @Test
    fun draftFromRecipeRoundTrips() {
        val original = valid.toRecipe("3f2b8c1e-6a4d-4e0f-9b7a-2c5d8e1f0a3b")
        val draft = CustomRecipeDraft.from(original)
        assertEquals("200", draft.ingredients.first().amount)
        assertEquals("1.5", draft.ingredients.last().amount)
        assertEquals("Pot, knife", draft.tools)
        assertEquals(original, draft.toRecipe(original.recipeId, existing = original))
    }

    @Test
    fun rowEditsKeepAtLeastOneRow() {
        val draft = CustomRecipeDraft()
            .updateIngredient(0, IngredientDraft("Rice", "1", "cup"))
            .addIngredient()
            .updateStep(0, "Cook")
            .addStep()
        assertEquals(2, draft.ingredients.size)
        assertEquals(listOf("Cook", ""), draft.steps)
        val cleared = draft.removeIngredient(1).removeIngredient(0).removeStep(1).removeStep(0)
        assertEquals(listOf(IngredientDraft()), cleared.ingredients)
        assertEquals(listOf(""), cleared.steps)
    }
}
