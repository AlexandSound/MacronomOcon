package com.example.macronomocon.ui.recipe

import com.example.macronomocon.domain.model.Ingredient
import com.example.macronomocon.domain.model.Recipe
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

/** SRS 3.1.24 Create Custom Recipe: saving through RecipeViewModel and RecipeRepository. */
@OptIn(ExperimentalCoroutinesApi::class)
class CreateCustomRecipeTest {
    private val dispatcher = StandardTestDispatcher()
    private val fixture = OwnedRecipeFixture()
    private val rice = Ingredient("rice", "Rice")
    private val draft = CustomRecipeDraft(
        title = "My rice",
        ingredients = listOf(IngredientDraft("Rice", "100", "g")),
        steps = listOf("Cook the rice")
    )
    private val newRecipe: Recipe = draft.toRecipe("", listOf(rice))

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun failedSaveReportsErrorKeepsSelectionAndCanBeRetried() = runTest(dispatcher) {
        val vm = fixture.viewModel()
        vm.loadRecipe(fixture.owned.recipeId).join()
        fixture.failWrites = true
        vm.saveCustomRecipe(newRecipe).join()
        assertEquals(UiMessage.ERROR_SAVE_THIS_RECIPE, vm.uiState.value.errorMessage)
        assertFalse(vm.uiState.value.isLoading)
        assertEquals(fixture.owned, vm.uiState.value.data.selectedRecipe)
        assertTrue(fixture.inserted.isEmpty())

        fixture.failWrites = false
        vm.saveCustomRecipe(newRecipe).join()
        assertNull(vm.uiState.value.errorMessage)
        val saved = vm.uiState.value.data.selectedRecipe
        assertEquals(fixture.newId, saved?.recipeId)
        assertEquals("My rice", saved?.name)
        assertEquals(listOf(newRecipe), fixture.inserted)
    }

    @Test
    fun savedRecipeIsListedInMyRecipes() = runTest(dispatcher) {
        val vm = fixture.viewModel()
        vm.saveCustomRecipe(newRecipe).join()
        vm.loadCustom().join()
        assertTrue(vm.uiState.value.data.recipes.any { it.recipeId == fixture.newId })
    }

    @Test
    fun incompleteRecipeIsRejectedWithoutBackendCall() = runTest(dispatcher) {
        val vm = fixture.viewModel()
        for (incomplete in listOf(
            newRecipe.copy(name = " "),
            newRecipe.copy(instructions = emptyList()),
            newRecipe.copy(instructions = listOf("Cook", " ")),
            newRecipe.copy(requirements = emptyList())
        )) {
            vm.saveCustomRecipe(incomplete).join()
            assertEquals(UiMessage.ERROR_SAVE_THIS_RECIPE, vm.uiState.value.errorMessage)
            assertNull(vm.uiState.value.data.selectedRecipe)
        }
        assertTrue(fixture.inserted.isEmpty())
    }

    @Test
    fun repositoryChecksEveryRequiredFieldBeforeInsert() = runTest {
        for (incomplete in listOf(
            newRecipe.copy(name = ""),
            newRecipe.copy(instructions = emptyList()),
            newRecipe.copy(instructions = listOf("")),
            newRecipe.copy(requirements = emptyList())
        )) {
            val failure = runCatching { fixture.repository.saveCustom(incomplete) }
            assertTrue(failure.exceptionOrNull() is IllegalArgumentException)
        }
        assertTrue(fixture.inserted.isEmpty())
        // A new recipe has no ID until the backend assigns one.
        assertEquals(fixture.newId, fixture.repository.saveCustom(newRecipe).recipeId)
        assertEquals("", fixture.inserted.single().recipeId)
    }
}
