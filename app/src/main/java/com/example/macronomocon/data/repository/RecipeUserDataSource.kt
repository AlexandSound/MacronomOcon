package com.example.macronomocon.data.repository

import com.example.macronomocon.domain.model.BlockedRecipe
import com.example.macronomocon.domain.model.Recipe

/** Authenticated backend storage for user-specific recipe actions. */
interface RecipeUserDataSource {
    suspend fun blockedRecipeIds(): Set<String>
    suspend fun setFavorite(recipe: Recipe, value: Boolean)
    suspend fun blockRecipe(recipe: Recipe)
    suspend fun blockedRecipes(): List<BlockedRecipe>
    suspend fun unblockRecipe(recipeId: String)

    /** Inserts a new recipe; the returned copy carries the ID the backend assigned. */
    suspend fun saveCustom(recipe: Recipe): Recipe

    /** The signed-in user's own recipes, newest first. */
    suspend fun customRecipes(): List<Recipe>
    suspend fun findCustom(recipeId: String): Recipe
    suspend fun updateCustom(recipe: Recipe): Recipe

    /** Deletes the signed-in user's recipe; the backend also removes its comments. */
    suspend fun deleteCustom(recipeId: String)
    suspend fun createShareLink(recipeId: String): String
}
