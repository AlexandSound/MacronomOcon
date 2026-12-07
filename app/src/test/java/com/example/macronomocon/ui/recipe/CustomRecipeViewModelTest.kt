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
import com.example.macronomocon.ui.common.UiMessage
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** Create, edit and delete flows for owned recipes against the in-memory backend. */
@OptIn(ExperimentalCoroutinesApi::class)
class CustomRecipeViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val rice = Ingredient("rice", "Rice")
    private val provider = Recipe(
        "provider-bowl", "Provider bowl", listOf("Cook"), 5, 10,
        Difficulty.EASY, MealType.DINNER, "", emptyList(),
        listOf(RecipeIngredient(rice, 100.0, "g"))
    )
    private val container = MockAppContainer(
        MockSeed(
            User("me", "me@example.com", "Me"),
            listOf(rice),
            listOf(PantryItem(rice, 500.0, "g", LocalDate.now().plusDays(5))),
            listOf(provider)
        )
    )
    private val vm = RecipeViewModel(container.recipes)
    private val draft = CustomRecipeDraft(
        title = "My rice",
        ingredients = listOf(IngredientDraft("Rice", "100", "g")),
        steps = listOf("Cook the rice")
    )

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private suspend fun create(): Recipe {
        vm.saveCustomRecipe(draft.toRecipe("", listOf(rice))).join()
        return requireNotNull(vm.uiState.value.data.selectedRecipe)
    }

    @Test
    fun createdRecipeAppearsInMyRecipesAndCanBeEdited() = runTest(dispatcher) {
        val saved = create()
        assertTrue(saved.isCustom())
        assertEquals("rice", saved.requirements.single().ingredient.ingredientId)
        vm.loadCustom().join()
        assertEquals(listOf(saved), vm.uiState.value.data.recipes)

        val edited = CustomRecipeDraft.from(saved).copy(title = "Better rice", servings = "3")
            .toRecipe(saved.recipeId, existing = saved)
        vm.updateCustomRecipe(edited).join()
        assertEquals("Better rice", vm.uiState.value.data.selectedRecipe?.name)
        assertEquals(listOf(edited), vm.uiState.value.data.recipes)
        assertEquals(edited, container.recipes.findById(saved.recipeId))
    }

    @Test
    fun deleteRemovesRecipeCommentsAndBookmarks() = runTest(dispatcher) {
        val saved = create()
        container.accounts.publishComment(saved.recipeId, "Tasty", null)
        container.accounts.publishComment(provider.recipeId, "Keep me", null)
        container.recipes.setFavorite(saved, true)
        vm.loadCustom().join()
        vm.loadRecipe(saved.recipeId).join()

        vm.deleteCustomRecipe(saved).join()

        assertNull(vm.uiState.value.errorMessage)
        assertNull(vm.uiState.value.data.selectedRecipe)
        assertTrue(vm.uiState.value.data.recipes.isEmpty())
        assertTrue(container.recipes.customRecipes().isEmpty())
        assertTrue(container.accounts.loadComments(saved.recipeId).isEmpty())
        assertEquals(1, container.accounts.loadComments(provider.recipeId).size)
        assertFalse(saved.recipeId in container.accounts.findUser()!!.favoriteRecipeIds)
        vm.loadRecipe(saved.recipeId).join()
        assertEquals(UiMessage.ERROR_LOAD_THIS_RECIPE, vm.uiState.value.errorMessage)
    }

    @Test
    fun providerRecipesCannotBeDeleted() = runTest(dispatcher) {
        vm.deleteCustomRecipe(provider).join()
        assertEquals(UiMessage.ERROR_DELETE_THIS_RECIPE, vm.uiState.value.errorMessage)
        assertEquals(provider, container.recipes.findById(provider.recipeId))
    }

    @Test
    fun failedDeleteKeepsRecipeVisibleForRetry() = runTest(dispatcher) {
        val custom = provider.copy(recipeId = "3f2b8c1e-6a4d-4e0f-9b7a-2c5d8e1f0a3b")
        var fail = true
        val deleted = mutableListOf<String>()
        val storage = object : RecipeUserDataSource {
            override suspend fun blockedRecipeIds() = emptySet<String>()
            override suspend fun setFavorite(recipe: Recipe, value: Boolean) = Unit
            override suspend fun blockRecipe(recipe: Recipe) = Unit
            override suspend fun blockedRecipes() = emptyList<BlockedRecipe>()
            override suspend fun unblockRecipe(recipeId: String) = Unit
            override suspend fun saveCustom(recipe: Recipe): Recipe = error("Not used")
            override suspend fun customRecipes() = listOf(custom)
            override suspend fun findCustom(recipeId: String) = custom
            override suspend fun updateCustom(recipe: Recipe): Recipe = error("Not used")
            override suspend fun deleteCustom(recipeId: String) {
                if (fail) throw IOException("Offline")
                deleted += recipeId
            }
            override suspend fun createShareLink(recipeId: String): String = error("Not used")
        }
        val api = object : RecipeApiClient {
            override suspend fun findByIngredients(
                items: List<Ingredient>,
                preferences: UserPreferences
            ) = emptyList<Recipe>()
            override suspend fun searchRecipes(query: String, preferences: UserPreferences) =
                emptyList<Recipe>()
            override suspend fun getRecipe(recipeId: String): Recipe = error("Not used")
        }
        val failing = RecipeViewModel(RecipeRepository(api, storage))
        failing.loadCustom().join()
        failing.loadRecipe(custom.recipeId).join()
        failing.deleteCustomRecipe(custom).join()
        assertEquals(UiMessage.ERROR_DELETE_THIS_RECIPE, failing.uiState.value.errorMessage)
        assertEquals(custom, failing.uiState.value.data.selectedRecipe)
        assertEquals(listOf(custom), failing.uiState.value.data.recipes)
        assertFalse(failing.uiState.value.isLoading)

        fail = false
        failing.deleteCustomRecipe(custom).join()
        assertNull(failing.uiState.value.errorMessage)
        assertNull(failing.uiState.value.data.selectedRecipe)
        assertTrue(failing.uiState.value.data.recipes.isEmpty())
        assertEquals(listOf(custom.recipeId), deleted)
    }
}
