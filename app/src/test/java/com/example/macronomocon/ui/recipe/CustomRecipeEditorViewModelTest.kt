package com.example.macronomocon.ui.recipe

import com.example.macronomocon.domain.model.Difficulty
import com.example.macronomocon.domain.model.Ingredient
import com.example.macronomocon.domain.model.MealType
import com.example.macronomocon.domain.model.Recipe
import com.example.macronomocon.domain.model.RecipeIngredient
import org.junit.Assert.*
import org.junit.Test

class CustomRecipeEditorViewModelTest {
    private val vm = CustomRecipeEditorViewModel()
    private val custom = Recipe(
        "3f2b8c1e-6a4d-4e0f-9b7a-2c5d8e1f0a3b", "Toast", listOf("Toast the bread"), 1, 3,
        Difficulty.EASY, MealType.BREAKFAST, "", listOf("Toaster"),
        listOf(RecipeIngredient(Ingredient("18064", "bread"), 2.0, "slice"))
    )

    private fun fillValid() = vm.edit {
        it.copy(title = "Rice")
            .updateIngredient(0, IngredientDraft("Rice", "100", "g"))
            .updateStep(0, "Cook")
    }

    @Test
    fun errorsAppearOnlyAfterSubmitAndUpdateWhileCorrecting() {
        vm.start()
        vm.edit { it.copy(title = "") }
        assertTrue(vm.uiState.value.errors.isEmpty)
        assertNull(vm.submit())
        assertTrue(DraftField.TITLE in vm.uiState.value.errors.fields)
        vm.edit { it.copy(title = "Rice") }
        assertFalse(DraftField.TITLE in vm.uiState.value.errors.fields)
        assertTrue(DraftField.STEPS in vm.uiState.value.errors.fields)
    }

    @Test
    fun validNewRecipeHasNoIdAndUsesPantryIngredientIds() {
        vm.start()
        assertTrue(vm.uiState.value.isNew)
        assertTrue(vm.isEditing(null))
        fillValid()
        val recipe = requireNotNull(vm.submit(listOf(Ingredient("20444", "rice"))))
        assertEquals("", recipe.recipeId)
        assertEquals("20444", recipe.requirements.single().ingredient.ingredientId)
        assertTrue(vm.uiState.value.errors.isEmpty)
    }

    @Test
    fun editingStartsFromTheOwnedRecipeAndKeepsItsId() {
        vm.start(custom)
        assertFalse(vm.uiState.value.isNew)
        assertTrue(vm.isEditing(custom.recipeId))
        assertFalse(vm.isEditing(null))
        assertEquals("Toast", vm.uiState.value.draft.title)
        assertEquals("1", vm.uiState.value.draft.prepMinutes)
        vm.edit { it.copy(title = "Better toast", servings = "1") }
        val edited = requireNotNull(vm.submit())
        assertEquals(custom.recipeId, edited.recipeId)
        assertEquals("Better toast", edited.name)
        assertEquals(1, edited.servings)
        assertEquals(custom.requirements, edited.requirements)
    }

    @Test
    fun providerRecipesCannotBeEdited() {
        val provider = custom.copy(recipeId = "716429")
        assertTrue(runCatching { vm.start(provider) }.exceptionOrNull() is IllegalArgumentException)
        assertFalse(vm.uiState.value.active)
    }

    @Test
    fun resetClearsTheDraftSoTheNextFormStartsEmpty() {
        vm.start()
        fillValid()
        vm.reset()
        assertFalse(vm.uiState.value.active)
        assertFalse(vm.isEditing(null))
        vm.start()
        assertEquals(CustomRecipeDraft(), vm.uiState.value.draft)
    }
}
