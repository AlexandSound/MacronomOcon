package com.example.macronomocon.ui.recipe

import com.example.macronomocon.ui.common.UiMessage
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RecipeViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val fixture = RecipeBlockFixture()
    private val vm = RecipeViewModel(fixture.repository)

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun savedBlockRemovesDetailAndStaysExcludedAfterFilteringAndReload() = runTest(dispatcher) {
        vm.search("rice").join()
        vm.loadRecipe(fixture.recipe.recipeId).join()
        vm.blockRecipe(fixture.recipe).join()
        assertEquals(setOf(fixture.recipe.recipeId), fixture.blocked)
        assertNull(vm.uiState.value.data.selectedRecipe)
        assertEquals(listOf(fixture.other), vm.uiState.value.data.recipes)
        vm.applyFilters()
        assertEquals(listOf(fixture.other), vm.uiState.value.data.recipes)

        // Fresh ViewModels must consult storage, not rely on the old screen's filtered list.
        val reloaded = RecipeViewModel(fixture.repository)
        reloaded.search("rice").join()
        assertEquals(listOf(fixture.other), reloaded.uiState.value.data.recipes)
        reloaded.recommendFromPantry(requireNotNull(fixture.demo.accounts.findUser())).join()
        assertEquals(listOf(fixture.other), reloaded.uiState.value.data.recipes)
    }

    @Test
    fun failedBlockKeepsRecipeAndReportsErrorThenAllowsRetry() = runTest(dispatcher) {
        vm.search("rice").join()
        vm.loadRecipe(fixture.recipe.recipeId).join()
        val before = vm.uiState.value.data
        fixture.saveBlock = { throw IOException("Offline") }
        vm.blockRecipe(fixture.recipe).join()
        assertEquals(before, vm.uiState.value.data)
        assertTrue(fixture.blocked.isEmpty())
        assertEquals(UiMessage.ERROR_BLOCK_THIS_RECIPE, vm.uiState.value.errorMessage)
        assertFalse(vm.uiState.value.isLoading)
        fixture.saveBlock = { fixture.blocked += it }
        vm.blockRecipe(fixture.recipe).join()
        assertNull(vm.uiState.value.errorMessage)
        assertNull(vm.uiState.value.data.selectedRecipe)
    }

    @Test
    fun pendingBlockDoesNotHideRecipeBeforeTheSaveCompletes() = runTest(dispatcher) {
        vm.search("rice").join()
        vm.loadRecipe(fixture.recipe.recipeId).join()
        val save = CompletableDeferred<Unit>()
        fixture.saveBlock = {
            save.await()
            fixture.blocked += it
        }
        val job = vm.blockRecipe(fixture.recipe)
        runCurrent()
        assertTrue(vm.uiState.value.isLoading)
        assertEquals(fixture.recipe, vm.uiState.value.data.selectedRecipe)
        assertEquals(2, vm.uiState.value.data.recipes.size)
        save.complete(Unit)
        job.join()
        assertFalse(vm.uiState.value.isLoading)
        assertNull(vm.uiState.value.data.selectedRecipe)
    }

    @Test
    fun blockedListLoadsNamesAndUnblockRestoresSearchAndRecommendations() = runTest(dispatcher) {
        fixture.blocked += fixture.recipe.recipeId
        vm.loadBlockedRecipes().join()
        assertEquals(fixture.recipe.name, vm.uiState.value.data.blockedRecipes.single().name)
        vm.unblockRecipe(fixture.recipe.recipeId).join()
        assertTrue(vm.uiState.value.data.blockedRecipes.isEmpty())
        assertTrue(fixture.blocked.isEmpty())
        val refreshed = RecipeViewModel(fixture.repository)
        refreshed.search("rice").join()
        assertTrue(fixture.recipe in refreshed.uiState.value.data.recipes)
        refreshed.recommendFromPantry(requireNotNull(fixture.demo.accounts.findUser())).join()
        assertTrue(fixture.recipe in refreshed.uiState.value.data.recipes)
    }

    @Test
    fun failedUnblockKeepsRowForRetry() = runTest(dispatcher) {
        fixture.blocked += fixture.recipe.recipeId
        vm.loadBlockedRecipes().join()
        fixture.removeBlock = { throw IOException("Offline") }
        vm.unblockRecipe(fixture.recipe.recipeId).join()
        assertEquals(
            fixture.recipe.recipeId,
            vm.uiState.value.data.blockedRecipes.single().recipeId
        )
        assertEquals(UiMessage.ERROR_UNBLOCK_RECIPE, vm.uiState.value.errorMessage)
        assertTrue(fixture.recipe.recipeId in fixture.blocked)
        fixture.removeBlock = { fixture.blocked -= it }
        vm.unblockRecipe(fixture.recipe.recipeId).join()
        assertTrue(vm.uiState.value.data.blockedRecipes.isEmpty())
        assertNull(vm.uiState.value.errorMessage)
    }

    @Test
    fun legacyBlockCanBeRemovedEvenWhenRecipeLookupFails() = runTest(dispatcher) {
        fixture.blocked += "removed-provider-recipe"
        fixture.recipeUnavailable = true
        vm.loadBlockedRecipes().join()
        assertEquals(
            "removed-provider-recipe",
            vm.uiState.value.data.blockedRecipes.single().recipeId
        )
        assertNull(vm.uiState.value.errorMessage)
        vm.unblockRecipe("removed-provider-recipe").join()
        assertTrue(fixture.blocked.isEmpty())
    }

    @Test
    fun storedTitlesDoNotRequireRecipeProviderAndListFailureCanRetry() = runTest(dispatcher) {
        fixture.recipeUnavailable = true
        fixture.loadBlocks = { throw IOException("Offline") }
        vm.loadBlockedRecipes().join()
        assertEquals(UiMessage.ERROR_LOAD_BLOCKED_RECIPES, vm.uiState.value.errorMessage)
        fixture.loadBlocks = {
            listOf(
                com.example.macronomocon.domain.model.BlockedRecipe("old-recipe", "Stored title")
            )
        }
        vm.loadBlockedRecipes().join()
        assertEquals("Stored title", vm.uiState.value.data.blockedRecipes.single().name)
        assertNull(vm.uiState.value.errorMessage)
    }
}
