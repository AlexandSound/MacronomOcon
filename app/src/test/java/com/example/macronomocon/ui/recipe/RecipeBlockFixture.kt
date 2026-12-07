package com.example.macronomocon.ui.recipe

import com.example.macronomocon.data.api.RecipeApiClient
import com.example.macronomocon.data.mock.MockAppContainer
import com.example.macronomocon.data.mock.MockSeed
import com.example.macronomocon.data.repository.AccountRepository
import com.example.macronomocon.data.repository.RecipeRepository
import com.example.macronomocon.data.repository.RecipeUserDataSource
import com.example.macronomocon.di.AppContainer
import com.example.macronomocon.domain.model.BlockedRecipe
import com.example.macronomocon.domain.model.Difficulty
import com.example.macronomocon.domain.model.Ingredient
import com.example.macronomocon.domain.model.MealType
import com.example.macronomocon.domain.model.PantryItem
import com.example.macronomocon.domain.model.Recipe
import com.example.macronomocon.domain.model.RecipeIngredient
import com.example.macronomocon.domain.model.User
import com.example.macronomocon.domain.model.UserPreferences
import java.time.LocalDate

/** Shared fake backend lets tests distinguish a saved block from merely hiding a card. */
internal class RecipeBlockFixture {
    val ingredient = Ingredient("rice", "Rice")
    val recipe = Recipe(
        "rice-bowl", "Test rice bowl", listOf("Cook rice"), 5, 10,
        Difficulty.EASY, MealType.DINNER, "", emptyList(),
        listOf(RecipeIngredient(ingredient, 100.0, "g"))
    )
    val other = recipe.copy(recipeId = "other-bowl", name = "Other rice bowl")
    val blocked = mutableSetOf<String>()
    var removeBlock: suspend (String) -> Unit = { blocked -= it }
    var loadBlocks: suspend () -> List<BlockedRecipe> = { blocked.map { BlockedRecipe(it) } }
    var recipeUnavailable = false
    var saveBlock: suspend (String) -> Unit = { blocked += it }
    val demo = MockAppContainer(
        MockSeed(
            User("me", "me@example.com", "Me"),
            listOf(ingredient),
            listOf(PantryItem(ingredient, 500.0, "g", LocalDate.now().plusDays(5))),
            listOf(recipe, other)
        )
    )
    private val api = object : RecipeApiClient {
        override suspend fun findByIngredients(
            items: List<Ingredient>,
            preferences: UserPreferences
        ) = listOf(recipe, other)
        override suspend fun searchRecipes(query: String, preferences: UserPreferences) =
            listOf(recipe, other)
        override suspend fun getRecipe(recipeId: String) = if (recipeUnavailable) {
            error("Recipe unavailable")
        } else {
            listOf(recipe, other).single {
                it.recipeId ==
                    recipeId
            }
        }
    }
    private val storage = object : RecipeUserDataSource {
        override suspend fun blockedRecipeIds() = blocked.toSet()
        override suspend fun blockRecipe(recipe: Recipe) = saveBlock(recipe.recipeId)
        override suspend fun blockedRecipes() = loadBlocks()
        override suspend fun unblockRecipe(recipeId: String) = removeBlock(recipeId)
        override suspend fun setFavorite(recipe: Recipe, value: Boolean) = Unit
        override suspend fun customRecipes() = emptyList<Recipe>()
        override suspend fun findCustom(recipeId: String): Recipe = error("Not used")
        override suspend fun saveCustom(recipe: Recipe): Recipe = error("Not used")
        override suspend fun updateCustom(recipe: Recipe): Recipe = error("Not used")
        override suspend fun deleteCustom(recipeId: String) = error("Not used")
        override suspend fun createShareLink(recipeId: String): String = error("Not used")
    }
    val repository = RecipeRepository(api, storage)
    val container = object : AppContainer by demo {
        override val recipes = repository
        override val accounts = object : AccountRepository by demo.accounts {
            override suspend fun findUser() = demo.accounts.findUser()?.copy(
                blockedRecipeIds = blocked.toSet()
            )
        }
    }
}
