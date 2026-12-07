package com.example.macronomocon.ui.recipe

import com.example.macronomocon.data.api.RecipeApiClient
import com.example.macronomocon.data.mock.MockAppContainer
import com.example.macronomocon.data.mock.MockSeed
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

/** Two-ingredient pantry whose fake provider records which ingredients each request asked for. */
internal class RecommendFromSelectedFixture {
    val rice = Ingredient("rice", "Rice")
    val beans = Ingredient("beans", "Beans")
    val riceItem = PantryItem(rice, 500.0, "g", LocalDate.now().plusDays(5), "pantry-rice")
    val beansItem = PantryItem(beans, 2.0, "piece", LocalDate.now().plusDays(5), "pantry-beans")
    private val base = Recipe(
        "rice-bowl", "Plain rice bowl", listOf("Cook rice"), 5, 10,
        Difficulty.EASY, MealType.DINNER, "", emptyList(),
        listOf(RecipeIngredient(rice, 100.0, "g"))
    )
    val riceBowl = base
    val beanStew = base.copy(
        recipeId = "bean-stew",
        name = "Bean stew",
        mealType = MealType.LUNCH,
        requirements = listOf(RecipeIngredient(beans, 1.0, "piece"))
    )
    val beanChili = base.copy(
        recipeId = "bean-chili",
        name = "Bean chili",
        requirements = listOf(
            RecipeIngredient(beans, 1.0, "piece"),
            RecipeIngredient(Ingredient("chili", "Chili"), 1.0, "piece")
        )
    )
    val riceAndBeans = base.copy(
        recipeId = "rice-and-beans",
        name = "Rice and beans",
        requirements = listOf(
            RecipeIngredient(rice, 100.0, "g"),
            RecipeIngredient(beans, 1.0, "piece")
        )
    )
    val blockedBeans = base.copy(
        recipeId = "blocked-beans",
        name = "Blocked bean salad",
        requirements = listOf(RecipeIngredient(beans, 1.0, "piece"))
    )
    val recipes = listOf(riceBowl, beanChili, beanStew, riceAndBeans, blockedBeans)
    val blocked = mutableSetOf(blockedBeans.recipeId)
    val requests = mutableListOf<List<Ingredient>>()
    val demo = MockAppContainer(
        MockSeed(
            User("me", "me@example.com", "Me"),
            listOf(rice, beans),
            listOf(riceItem, beansItem),
            recipes
        )
    )

    /** Signed-in user whose pantry holds both items and who has saved [favorites]. */
    suspend fun user(favorites: Set<String> = emptySet()) =
        requireNotNull(demo.accounts.findUser()).copy(favoriteRecipeIds = favorites)

    private val api = object : RecipeApiClient {
        override suspend fun findByIngredients(
            items: List<Ingredient>,
            preferences: UserPreferences
        ): List<Recipe> {
            requests += items
            val wanted = items.map { it.ingredientId }.toSet()
            return recipes.filter { recipe ->
                recipe.getIngredients().any { it.ingredientId in wanted }
            }
        }
        override suspend fun searchRecipes(query: String, preferences: UserPreferences) =
            recipes.filter { it.name.contains(query, ignoreCase = true) }
        override suspend fun getRecipe(recipeId: String) =
            recipes.single { it.recipeId == recipeId }
    }
    private val storage = object : RecipeUserDataSource {
        override suspend fun blockedRecipeIds() = blocked.toSet()
        override suspend fun blockRecipe(recipe: Recipe) {
            blocked += recipe.recipeId
        }
        override suspend fun blockedRecipes() = blocked.map { BlockedRecipe(it) }
        override suspend fun unblockRecipe(recipeId: String) {
            blocked -= recipeId
        }
        override suspend fun setFavorite(recipe: Recipe, value: Boolean) = Unit
        override suspend fun customRecipes() = emptyList<Recipe>()
        override suspend fun findCustom(recipeId: String): Recipe = error("Not used")
        override suspend fun saveCustom(recipe: Recipe): Recipe = error("Not used")
        override suspend fun updateCustom(recipe: Recipe): Recipe = error("Not used")
        override suspend fun deleteCustom(recipeId: String): Unit = error("Not used")
        override suspend fun createShareLink(recipeId: String): String = error("Not used")
    }
    val repository = RecipeRepository(api, storage)
    val container = object : AppContainer by demo {
        override val recipes = repository
    }
}
