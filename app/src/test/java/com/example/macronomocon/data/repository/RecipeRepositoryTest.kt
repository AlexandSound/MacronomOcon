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
    private val custom = allowed.copy(recipeId = "3f2b8c1e-6a4d-4e0f-9b7a-2c5d8e1f0a3b")
    private var received = emptyList<Ingredient>()
    private var requestCount = 0
    private var results = listOf(allowed, blocked, allowed)
    private var searchResults = listOf(allowed, blocked)
    private var receivedPreferences = UserPreferences()
    private val apiRequested = mutableListOf<String>()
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
            return searchResults
        }
        override suspend fun getRecipe(recipeId: String): Recipe {
            apiRequested += recipeId
            return allowed
        }
    }
    private var inserted: Recipe? = null
    private var updated: Recipe? = null
    private val deleted = mutableListOf<String>()
    private val storage = object : RecipeUserDataSource {
        override suspend fun blockedRecipeIds(): Set<String> = setOf(blocked.recipeId)
        override suspend fun setFavorite(recipe: Recipe, value: Boolean) = Unit
        override suspend fun blockRecipe(recipe: Recipe) = Unit
        override suspend fun blockedRecipes() =
            emptyList<com.example.macronomocon.domain.model.BlockedRecipe>()
        override suspend fun unblockRecipe(recipeId: String) = Unit
        override suspend fun saveCustom(recipe: Recipe): Recipe {
            inserted = recipe
            return recipe.copy(recipeId = custom.recipeId)
        }
        override suspend fun customRecipes(): List<Recipe> = listOf(custom)
        override suspend fun findCustom(recipeId: String): Recipe =
            custom.takeIf { it.recipeId == recipeId } ?: throw NoSuchElementException()
        override suspend fun updateCustom(recipe: Recipe): Recipe = recipe.also { updated = it }
        override suspend fun deleteCustom(recipeId: String) {
            deleted += recipeId
        }
        override suspend fun createShareLink(recipeId: String): String =
            "https://example.com/recipes/$recipeId"
    }
    private val repository = RecipeRepository(api, storage)

    @Test
    fun makeableRecipesComeFirstAndPartialMatchesFollowInProviderOrder() = runTest {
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
            allowed.copy(recipeId = "no-steps", instructions = emptyList()),
            allowed.copy(recipeId = "no-ingredients", requirements = emptyList()),
            blocked
        )
        val repository = RecipeRepository(api, storage)
        // Only "allowed" can be made entirely; the rest share one ingredient and keep their order.
        // Recipes missing steps or ingredients are never recommended.
        assertEquals(
            listOf("allowed", "too-much", "cups", "partial"),
            repository.recommendFromPantry(user, today).map { it.recipeId }
        )
        // Expired stock is not offered as an ingredient, so nothing is requested.
        assertTrue(repository.recommendFromPantry(user, today.plusDays(1)).isEmpty())
    }

    @Test
    fun partialMatchesAreRankedByIngredientsOnHand() = runTest {
        val today = LocalDate.of(2026, 11, 29)
        val beans = Ingredient("beans", "Beans")
        val salt = Ingredient("salt", "Salt")
        val user = User(
            "u",
            "",
            "",
            pantry = Pantry(
                listOf(
                    PantryItem(rice, 150.0, "g", today),
                    PantryItem(beans, 1.0, "piece", today)
                )
            )
        )
        val oneOnHand = allowed.copy(
            recipeId = "one",
            requirements = listOf(
                RecipeIngredient(rice, 500.0, "g"),
                RecipeIngredient(salt, 1.0, "g")
            )
        )
        val twoOnHand = allowed.copy(
            recipeId = "two",
            requirements = listOf(
                RecipeIngredient(rice, 500.0, "g"),
                RecipeIngredient(beans, 2.0, "piece")
            )
        )
        results = listOf(oneOnHand, twoOnHand, allowed)
        assertEquals(
            listOf("allowed", "two", "one"),
            RecipeRepository(api, storage).recommendFromPantry(user, today).map { it.recipeId }
        )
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
    fun selectedRecommendationsRequestOnlySelectionAndRankLikePantry() = runTest {
        val today = LocalDate.of(2026, 11, 29)
        val beans = Ingredient("beans", "Beans")
        val riceItem = PantryItem(rice, 150.0, "g", today)
        val beansItem = PantryItem(beans, 1.0, "piece", today)
        val emptyItem = PantryItem(Ingredient("salt", "Salt"), 0.0, "g", today)
        val user = User(
            "u",
            "",
            "",
            favoriteRecipeIds = setOf("favorite"),
            pantry = Pantry(listOf(riceItem, beansItem, emptyItem))
        )
        val needsMore = allowed.copy(
            recipeId = "needs-more",
            requirements = listOf(RecipeIngredient(rice, 500.0, "g"))
        )
        val favorite = needsMore.copy(recipeId = "favorite")
        val mixed = allowed.copy(
            recipeId = "mixed",
            requirements = listOf(
                RecipeIngredient(rice, 100.0, "g"),
                RecipeIngredient(beans, 1.0, "piece")
            )
        )
        results = listOf(
            needsMore,
            favorite,
            allowed,
            mixed,
            blocked,
            allowed.copy(recipeId = "no-steps", instructions = emptyList())
        )
        val ranked = repository.recommendFromSelected(user, listOf(riceItem, emptyItem), today)
        // Empty stock is not sent; beans stay unselected even though they are on hand.
        assertEquals(listOf(rice), received)
        assertEquals(user.preferences, receivedPreferences)
        // Makeable first (whole pantry), favorites next, blocked and incomplete recipes dropped.
        assertEquals(
            listOf("allowed", "mixed", "favorite", "needs-more"),
            ranked.map { it.recipeId }
        )
        requestCount = 0
        assertTrue(repository.recommendFromSelected(user, listOf(emptyItem), today).isEmpty())
        assertEquals(0, requestCount)
    }

    @Test
    fun ingredientRecommendationsDeduplicateInputAndExcludeBlockedRecipes() = runTest {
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
    fun preferredCookingMethodsRankSearchResultsWithoutExcludingAny() = runTest {
        val boiled = allowed.copy(recipeId = "boiled", instructions = listOf("Boil the rice"))
        val grilled = allowed.copy(recipeId = "grilled", toolsNeeded = listOf("grill"))
        val baked = allowed.copy(recipeId = "baked", instructions = listOf("Bake for 20 minutes"))
        val both = grilled.copy(recipeId = "both", instructions = listOf("Preheat the oven"))
        searchResults = listOf(boiled, grilled, blocked, baked, both)
        val preferences = UserPreferences(cookingMethods = listOf("Grill", "baking"))
        assertEquals(
            listOf("both", "grilled", "baked", "boiled"),
            repository.search("rice", preferences).map { it.recipeId }
        )
        // Without preferences, or with only unrecognized legacy text, provider order is kept.
        assertEquals(
            listOf("boiled", "grilled", "baked", "both"),
            repository.search("rice", UserPreferences(cookingMethods = listOf("campfire")))
                .map { it.recipeId }
        )
        results = searchResults
        assertEquals(
            listOf("both", "grilled", "baked", "boiled"),
            repository.findByIngredients(listOf(rice), preferences).map { it.recipeId }
        )
    }

    @Test
    fun pantryRecommendationsPreferCookingMethodsAfterMakeableAndFavorites() = runTest {
        val today = LocalDate.of(2026, 11, 29)
        val beans = Ingredient("beans", "Beans")
        val steamedPartial = allowed.copy(
            recipeId = "steamed-partial",
            instructions = listOf("Steam the rice"),
            requirements = listOf(RecipeIngredient(rice, 500.0, "g"))
        )
        val twoOnHand = allowed.copy(
            recipeId = "two",
            requirements = listOf(
                RecipeIngredient(rice, 500.0, "g"),
                RecipeIngredient(beans, 2.0, "piece")
            )
        )
        val favorite = twoOnHand.copy(recipeId = "favorite")
        results = listOf(twoOnHand, steamedPartial, favorite, allowed)
        val user = User(
            "u",
            "",
            "",
            preferences = UserPreferences(cookingMethods = listOf("steaming")),
            favoriteRecipeIds = setOf("favorite"),
            pantry = Pantry(
                listOf(
                    PantryItem(rice, 150.0, "g", today),
                    PantryItem(beans, 1.0, "piece", today)
                )
            )
        )
        // Makeable first, then favorites; the steamed recipe outranks one with more on hand.
        assertEquals(
            listOf("allowed", "favorite", "steamed-partial", "two"),
            repository.recommendFromPantry(user, today).map { it.recipeId }
        )
    }

    @Test
    fun emptyIngredientSelectionDoesNotCallRecipeApi() = runTest {
        assertTrue(repository.findByIngredients(emptyList()).isEmpty())
        assertEquals(0, requestCount)
    }

    @Test
    fun customRecipeIdsAreLoadedFromUserStorageNotTheRecipeApi() = runTest {
        assertEquals(custom, repository.findById(custom.recipeId))
        assertTrue(apiRequested.isEmpty())
        assertEquals(allowed, repository.findById("716429"))
        assertEquals(listOf("716429"), apiRequested)
    }

    @Test
    fun savedRecipesCombineCustomAndProviderRecipes() = runTest {
        val found = repository.findByIds(setOf(custom.recipeId, "716429"))
        assertEquals(listOf(custom, allowed), found)
        assertEquals(listOf("716429"), apiRequested)
    }

    @Test
    fun newCustomRecipeNeedsNoIdButMustBeComplete() = runTest {
        val saved = repository.saveCustom(allowed.copy(recipeId = ""))
        assertEquals("", inserted?.recipeId)
        assertEquals(custom.recipeId, saved.recipeId)
        val incomplete = runCatching {
            repository.saveCustom(allowed.copy(recipeId = "", instructions = emptyList()))
        }
        assertTrue(incomplete.exceptionOrNull() is IllegalArgumentException)
    }

    @Test
    fun onlyCustomRecipesCanBeUpdated() = runTest {
        assertEquals(custom, repository.updateCustom(custom))
        val provider = runCatching { repository.updateCustom(allowed) }
        assertTrue(provider.exceptionOrNull() is IllegalArgumentException)
        assertEquals(custom, updated)
    }

    @Test
    fun onlyCustomRecipesCanBeDeleted() = runTest {
        repository.deleteCustom(custom)
        assertEquals(listOf(custom.recipeId), deleted)
        val provider = runCatching { repository.deleteCustom(allowed) }
        assertTrue(provider.exceptionOrNull() is IllegalArgumentException)
        assertEquals(listOf(custom.recipeId), deleted)
    }

    @Test
    fun onlyUuidsAreTreatedAsCustomIds() {
        assertTrue(Recipe.isCustomId(custom.recipeId))
        assertFalse(Recipe.isCustomId("716429"))
        assertFalse(Recipe.isCustomId("harvest-bowl"))
        assertFalse(Recipe.isCustomId(""))
    }
}
