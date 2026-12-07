package com.example.macronomocon.ui.recipe

import com.example.macronomocon.data.api.RecipeApiClient
import com.example.macronomocon.data.repository.RecipeRepository
import com.example.macronomocon.data.repository.RecipeUserDataSource
import com.example.macronomocon.domain.model.BlockedRecipe
import com.example.macronomocon.domain.model.Difficulty
import com.example.macronomocon.domain.model.Ingredient
import com.example.macronomocon.domain.model.MealType
import com.example.macronomocon.domain.model.Recipe
import com.example.macronomocon.domain.model.RecipeIngredient
import com.example.macronomocon.domain.model.UserPreferences

/**
 * Storage for SRS 3.1.24 (create) and 3.1.25 (edit) whose writes can be made to fail, standing in
 * for a network error or an RLS-filtered update that matched no row.
 */
class OwnedRecipeFixture {
    val owned = Recipe(
        "3f2b8c1e-6a4d-4e0f-9b7a-2c5d8e1f0a3b", "Toast", listOf("Toast the bread"), 1, 3,
        Difficulty.EASY, MealType.BREAKFAST, "", emptyList(),
        listOf(RecipeIngredient(Ingredient("18064", "bread"), 2.0, "slice"))
    )
    val newId = "9a1c7e2b-4d3f-4b8a-8c6e-1f2a3b4c5d6e"
    val stored = linkedMapOf(owned.recipeId to owned)
    val inserted = mutableListOf<Recipe>()
    val updated = mutableListOf<Recipe>()
    var failWrites = false

    private val storage = object : RecipeUserDataSource {
        override suspend fun blockedRecipeIds() = emptySet<String>()
        override suspend fun setFavorite(recipe: Recipe, value: Boolean) = Unit
        override suspend fun blockRecipe(recipe: Recipe) = Unit
        override suspend fun blockedRecipes() = emptyList<BlockedRecipe>()
        override suspend fun unblockRecipe(recipeId: String) = Unit
        override suspend fun saveCustom(recipe: Recipe): Recipe {
            check(!failWrites) { "Offline" }
            inserted += recipe
            return recipe.copy(recipeId = newId).also { stored[it.recipeId] = it }
        }
        override suspend fun customRecipes() = stored.values.toList()
        override suspend fun findCustom(recipeId: String) = requireNotNull(stored[recipeId])
        override suspend fun updateCustom(recipe: Recipe): Recipe {
            check(!failWrites) { "Offline" }
            // Like decodeSingle on an empty PATCH result: no visible row means no update.
            checkNotNull(stored[recipe.recipeId]) { "No row matched" }
            updated += recipe
            stored[recipe.recipeId] = recipe
            return recipe
        }
        override suspend fun deleteCustom(recipeId: String) {
            stored.remove(recipeId)
        }
        override suspend fun createShareLink(recipeId: String): String = error("Not used")
    }

    private val api = object : RecipeApiClient {
        override suspend fun findByIngredients(
            items: List<Ingredient>,
            preferences: UserPreferences
        ) = emptyList<Recipe>()
        override suspend fun searchRecipes(query: String, preferences: UserPreferences) =
            emptyList<Recipe>()
        override suspend fun getRecipe(recipeId: String): Recipe = error("Not used")
    }

    val repository = RecipeRepository(api, storage)
    fun viewModel() = RecipeViewModel(repository)
}
