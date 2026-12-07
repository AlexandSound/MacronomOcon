package com.example.macronomocon.ui.recipe

import com.example.macronomocon.data.repository.RecipeRepository
import com.example.macronomocon.domain.model.BlockedRecipe
import com.example.macronomocon.domain.model.Difficulty
import com.example.macronomocon.domain.model.Ingredient
import com.example.macronomocon.domain.model.MealType
import com.example.macronomocon.domain.model.Pantry
import com.example.macronomocon.domain.model.Recipe
import com.example.macronomocon.domain.model.User
import com.example.macronomocon.domain.model.UserPreferences
import com.example.macronomocon.ui.common.StateViewModel
import com.example.macronomocon.ui.common.UiMessage

data class RecipeState(
    val recipes: List<Recipe> = emptyList(),
    val selectedRecipe: Recipe? = null,
    val shareLink: String? = null,
    val filters: RecipeFilters = RecipeFilters(),
    val blockedRecipes: List<BlockedRecipe> = emptyList()
)

class RecipeViewModel(private val repository: RecipeRepository) :
    StateViewModel<RecipeState>(RecipeState()) {
    private var allRecipes: List<Recipe> = emptyList()

    fun search(name: String, preferences: UserPreferences = UserPreferences()) =
        action(UiMessage.ERROR_SEARCH_RECIPES) {
            allRecipes = emptyList()
            updateData { it.copy(recipes = emptyList()) }
            allRecipes = repository.search(name, preferences)
            updateData { it.copy(recipes = allRecipes.filter(it.filters::matches)) }
        }

    fun findRecipes(
        ingredients: List<Ingredient>,
        preferences: UserPreferences = UserPreferences()
    ) = action(UiMessage.ERROR_RETRIEVE_RECIPES) {
        allRecipes = emptyList()
        updateData { it.copy(recipes = emptyList()) }
        allRecipes = repository.findByIngredients(ingredients, preferences)
        updateData { it.copy(recipes = allRecipes.filter(it.filters::matches)) }
    }

    fun recommendFromPantry(user: User) = action(UiMessage.ERROR_RETRIEVE_RECIPES) {
        val snapshot = user.copy(pantry = Pantry(user.pantry.items))
        allRecipes = emptyList()
        updateData { it.copy(recipes = emptyList()) }
        allRecipes = repository.recommendFromPantry(snapshot)
        updateData { it.copy(recipes = allRecipes.filter(it.filters::matches)) }
    }

    fun loadSaved(ids: Set<String>) = action(UiMessage.ERROR_RETRIEVE_RECIPES) {
        allRecipes = repository.findByIds(ids)
        updateData { it.copy(recipes = allRecipes.filter(it.filters::matches)) }
    }

    fun applyFilters(
        mealTypes: Set<MealType> = emptySet(),
        difficulties: Set<Difficulty> = emptySet(),
        maxMinutes: Int? = null
    ) {
        // Copy selections so a caller cannot change the active filters by mutating its sets.
        val filters = RecipeFilters(mealTypes.toSet(), difficulties.toSet(), maxMinutes)
        updateData { it.copy(filters = filters, recipes = allRecipes.filter(filters::matches)) }
    }

    fun loadRecipe(recipeId: String) = action(UiMessage.ERROR_LOAD_THIS_RECIPE) {
        val recipe = repository.findById(recipeId)
        updateData { it.copy(selectedRecipe = recipe, shareLink = null) }
    }

    fun setFavorite(recipe: Recipe, value: Boolean) = action(UiMessage.ERROR_SAVE_THIS_FAVORITE) {
        repository.setFavorite(recipe, value)
    }

    fun blockRecipe(recipe: Recipe) = action(UiMessage.ERROR_BLOCK_THIS_RECIPE) {
        repository.blockRecipe(recipe)
        allRecipes = allRecipes.filterNot { it.recipeId == recipe.recipeId }
        updateData {
            it.copy(
                recipes = it.recipes.filterNot { r -> r.recipeId == recipe.recipeId },
                selectedRecipe = it.selectedRecipe?.takeUnless { r ->
                    r.recipeId == recipe.recipeId
                }
            )
        }
    }

    fun loadBlockedRecipes() = action(UiMessage.ERROR_LOAD_BLOCKED_RECIPES) {
        val blocked = repository.blockedRecipes()
        updateData { it.copy(blockedRecipes = blocked) }
    }

    fun unblockRecipe(recipeId: String) = action(UiMessage.ERROR_UNBLOCK_RECIPE) {
        repository.unblockRecipe(recipeId)
        // Keep the row available for retry until the server confirms the save.
        updateData { state ->
            state.copy(blockedRecipes = state.blockedRecipes.filterNot { it.recipeId == recipeId })
        }
    }

    fun loadCustom() = action(UiMessage.ERROR_RETRIEVE_RECIPES) {
        allRecipes = repository.customRecipes()
        updateData { it.copy(recipes = allRecipes.filter(it.filters::matches)) }
    }

    fun saveCustomRecipe(recipe: Recipe) = action(UiMessage.ERROR_SAVE_THIS_RECIPE) {
        val saved = repository.saveCustom(recipe)
        updateData { it.copy(selectedRecipe = saved) }
    }

    fun updateCustomRecipe(recipe: Recipe) = action(UiMessage.ERROR_SAVE_THIS_RECIPE) {
        val saved = repository.updateCustom(recipe)
        fun List<Recipe>.replaced() = map { if (it.recipeId == saved.recipeId) saved else it }
        allRecipes = allRecipes.replaced()
        updateData {
            it.copy(recipes = allRecipes.filter(it.filters::matches), selectedRecipe = saved)
        }
    }

    /** Removes the owned recipe only after the backend confirms the delete. */
    fun deleteCustomRecipe(recipe: Recipe) = action(UiMessage.ERROR_DELETE_THIS_RECIPE) {
        repository.deleteCustom(recipe)
        allRecipes = allRecipes.filterNot { it.recipeId == recipe.recipeId }
        updateData {
            it.copy(
                recipes = it.recipes.filterNot { r -> r.recipeId == recipe.recipeId },
                selectedRecipe = it.selectedRecipe?.takeUnless { r ->
                    r.recipeId == recipe.recipeId
                }
            )
        }
    }

    fun shareRecipe(recipe: Recipe) = action(UiMessage.ERROR_SHARE_THIS_RECIPE) {
        val link = repository.createShareLink(recipe)
        updateData { it.copy(shareLink = link) }
    }

    fun consumeShareLink() = updateData { it.copy(shareLink = null) }
}
