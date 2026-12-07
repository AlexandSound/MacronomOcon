package com.example.macronomocon.data.repository

import com.example.macronomocon.data.api.RecipeApiClient
import com.example.macronomocon.domain.model.BlockedRecipe
import com.example.macronomocon.domain.model.Ingredient
import com.example.macronomocon.domain.model.Pantry
import com.example.macronomocon.domain.model.Recipe
import com.example.macronomocon.domain.model.User
import com.example.macronomocon.domain.model.UserPreferences
import java.time.LocalDate
import kotlinx.coroutines.CancellationException

class RecipeRepository(
    private val api: RecipeApiClient,
    private val userData: RecipeUserDataSource
) {
    suspend fun search(
        name: String,
        preferences: UserPreferences = UserPreferences()
    ): List<Recipe> =
        if (name.isBlank()) emptyList() else visible(api.searchRecipes(name.trim(), preferences))

    suspend fun findByIngredients(
        items: List<Ingredient>,
        preferences: UserPreferences = UserPreferences()
    ): List<Recipe> = if (items.isEmpty()) {
        emptyList()
    } else {
        visible(
            api.findByIngredients(
                items.distinctBy {
                    it.ingredientId
                },
                preferences
            )
        )
    }

    /**
     * Recipes that use any unexpired pantry ingredient (SRS 3.1.12). Recipes the pantry can make
     * entirely come first, then the rest by how many of their ingredients are on hand. Favorites
     * lead within each group, and ties keep the provider's order (the sort is stable).
     */
    suspend fun recommendFromPantry(user: User, today: LocalDate = LocalDate.now()): List<Recipe> {
        val stock = Pantry(user.pantry.items)
        val available = stock.items.filter { !it.isExpired(today) && it.quantity > 0 }
        return findByIngredients(available.map { it.ingredient }, user.preferences)
            .filter { it.hasRequiredInfo() }
            .sortedWith(
                compareByDescending<Recipe> { stock.hasIngredients(it, today) }
                    .thenByDescending { it.recipeId in user.favoriteRecipeIds }
                    .thenByDescending { it.matchCount(available) }
            )
    }

    suspend fun findById(recipeId: String): Recipe = if (Recipe.isCustomId(recipeId)) {
        userData.findCustom(recipeId)
    } else {
        api.getRecipe(recipeId)
    }

    /** Custom recipes come from the user's own table; the rest from the recipe API. */
    suspend fun findByIds(recipeIds: Set<String>): List<Recipe> {
        val (custom, provider) = recipeIds.partition { Recipe.isCustomId(it) }
        val own = if (custom.isEmpty()) {
            emptyList()
        } else {
            userData.customRecipes().filter { it.recipeId in custom }
        }
        return own + if (provider.isEmpty()) emptyList() else api.getRecipes(provider)
    }

    suspend fun customRecipes(): List<Recipe> = userData.customRecipes()

    suspend fun setFavorite(r: Recipe, value: Boolean) = userData.setFavorite(r, value)

    suspend fun blockRecipe(r: Recipe) = userData.blockRecipe(r)

    suspend fun unblockRecipe(recipeId: String) = userData.unblockRecipe(recipeId)

    suspend fun blockedRecipes(): List<BlockedRecipe> = userData.blockedRecipes().map { blocked ->
        if (blocked.name.isNotBlank()) {
            blocked
        } else {
            // Older blocks saved only an ID. Recover their title when possible, but always allow
            // unblocking if the provider is offline or the recipe has been removed.
            try {
                blocked.copy(name = findById(blocked.recipeId).name)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                blocked
            }
        }
    }.sortedWith(compareBy<BlockedRecipe> { it.name.lowercase() }.thenBy { it.recipeId })

    suspend fun saveCustom(r: Recipe): Recipe {
        require(r.hasRequiredInfo(new = true)) { "Recipe information is incomplete" }
        return userData.saveCustom(r)
    }

    suspend fun updateCustom(r: Recipe): Recipe {
        require(r.isCustom()) { "Only custom recipes can be edited" }
        require(r.hasRequiredInfo()) { "Recipe information is incomplete" }
        return userData.updateCustom(r)
    }

    /** Deletes an owned custom recipe together with its comments (SRS 3.1.25). */
    suspend fun deleteCustom(r: Recipe) {
        require(r.isCustom()) { "Only custom recipes can be deleted" }
        userData.deleteCustom(r.recipeId)
    }

    suspend fun createShareLink(r: Recipe): String = userData.createShareLink(r.recipeId)

    private suspend fun visible(recipes: List<Recipe>): List<Recipe> {
        val blocked = userData.blockedRecipeIds()
        return recipes.distinctBy { it.recipeId }.filterNot { it.recipeId in blocked }
    }
}
