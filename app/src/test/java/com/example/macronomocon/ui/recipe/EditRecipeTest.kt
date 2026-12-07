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

/** SRS 3.1.25 Edit Recipe: updating an owned recipe through RecipeViewModel and RecipeRepository. */
@OptIn(ExperimentalCoroutinesApi::class)
class EditRecipeTest {
    private val dispatcher = StandardTestDispatcher()
    private val fixture = OwnedRecipeFixture()
    private val owned = fixture.owned
    private val edited = CustomRecipeDraft.from(owned)
        .copy(title = "Cheese toast", steps = listOf("Toast the bread", "Add cheese"))
        .toRecipe(owned.recipeId, existing = owned)

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private suspend fun openOwned(): RecipeViewModel = fixture.viewModel().also {
        it.loadCustom().join()
        it.loadRecipe(owned.recipeId).join()
    }

    @Test
    fun failedUpdateKeepsTheOriginalShownAndCanBeRetried() = runTest(dispatcher) {
        val vm = openOwned()
        fixture.failWrites = true
        vm.updateCustomRecipe(edited).join()
        assertEquals(UiMessage.ERROR_SAVE_THIS_RECIPE, vm.uiState.value.errorMessage)
        assertEquals(owned, vm.uiState.value.data.selectedRecipe)
        assertEquals(listOf(owned), vm.uiState.value.data.recipes)
        assertFalse(vm.uiState.value.isLoading)
        assertEquals(owned, fixture.stored[owned.recipeId])

        fixture.failWrites = false
        vm.updateCustomRecipe(edited).join()
        assertNull(vm.uiState.value.errorMessage)
        assertEquals(edited, vm.uiState.value.data.selectedRecipe)
        assertEquals(listOf(edited), vm.uiState.value.data.recipes)
        assertEquals(edited, fixture.stored[owned.recipeId])
    }

    @Test
    fun editedRecipeThatNoLongerMatchesFiltersLeavesTheListButStaysSelected() =
        runTest(dispatcher) {
            val vm = openOwned()
            vm.applyFilters(mealTypes = setOf(MealType.BREAKFAST))
            assertEquals(listOf(owned), vm.uiState.value.data.recipes)
            val lunch = edited.copy(mealType = MealType.LUNCH)
            vm.updateCustomRecipe(lunch).join()
            assertTrue(vm.uiState.value.data.recipes.isEmpty())
            assertEquals(lunch, vm.uiState.value.data.selectedRecipe)
            vm.applyFilters()
            assertEquals(listOf(lunch), vm.uiState.value.data.recipes)
        }

    @Test
    fun recipeThatIsNoLongerVisibleCannotBeUpdated() = runTest(dispatcher) {
        // Deleted, or owned by someone else and hidden by RLS: the update matches no row.
        val vm = openOwned()
        val missing = edited.copy(recipeId = "0d9e8f7a-6b5c-4d3e-9f2a-1b0c9d8e7f6a")
        vm.updateCustomRecipe(missing).join()
        assertEquals(UiMessage.ERROR_SAVE_THIS_RECIPE, vm.uiState.value.errorMessage)
        assertEquals(owned, vm.uiState.value.data.selectedRecipe)
        assertFalse(missing.recipeId in fixture.stored)
    }

    @Test
    fun repositoryRejectsIncompleteEditsBeforeStorage() = runTest {
        for (incomplete in listOf(
            edited.copy(name = " "),
            edited.copy(instructions = emptyList()),
            edited.copy(instructions = listOf("Toast", "")),
            edited.copy(requirements = emptyList())
        )) {
            val failure = runCatching { fixture.repository.updateCustom(incomplete) }
            assertTrue(failure.exceptionOrNull() is IllegalArgumentException)
        }
        assertTrue(fixture.updated.isEmpty())
        assertEquals(owned, fixture.stored[owned.recipeId])
    }

    @Test
    fun providerRecipeIsRejectedBeforeStorage() = runTest(dispatcher) {
        val vm = openOwned()
        val provider = edited.copy(recipeId = "716429")
        // Storage would accept this row, so only the client-side ownership guard can stop it.
        fixture.stored[provider.recipeId] = provider.copy(name = "Provider toast")
        vm.updateCustomRecipe(provider).join()
        assertEquals(UiMessage.ERROR_SAVE_THIS_RECIPE, vm.uiState.value.errorMessage)
        assertTrue(fixture.updated.isEmpty())
        assertEquals("Provider toast", fixture.stored[provider.recipeId]?.name)
    }
}
