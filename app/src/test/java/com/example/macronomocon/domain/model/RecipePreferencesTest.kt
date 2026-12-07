package com.example.macronomocon.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class RecipePreferencesTest {
    @Test
    fun mapsDietsAndIntolerancesSeparatelyAndCanonicalizesAliases() {
        val filters = RecipePreferences.from(
            UserPreferences(
                dietaryRestrictions = listOf(
                    "Vegan",
                    "gluten-free",
                    "Dairy-free",
                    "peanut",
                    "vegan"
                ),
                preferredCuisines = listOf("Italian", " mexican ", "ITALIAN")
            )
        )
        assertEquals("gluten free,vegan", filters.diet)
        assertEquals("dairy,peanut", filters.intolerances)
        assertEquals("italian,mexican", filters.cuisine)
    }

    @Test
    fun cookingMethodsAreCanonicalizedButNeverBecomeFilters() {
        val filters = RecipePreferences.from(
            UserPreferences(
                cookingMethods = listOf("Grill", "stir-fry", "baking", "grilling"),
                notificationsEnabled = false
            )
        )
        assertEquals(RecipePreferences(cookingMethods = "baking,grilling,stir frying"), filters)
    }

    @Test
    fun unrecognizedSavedCookingMethodsDoNotBreakSearchButFailValidation() {
        val legacy = UserPreferences(cookingMethods = listOf("campfire", "steam"))
        assertEquals("steaming", RecipePreferences.from(legacy).cookingMethods)
        assertThrows(IllegalArgumentException::class.java) {
            RecipePreferences.validate(legacy)
        }
        assertEquals(
            "steaming",
            RecipePreferences.validate(legacy.copy(cookingMethods = listOf("steam")))
                .cookingMethods
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun unsupportedRestrictionCannotSilentlyProduceUnrestrictedResults() {
        RecipePreferences.from(UserPreferences(dietaryRestrictions = listOf("unrecognized")))
    }

    @Test(expected = IllegalArgumentException::class)
    fun unsupportedCuisineIsRejected() {
        RecipePreferences.from(UserPreferences(preferredCuisines = listOf("unrecognized")))
    }
}
