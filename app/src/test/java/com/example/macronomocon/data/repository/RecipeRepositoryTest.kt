package com.example.macronomocon.data.repository

import com.example.macronomocon.data.api.RecipeApiClient
import com.example.macronomocon.domain.model.Difficulty
import com.example.macronomocon.domain.model.Ingredient
import com.example.macronomocon.domain.model.MealType
import com.example.macronomocon.domain.model.Pantry
import com.example.macronomocon.domain.model.PantryItem
import com.example.macronomocon.domain.model.Recipe
import com.example.macronomocon.domain.model.RecipeIngredient
import com.example.macronomocon.domain.model.User
import com.example.macronomocon.domain.model.UserPreferences
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class RecipeRepositoryTest {
    private val rice = Ingredient("rice", "Rice")
    private val allowed = Recipe(
        "allowed", "Rice", listOf("Cook"), 5, 10, Difficulty.EASY,
        MealType.DINNER, "", emptyList(),
        listOf(
            RecipeIngredient(rice, 100.0, "g")
        )
    )
    private val blocked = allowed.copy(recipeId = "blocked")
    private var received = emptyList<Ingredient>()
    private var requestCount = 0
    private var results = listOf(allowed, blocked, allowed)
    private var receivedPreferences = UserPreferences()
    private val api = object : RecipeApiClient {
        override suspend fun findByIngredients(
            items: List<Ingredient>,
            preferences: UserPreferences
        ): List<Recipe> {
            requestCount++
            received = items
            receivedPreferences = preferences
            return results
        }
        override suspend fun searchRecipes(
            query: String,
            preferences: UserPreferences
        ): List<Recipe> {
            receivedPreferences = preferences
            return listOf(allowed, blocked)
        }
        override suspend fun getRecipe(recipeId: String): Recipe = allowed
    }
    private val storage = object : RecipeUserDataSource {
        override suspend fun blockedRecipeIds(): Set<String> = setOf(blocked.recipeId)
        override suspend fun setFavorite(recipe: Recipe, value: Boolean) = Unit
        override suspend fun blockRecipe(recipeId: String) = Unit
        override suspend fun saveCustom(recipe: Recipe): Recipe = recipe
        override suspend fun createShareLink(recipeId: String): String =
            "https://example.com/recipes/$recipeId"
    }

    @Test
    fun fullPantryRecommendationsExcludeIncompleteInsufficientExpiredAndWrongUnits() = runTest {
        val today = LocalDate.of(2026, 11, 29)
        val user = User(
            "u",
            "",
            "",
            pantry = Pantry(
                listOf(
                    PantryItem(rice, 150.0, "g", today)
                )
            )
        )
        results = listOf(
            allowed,
            allowed.copy(
                recipeId = "too-much",
                requirements = listOf(RecipeIngredient(rice, 200.0, "g"))
            ),
            allowed.copy(
                recipeId = "cups",
                requirements = listOf(RecipeIngredient(rice, 1.0, "cup"))
            ),
            allowed.copy(recipeId = "partial", requirementsComplete = false),
            blocked
        )
        val repository = RecipeRepository(api, storage)
        assertEquals(listOf(allowed), repository.recommendFromPantry(user, today))
        assertTrue(repository.recommendFromPantry(user, today.plusDays(1)).isEmpty())
    }

    @Test
    fun favoritesArePrioritizedAndUnfavoritingRestoresProviderOrder() = runTest {
        val today = LocalDate.of(2026, 11, 29)
        val favorite = allowed.copy(recipeId = "favorite")
        results = listOf(allowed, favorite)
        val user = User(
            "u",
            "",
            "",
            favoriteRecipeIds = setOf("favorite"),
            pantry = Pantry(
                listOf(
                    PantryItem(rice, 200.0, "g", today)
                )
            )
        )
        val repository = RecipeRepository(api, storage)
        assertEquals(listOf(favorite, allowed), repository.recommendFromPantry(user, today))
        assertEquals(
            results,
            repository.recommendFromPantry(user.copy(favoriteRecipeIds = emptySet()), today)
        )
    }

    @Test
    fun ingredientRecommendationsDeduplicateInputAndExcludeBlockedRecipes() = runTest {
        val repository = RecipeRepository(api, storage)
        assertEquals(listOf(allowed), repository.findByIngredients(listOf(rice, rice)))
        assertEquals(listOf(rice), received)
    }

    @Test
    fun preferencesReachBothRecommendationAndSearchTransports() = runTest {
        val repository = RecipeRepository(api, storage)
        val preferences = UserPreferences(
            dietaryRestrictions = listOf("vegan"),
            preferredCuisines = listOf("italian")
        )
        repository.findByIngredients(listOf(rice), preferences)
        assertEquals(preferences, receivedPreferences)
        receivedPreferences = UserPreferences()
        repository.search("rice", preferences)
        assertEquals(preferences, receivedPreferences)
    }

    @Test
    fun emptyIngredientSelectionDoesNotCallRecipeApi() = runTest {
        val repository = RecipeRepository(api, storage)
        assertTrue(repository.findByIngredients(emptyList()).isEmpty())
        assertEquals(0, requestCount)
    }
}
