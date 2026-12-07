package com.example.macronomocon.ui.components

import com.example.macronomocon.domain.model.Difficulty
import com.example.macronomocon.domain.model.MealType
import com.example.macronomocon.domain.model.Recipe
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpoonacularAttributionTest {
    private fun recipe(id: String) = Recipe(
        id, "Recipe $id", listOf("Cook"), 5, 10,
        Difficulty.EASY, MealType.DINNER, "", emptyList()
    )

    private val spoonacular = recipe("716429")
    private val custom = recipe("123e4567-e89b-12d3-a456-426614174000")
    private val demo = recipe("harvest-bowl")

    @Test
    fun numericProviderRecipesAreSpoonacularSourced() {
        assertTrue(spoonacular.isSpoonacularSourced())
    }

    @Test
    fun customAndDemoRecipesAreNotSpoonacularSourced() {
        assertFalse(custom.isSpoonacularSourced())
        assertFalse(demo.isSpoonacularSourced())
        assertFalse(recipe("").isSpoonacularSourced())
    }

    @Test
    fun listNeedsAttributionOnlyWhenItShowsSpoonacularData() {
        assertFalse(needsSpoonacularAttribution(emptyList()))
        assertFalse(needsSpoonacularAttribution(listOf(custom, demo)))
        assertTrue(needsSpoonacularAttribution(listOf(custom, spoonacular)))
    }
}
