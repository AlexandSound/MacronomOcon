package com.example.macronomocon.data.supabase

import com.example.macronomocon.domain.model.Difficulty
import com.example.macronomocon.domain.model.MealType
import com.example.macronomocon.ui.recipe.RecipeFilters
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Test

class RecipeFilterMetadataTest {
    private fun provider(extra: String) = SpoonacularMapper.recipe(
        Json.parseToJsonElement("""{"id":1,"title":"Toast",$extra}""").jsonObject
    )

    @Test
    fun missingProviderMetadataNeverPassesAnActiveCategory() {
        val unknown = provider("\"dishTypes\":[]")
        assertTrue(RecipeFilters().matches(unknown))
        assertFalse(RecipeFilters(mealTypes = setOf(MealType.DINNER)).matches(unknown))
        assertFalse(RecipeFilters(difficulties = setOf(Difficulty.EASY)).matches(unknown))
        assertFalse(RecipeFilters(maxMinutes = 20).matches(unknown))
    }

    @Test
    fun readyTimeAndRecognizedMealTagsSupplyFilterMetadata() {
        val recipe = provider("\"readyInMinutes\":20,\"dishTypes\":[\"main course\"]")
        assertTrue(
            RecipeFilters(setOf(MealType.DINNER), setOf(Difficulty.EASY), 20).matches(recipe)
        )
        val unknownTag = provider("\"readyInMinutes\":20,\"dishTypes\":[\"unknown tag\"]")
        assertFalse(RecipeFilters(mealTypes = setOf(MealType.DINNER)).matches(unknownTag))
        assertTrue(RecipeFilters(maxMinutes = 20).matches(unknownTag))
    }

    @Test
    fun partialTimesAreNotMistakenForTheCompleteDuration() {
        val partial = provider("\"preparationMinutes\":10")
        assertFalse(RecipeFilters(maxMinutes = 20).matches(partial))
        assertFalse(partial.difficultyKnown)
        val complete = provider("\"preparationMinutes\":10,\"cookingMinutes\":0")
        assertTrue(RecipeFilters(maxMinutes = 10).matches(complete))
    }

    @Test
    fun readyTimeSuppliesMissingPreparationTime() {
        val recipe = provider("\"readyInMinutes\":30,\"cookingMinutes\":20")
        assertEquals(30, recipe.totalTime())
        assertFalse(RecipeFilters(maxMinutes = 20).matches(recipe))
        assertTrue(RecipeFilters(maxMinutes = 30).matches(recipe))
    }

    @Test
    fun customRecipeDefaultsDoNotPretendMissingFieldsAreKnown() {
        val recipe = CustomRecipeMapper.recipe(
            Json.parseToJsonElement(
                """{"recipe_id":"custom","title":"Toast","difficulty":"invalid","meal_type":"invalid"}"""
            ).jsonObject
        )
        assertTrue(RecipeFilters().matches(recipe))
        assertFalse(RecipeFilters(setOf(MealType.DINNER), setOf(Difficulty.EASY)).matches(recipe))
        assertFalse(RecipeFilters(maxMinutes = 20).matches(recipe))
    }
}
