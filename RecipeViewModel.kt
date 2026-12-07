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
    val blockedRecipes: List<BlockedRecipe> = emptyList(),
    /** Names of the selected pantry ingredients the current results were found from, if any. */
    val ingredientFocus: List<String> = emptyList()
)

class RecipeViewModel(private val repository: RecipeRepository) :
    StateViewModel<RecipeState>(RecipeState()) {
    private var allRecipes: List<Recipe> = emptyList()

    fun search(name: String, preferences: UserPreferences = UserPreferences()) =
        action(UiMessage.ERROR_SEARCH_RECIPES) {
            allRecipes = emptyList()
            updateData { it.copy(recipes = emptyList(), ingredientFocus = emptyList()) }
            allRecipes = repository.search(name, preferences)
            updateData { it.copy(recipes = allRecipes.filter(it.filters::matches)) }
        }

    fun findRecipes(
        ingredients: List<Ingredient>,
        preferences: UserPreferences = UserPreferences()
    ) = action(UiMessage.ERROR_RETRIEVE_RECIPES) {
        allRecipes = emptyList()
        updateData { it.copy(recipes = emptyList(), ingredientFocus = emptyList()) }
        allRecipes = repository.findByIngredients(ingredients, preferences)
        updateData { it.copy(recipes = allRecipes.filter(it.filters::matches)) }
    }

    fun recommendFromPantry(user: User) = action(UiMessage.ERROR_RETRIEVE_RECIPES) {
        val snapshot = user.copy(pantry = Pantry(user.pantry.items))
        allRecipes = emptyList()
        updateData { it.copy(recipes = emptyList(), ingredientFocus = emptyList()) }
        allRecipes = repository.recommendFromPantry(snapshot)
        updateData { it.copy(recipes = allRecipes.filter(it.filters::matches)) }
    }

    /**
     * Recommends recipes from only the pantry items whose IDs are in [selectedIds] (SRS 3.1.19).
     * IDs no longer in the pantry, or whose stock ran out, are ignored; when none remain, falls
     * back to whole-pantry recommendations so the user is never left with a stale, empty selection.
     */
    fun recommendFromSelected(user: User, selectedIds: Set<String>) =
        action(UiMessage.ERROR_RETRIEVE_RECIPES) {
            val snapshot = user.copy(pantry = Pantry(user.pantry.items))
            val selected = snapshot.pantry.items.filter {
                it.pantryItemId in selectedIds && it.quantity > 0
            }
            val focus = selected.map { it.ingredient.name }.distinct()
            allRecipes = emptyList()
            updateData { it.copy(recipes = emptyList(), ingredientFocus = focus) }
            allRecipes = if (selected.isEmpty()) {
                repository.recommendFromPantry(snapshot)
            } else {
                repository.recommendFromSelected(snapshot, selected)
            }
            updateData { it.copy(recipes = allRecipes.filter(it.filters::matches)) }
        }

    fun loadSaved(ids: Set<String>) = action(UiMessage.ERROR_RETRIEVE_RECIPES) {
        allRecipes = repository.findByIds(ids)
        updateData {
            it.copy(recipes = allRecipes.filter(it.filters::matches), ingredientFocus = emptyList())
        }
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
        updateData {
            it.copy(recipes = allRecipes.filter(it.filters::matches), ingredientFocus = emptyList())
        }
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

    /**
     * Basis Path testing for Share Recipe (SRS 3.1.23)
     *
     * Nodes for the flow graph:
     * 1 = shareRecipe(recipe) in RecipeViewModel.kt
     * 2 = repository.createShareLink(recipe) in RecipeRepository.kt
     * 3 = createShareLink succeeds and returns link string
     * 4 = createShareLink throws exception
     * 5 = updateData { it.copy(shareLink = link) }
     * 6 = catch (e: Exception) → sets errorMessage = ERROR_SHARE_THIS_RECIPE
     * 7 = UI check: if (shareLink != null) in RecipeDetailScreen.kt
     * 8 = context.startActivity(Intent.createChooser(send, shareChooserTitle))
     * 9 = onShareLinkConsumed() → consumeShareLink() → updateData { it.copy(shareLink = null) }
     *
     * Independent Paths
     * P1 (Share Success & Consumed): 1 -> 2 -> 3 -> 5 -> 7 -> 8 -> 9
     * P2 (Share Creation Fails): 1 -> 2 -> 4 -> 6
     * P3 (UI Recomposition / No Link): 7 (where shareLink == null) → Exit
     */
    fun shareRecipe(recipe: Recipe) = action(UiMessage.ERROR_SHARE_THIS_RECIPE) {
        val link = repository.createShareLink(recipe)
        updateData { it.copy(shareLink = link) }
    }

    fun consumeShareLink() = updateData { it.copy(shareLink = null) }
}
