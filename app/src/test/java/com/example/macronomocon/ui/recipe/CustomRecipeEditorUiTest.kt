package com.example.macronomocon.ui.recipe

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.example.macronomocon.domain.model.Difficulty
import com.example.macronomocon.domain.model.Ingredient
import com.example.macronomocon.domain.model.MealType
import com.example.macronomocon.domain.model.Recipe
import com.example.macronomocon.domain.model.RecipeIngredient
import com.example.macronomocon.ui.common.ViewState
import com.example.macronomocon.ui.screens.CustomRecipeEditorDialog
import com.example.macronomocon.ui.theme.MacronomOconTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class CustomRecipeEditorUiTest {
    @get:Rule
    val compose = createComposeRule()
    private val editor = CustomRecipeEditorViewModel()
    private val saved = mutableListOf<Recipe>()
    private var dismissed = false

    private fun show(recipe: Recipe? = null, accept: Boolean = true) {
        compose.setContent {
            MacronomOconTheme {
                CustomRecipeEditorDialog(
                    recipe,
                    ViewState(RecipeState()),
                    emptyList(),
                    onSave = {
                        saved += it
                        accept
                    },
                    onDismissError = {},
                    onDismiss = { dismissed = true },
                    editor = editor
                )
            }
        }
    }

    @Test
    fun invalidFormShowsErrorsAndDoesNotSave() {
        show()
        compose.onNodeWithText("Save recipe").performScrollTo().performClick()
        compose.onNodeWithText("Enter a title of up to 200 characters.").performScrollTo()
        compose.onNodeWithText("Add at least one ingredient.").performScrollTo()
        compose.onNodeWithText("Add at least one step.").performScrollTo()
        compose.runOnIdle {
            assertTrue(saved.isEmpty())
            assertFalse(dismissed)
        }
    }

    @Test
    fun completedFormSavesNewRecipeAndCloses() {
        show()
        compose.onNodeWithText("Title").performTextReplacement("Pancakes")
        compose.onNodeWithText("Breakfast").performScrollTo().performClick()
        compose.onNodeWithText("Ingredient").performScrollTo().performTextReplacement("Flour")
        compose.onNodeWithText("Amount").performScrollTo().performTextReplacement("200")
        compose.onNodeWithText("Unit").performScrollTo().performTextReplacement("g")
        compose.onNodeWithText("Step 1").performScrollTo().performTextReplacement("Mix and fry")
        compose.onNodeWithText("Save recipe").performScrollTo().performClick()
        compose.runOnIdle {
            val recipe = saved.single()
            assertEquals("", recipe.recipeId)
            assertEquals("Pancakes", recipe.name)
            assertEquals(MealType.BREAKFAST, recipe.mealType)
            assertEquals(listOf("Mix and fry"), recipe.instructions)
            assertEquals(200.0, recipe.requirements.single().quantity, 0.0)
            assertTrue(dismissed)
            assertFalse(editor.uiState.value.active)
        }
    }

    @Test
    fun editingPrefillsOwnedRecipeAndKeepsFormOpenWhenSaveFails() {
        val custom = Recipe(
            "3f2b8c1e-6a4d-4e0f-9b7a-2c5d8e1f0a3b", "Toast", listOf("Toast the bread"), 1, 3,
            Difficulty.EASY, MealType.BREAKFAST, "", emptyList(),
            listOf(RecipeIngredient(Ingredient("18064", "bread"), 2.0, "slice"))
        )
        show(custom, accept = false)
        compose.onNodeWithText("Edit recipe").assertExists()
        compose.onNodeWithText("Toast").performTextReplacement("Cheese toast")
        compose.onNodeWithContentDescription("Remove step 1").performScrollTo().performClick()
        compose.onNodeWithText("Step 1").performScrollTo().performTextReplacement("Grill")
        compose.onNodeWithText("Save recipe").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(custom.recipeId, saved.single().recipeId)
            assertEquals("Cheese toast", saved.single().name)
            assertEquals(listOf("Grill"), saved.single().instructions)
            assertFalse(dismissed)
            assertTrue(editor.uiState.value.active)
        }
    }
}
