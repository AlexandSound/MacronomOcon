package com.example.macronomocon.ui.recipe

import com.example.macronomocon.domain.model.BlockedRecipe
import com.example.macronomocon.domain.model.Difficulty
import com.example.macronomocon.domain.model.MealType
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
    private val filterFixture = RecipeFilterFixture()
    private val filterVm = RecipeViewModel(filterFixture.repository)
    private val blockFixture = RecipeBlockFixture()
    private val blockVm = RecipeViewModel(blockFixture.repository)
    private fun ids() = filterVm.uiState.value.data.recipes.map { it.recipeId }

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun multipleSelectionsUseOrWithinCategoriesAndAndAcrossCategories() = runTest(dispatcher) {
        filterVm.search("Dish").join()
        filterVm.applyFilters(
            setOf(MealType.LUNCH, MealType.DINNER),
            setOf(Difficulty.EASY, Difficulty.MEDIUM),
            60
        )
        assertEquals(listOf("lunch"), ids())
        filterVm.applyFilters(
            setOf(MealType.LUNCH, MealType.DINNER),
            setOf(Difficulty.MEDIUM, Difficulty.HARD)
        )
        assertEquals(listOf("lunch", "dinner"), ids())
    }

    @Test
    fun timeLimitIsInclusiveAndIncludesBothPrepAndCookTime() = runTest(dispatcher) {
        filterFixture.load = { listOf(filterFixture.breakfast, filterFixture.lunch, filterFixture.snack) }
        filterVm.search("Dish").join()
        filterVm.applyFilters(maxMinutes = 20)
        assertEquals(listOf("breakfast", "snack"), ids())
        filterVm.applyFilters(maxMinutes = 19)
        assertEquals(listOf("snack"), ids())
    }

    @Test
    fun onlyActiveCategoriesExcludeMissingInformation() = runTest(dispatcher) {
        filterVm.search("Dish").join()
        filterVm.applyFilters()
        assertEquals(filterFixture.recipes, filterVm.uiState.value.data.recipes)
        filterVm.applyFilters(mealTypes = setOf(MealType.BREAKFAST))
        assertFalse("no-meal" in ids())
        assertTrue("no-time" in ids())
        filterVm.applyFilters(difficulties = setOf(Difficulty.EASY))
        assertFalse("no-difficulty" in ids())
        assertFalse("no-time" in ids())
        assertTrue("no-meal" in ids())
        filterVm.applyFilters(maxMinutes = 100)
        assertFalse("no-time" in ids())
        assertFalse("partial-time" in ids())
        assertTrue("no-difficulty" in ids())
    }

    @Test
    fun clearRestoresOriginalOrderAndDoesNotFilterAnAlreadyFilteredList() = runTest(dispatcher) {
        filterVm.search("Dish").join()
        filterVm.applyFilters(mealTypes = setOf(MealType.LUNCH))
        assertEquals(listOf("lunch"), ids())
        filterVm.applyFilters(mealTypes = setOf(MealType.DINNER))
        assertEquals(listOf("dinner"), ids())
        filterVm.applyFilters()
        assertEquals(filterFixture.recipes, filterVm.uiState.value.data.recipes)
        assertFalse(filterVm.uiState.value.data.filters.isActive)
    }

    @Test
    fun noMatchProducesEmptyListAndInvalidLimitsDoNotChangeState() = runTest(dispatcher) {
        filterVm.search("Dish").join()
        filterVm.applyFilters(maxMinutes = 1)
        assertTrue(ids().isEmpty())
        val before = filterVm.uiState.value.data
        for (limit in listOf(0, -1)) {
            assertTrue(
                runCatching {
                    filterVm.applyFilters(maxMinutes = limit)
                }.exceptionOrNull() is IllegalArgumentException
            )
            assertEquals(before, filterVm.uiState.value.data)
        }
    }

    @Test
    fun refreshSearchSavedAndCustomLoadsKeepActiveFilters() = runTest(dispatcher) {
        filterVm.applyFilters(mealTypes = setOf(MealType.LUNCH))
        filterVm.search("Dish").join()
        assertEquals(listOf("lunch"), ids())
        filterVm.findRecipes(listOf(filterFixture.ingredient)).join()
        assertEquals(listOf("lunch"), ids())
        filterVm.recommendFromPantry(requireNotNull(filterFixture.demo.accounts.findUser())).join()
        assertEquals(listOf("lunch"), ids())
        filterVm.loadSaved(setOf("breakfast", "lunch")).join()
        assertEquals(listOf("lunch"), ids())
        filterVm.loadCustom().join()
        assertEquals(listOf("lunch"), ids())
    }

    @Test
    fun filterChangedWhileRequestIsPendingAppliesToIncomingResults() = runTest(dispatcher) {
        val response = CompletableDeferred<Unit>()
        filterFixture.load = {
            response.await()
            filterFixture.recipes
        }
        val request = filterVm.search("Dish")
        runCurrent()
        filterVm.applyFilters(mealTypes = setOf(MealType.DINNER))
        response.complete(Unit)
        request.join()
        assertEquals(listOf("dinner"), ids())
    }

    @Test
    fun callerCannotMutateTheActiveSelections() = runTest(dispatcher) {
        filterVm.search("Dish").join()
        val meals = mutableSetOf(MealType.LUNCH)
        filterVm.applyFilters(mealTypes = meals)
        meals += MealType.DINNER
        filterVm.search("Dish").join()
        assertEquals(listOf("lunch"), ids())
    }

    @Test
    fun savedBlockRemovesDetailAndStaysExcludedAfterFilteringAndReload() = runTest(dispatcher) {
        blockVm.search("rice").join()
        blockVm.loadRecipe(blockFixture.recipe.recipeId).join()
        blockVm.blockRecipe(blockFixture.recipe).join()
        assertEquals(setOf(blockFixture.recipe.recipeId), blockFixture.blocked)
        assertNull(blockVm.uiState.value.data.selectedRecipe)
        assertEquals(listOf(blockFixture.other), blockVm.uiState.value.data.recipes)
        blockVm.applyFilters()
        assertEquals(listOf(blockFixture.other), blockVm.uiState.value.data.recipes)

        // Fresh ViewModels must consult storage, not rely on the old screen's filtered list.
        val reloaded = RecipeViewModel(blockFixture.repository)
        reloaded.search("rice").join()
        assertEquals(listOf(blockFixture.other), reloaded.uiState.value.data.recipes)
        reloaded.recommendFromPantry(requireNotNull(blockFixture.demo.accounts.findUser())).join()
        assertEquals(listOf(blockFixture.other), reloaded.uiState.value.data.recipes)
    }

    @Test
    fun failedBlockKeepsRecipeAndReportsErrorThenAllowsRetry() = runTest(dispatcher) {
        blockVm.search("rice").join()
        blockVm.loadRecipe(blockFixture.recipe.recipeId).join()
        val before = blockVm.uiState.value.data
        blockFixture.saveBlock = { throw IOException("Offline") }
        blockVm.blockRecipe(blockFixture.recipe).join()
        assertEquals(before, blockVm.uiState.value.data)
        assertTrue(blockFixture.blocked.isEmpty())
        assertEquals(UiMessage.ERROR_BLOCK_THIS_RECIPE, blockVm.uiState.value.errorMessage)
        assertFalse(blockVm.uiState.value.isLoading)
        blockFixture.saveBlock = { blockFixture.blocked += it }
        blockVm.blockRecipe(blockFixture.recipe).join()
        assertNull(blockVm.uiState.value.errorMessage)
        assertNull(blockVm.uiState.value.data.selectedRecipe)
    }

    @Test
    fun pendingBlockDoesNotHideRecipeBeforeTheSaveCompletes() = runTest(dispatcher) {
        blockVm.search("rice").join()
        blockVm.loadRecipe(blockFixture.recipe.recipeId).join()
        val save = CompletableDeferred<Unit>()
        blockFixture.saveBlock = {
            save.await()
            blockFixture.blocked += it
        }
        val job = blockVm.blockRecipe(blockFixture.recipe)
        runCurrent()
        assertTrue(blockVm.uiState.value.isLoading)
        assertEquals(blockFixture.recipe, blockVm.uiState.value.data.selectedRecipe)
        assertEquals(2, blockVm.uiState.value.data.recipes.size)
        save.complete(Unit)
        job.join()
        assertFalse(blockVm.uiState.value.isLoading)
        assertNull(blockVm.uiState.value.data.selectedRecipe)
    }

    @Test
    fun blockedListLoadsNamesAndUnblockRestoresSearchAndRecommendations() = runTest(dispatcher) {
        blockFixture.blocked += blockFixture.recipe.recipeId
        blockVm.loadBlockedRecipes().join()
        assertEquals(blockFixture.recipe.name, blockVm.uiState.value.data.blockedRecipes.single().name)
        blockVm.unblockRecipe(blockFixture.recipe.recipeId).join()
        assertTrue(blockVm.uiState.value.data.blockedRecipes.isEmpty())
        assertTrue(blockFixture.blocked.isEmpty())
        val refreshed = RecipeViewModel(blockFixture.repository)
        refreshed.search("rice").join()
        assertTrue(blockFixture.recipe in refreshed.uiState.value.data.recipes)
        refreshed.recommendFromPantry(requireNotNull(blockFixture.demo.accounts.findUser())).join()
        assertTrue(blockFixture.recipe in refreshed.uiState.value.data.recipes)
    }

    @Test
    fun failedUnblockKeepsRowForRetry() = runTest(dispatcher) {
        blockFixture.blocked += blockFixture.recipe.recipeId
        blockVm.loadBlockedRecipes().join()
        blockFixture.removeBlock = { throw IOException("Offline") }
        blockVm.unblockRecipe(blockFixture.recipe.recipeId).join()
        assertEquals(
            blockFixture.recipe.recipeId,
            blockVm.uiState.value.data.blockedRecipes.single().recipeId
        )
        assertEquals(UiMessage.ERROR_UNBLOCK_RECIPE, blockVm.uiState.value.errorMessage)
        assertTrue(blockFixture.recipe.recipeId in blockFixture.blocked)
        blockFixture.removeBlock = { blockFixture.blocked -= it }
        blockVm.unblockRecipe(blockFixture.recipe.recipeId).join()
        assertTrue(blockVm.uiState.value.data.blockedRecipes.isEmpty())
        assertNull(blockVm.uiState.value.errorMessage)
    }

    @Test
    fun legacyBlockCanBeRemovedEvenWhenRecipeLookupFails() = runTest(dispatcher) {
        blockFixture.blocked += "removed-provider-recipe"
        blockFixture.recipeUnavailable = true
        blockVm.loadBlockedRecipes().join()
        assertEquals(
            "removed-provider-recipe",
            blockVm.uiState.value.data.blockedRecipes.single().recipeId
        )
        assertNull(blockVm.uiState.value.errorMessage)
        blockVm.unblockRecipe("removed-provider-recipe").join()
        assertTrue(blockFixture.blocked.isEmpty())
    }

    @Test
    fun storedTitlesDoNotRequireRecipeProviderAndListFailureCanRetry() = runTest(dispatcher) {
        blockFixture.recipeUnavailable = true
        blockFixture.loadBlocks = { throw IOException("Offline") }
        blockVm.loadBlockedRecipes().join()
        assertEquals(UiMessage.ERROR_LOAD_BLOCKED_RECIPES, blockVm.uiState.value.errorMessage)
        blockFixture.loadBlocks = {
            listOf(
                BlockedRecipe("old-recipe", "Stored title")
            )
        }
        blockVm.loadBlockedRecipes().join()
        assertEquals("Stored title", blockVm.uiState.value.data.blockedRecipes.single().name)
        assertNull(blockVm.uiState.value.errorMessage)
    }
}
