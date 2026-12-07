package com.example.macronomocon.ui.recipe

import com.example.macronomocon.data.api.RecipeApiClient
import com.example.macronomocon.data.mock.MockAppContainer
import com.example.macronomocon.data.mock.MockSeed
import com.example.macronomocon.data.repository.RecipeRepository
import com.example.macronomocon.data.repository.RecipeUserDataSource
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

internal class RecipeFilterFixture {
    val ingredient = Ingredient("rice", "Rice")
    val breakfast = Recipe(
        "breakfast", "Dish breakfast", listOf("Cook"), 5, 15,
        Difficulty.EASY, MealType.BREAKFAST, "", emptyList(),
        listOf(RecipeIngredient(ingredient, 10.0, "g"))
    )
    val lunch = breakfast.copy(
        recipeId = "lunch",
        name = "Dish lunch",
        mealType = MealType.LUNCH,
        difficulty = Difficulty.MEDIUM,
        cookTime = 25
    )
    val dinner = breakfast.copy(
        recipeId = "dinner",
        name = "Dish dinner",
        mealType = MealType.DINNER,
        difficulty = Difficulty.HARD,
        cookTime = 65
    )
    val snack = breakfast.copy(
        recipeId = "snack",
        name = "Dish snack",
        mealType = MealType.SNACK,
        cookTime = 5
    )
    val missingTime = breakfast.copy(
        recipeId = "no-time",
        prepTime = 0,
        cookTime = 0,
        difficultyKnown = false
    )
    val missingMeal = breakfast.copy(recipeId = "no-meal", mealTypeKnown = false)
    val missingDifficulty = breakfast.copy(recipeId = "no-difficulty", difficultyKnown = false)
    val partialTime = breakfast.copy(recipeId = "partial-time", completionTimeKnown = false)
    val recipes =
        listOf(
            breakfast,
            lunch,
            dinner,
            snack,
            missingTime,
            missingMeal,
            missingDifficulty,
            partialTime
        )
    var load: suspend () -> List<Recipe> = { recipes }
    private val api = object : RecipeApiClient {
        override suspend fun searchRecipes(query: String, preferences: UserPreferences) = load()
        override suspend fun findByIngredients(
            items: List<Ingredient>,
            preferences: UserPreferences
        ) = load()
        override suspend fun getRecipe(recipeId: String) =
            recipes.single { it.recipeId == recipeId }
    }
    private val storage = object : RecipeUserDataSource {
        override suspend fun blockedRecipeIds() = emptySet<String>()
        override suspend fun setFavorite(recipe: Recipe, value: Boolean) = Unit
        override suspend fun blockRecipe(recipe: Recipe) = Unit
        override suspend fun blockedRecipes() = emptyList<BlockedRecipe>()
        override suspend fun unblockRecipe(recipeId: String) = Unit
        override suspend fun saveCustom(recipe: Recipe) = recipe
        override suspend fun customRecipes() = recipes
        override suspend fun findCustom(recipeId: String) =
            recipes.single { it.recipeId == recipeId }
        override suspend fun updateCustom(recipe: Recipe) = recipe
        override suspend fun deleteCustom(recipeId: String) = Unit
        override suspend fun createShareLink(recipeId: String) = "https://example.com/$recipeId"
    }
    val repository = RecipeRepository(api, storage)
    val demo = MockAppContainer(
        MockSeed(
            User("me", "me@example.com", "Me"),
            listOf(ingredient),
            listOf(PantryItem(ingredient, 100.0, "g", LocalDate.now().plusDays(5))),
            recipes
        )
    )
}
