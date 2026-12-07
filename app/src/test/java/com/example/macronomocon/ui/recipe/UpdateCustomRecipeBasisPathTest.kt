package com.example.macronomocon.ui.recipe

import com.example.macronomocon.domain.model.MealType
import com.example.macronomocon.ui.common.UiMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Basis path testing for RecipeViewModel.updateCustomRecipe (SRS 3.1.25 Edit recipe).
 *
 * Flow graph nodes (line numbers in RecipeViewModel.kt; E is the catch in
 * StateViewModel.action, StateViewModel.kt line 48):
 *   142   saved = repository.updateCustom(recipe): throws -> E, returns -> 143a
 *   143a  map: another recipe in allRecipes? false -> 144, true -> 143b
 *   143b  it.recipeId == saved.recipeId: false -> keep it, true -> use saved (back to 143a)
 *   144   allRecipes = replaced list
 *   146a  filter: another recipe in allRecipes? false -> S, true -> 146b
 *   146b  it.filters.matches(recipe): false -> drop, true -> keep (back to 146a)
 *   S     state updated with recipes and selectedRecipe = saved
 *   E     errorMessage = ERROR_SAVE_THIS_RECIPE, state otherwise unchanged
 * Cyclomatic complexity V(G) = 5 decision nodes + 1 = 6
 *
 * Independent paths:
 *   P1: 142 -> E
 *       -> p1_failedUpdateShowsErrorAndKeepsState
 *   P2: 142 -> 143a -> 144 -> 146a -> S
 *       -> p2_noLoadedRecipesOnlySelectsSaved
 *   P3: 142 -> 143a -> 143b(T) -> 143a -> 144 -> 146a -> 146b(T) -> 146a -> S
 *       -> p3_loadedRecipeIsReplacedAndStillListed
 *   P4: 142 -> 143a -> 143b(F) -> 143a -> 144 -> 146a -> 146b(T) -> 146a -> S
 *       -> p4_unlistedEditLeavesOtherRecipesUntouched
 *   P5: 142 -> 143a -> 143b(T) -> 143a -> 144 -> 146a -> 146b(F) -> 146a -> S
 *       -> p5_editThatNoLongerMatchesFiltersIsHiddenButSelected
 *   P6: 142 -> 143a -> 143b(T) -> 143a -> 143b(F) -> 143a -> 144
 *         -> 146a -> 146b(T) -> 146a -> 146b(T) -> 146a -> S
 *       -> p6_onlyTheEditedRecipeIsReplacedInALongerList
 */
@OptIn(ExperimentalCoroutinesApi::class)
class UpdateCustomRecipeBasisPathTest {
    private val dispatcher = StandardTestDispatcher()
    private val fixture = OwnedRecipeFixture()
    private val owned = fixture.owned
    private val other = owned.copy(
        recipeId = "7c4e2a1b-3d5f-4a6b-8c9d-0e1f2a3b4c5d",
        name = "Jam toast"
    )
    private val edited = CustomRecipeDraft.from(owned)
        .copy(title = "Cheese toast", steps = listOf("Toast the bread", "Add cheese"))
        .toRecipe(owned.recipeId, existing = owned)

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun p1_failedUpdateShowsErrorAndKeepsState() = runTest(dispatcher) {
        val vm = fixture.viewModel()
        vm.loadCustom().join()
        fixture.failWrites = true
        vm.updateCustomRecipe(edited).join()
        assertEquals(UiMessage.ERROR_SAVE_THIS_RECIPE, vm.uiState.value.errorMessage)
        assertEquals(listOf(owned), vm.uiState.value.data.recipes)
        assertNull(vm.uiState.value.data.selectedRecipe)
        assertFalse(vm.uiState.value.isLoading)
        assertEquals(owned, fixture.stored[owned.recipeId])
    }

    @Test
    fun p2_noLoadedRecipesOnlySelectsSaved() = runTest(dispatcher) {
        val vm = fixture.viewModel()
        vm.updateCustomRecipe(edited).join()
        assertNull(vm.uiState.value.errorMessage)
        assertTrue(vm.uiState.value.data.recipes.isEmpty())
        assertEquals(edited, vm.uiState.value.data.selectedRecipe)
        assertEquals(edited, fixture.stored[owned.recipeId])
    }

    @Test
    fun p3_loadedRecipeIsReplacedAndStillListed() = runTest(dispatcher) {
        val vm = fixture.viewModel()
        vm.loadCustom().join()
        vm.updateCustomRecipe(edited).join()
        assertNull(vm.uiState.value.errorMessage)
        assertEquals(listOf(edited), vm.uiState.value.data.recipes)
        assertEquals(edited, vm.uiState.value.data.selectedRecipe)
    }

    @Test
    fun p4_unlistedEditLeavesOtherRecipesUntouched() = runTest(dispatcher) {
        // The list was loaded before the owned recipe was visible, so it holds only another recipe.
        fixture.stored.clear()
        fixture.stored[other.recipeId] = other
        val vm = fixture.viewModel()
        vm.loadCustom().join()
        fixture.stored[owned.recipeId] = owned
        vm.updateCustomRecipe(edited).join()
        assertNull(vm.uiState.value.errorMessage)
        assertEquals(listOf(other), vm.uiState.value.data.recipes)
        assertEquals(edited, vm.uiState.value.data.selectedRecipe)
    }

    @Test
    fun p5_editThatNoLongerMatchesFiltersIsHiddenButSelected() = runTest(dispatcher) {
        val vm = fixture.viewModel()
        vm.loadCustom().join()
        vm.applyFilters(mealTypes = setOf(MealType.BREAKFAST))
        val lunch = edited.copy(mealType = MealType.LUNCH)
        vm.updateCustomRecipe(lunch).join()
        assertNull(vm.uiState.value.errorMessage)
        assertTrue(vm.uiState.value.data.recipes.isEmpty())
        assertEquals(lunch, vm.uiState.value.data.selectedRecipe)
    }

    @Test
    fun p6_onlyTheEditedRecipeIsReplacedInALongerList() = runTest(dispatcher) {
        fixture.stored[other.recipeId] = other
        val vm = fixture.viewModel()
        vm.loadCustom().join()
        vm.updateCustomRecipe(edited).join()
        assertNull(vm.uiState.value.errorMessage)
        assertEquals(listOf(edited, other), vm.uiState.value.data.recipes)
        assertEquals(edited, vm.uiState.value.data.selectedRecipe)
        assertEquals(other, fixture.stored[other.recipeId])
    }
}
