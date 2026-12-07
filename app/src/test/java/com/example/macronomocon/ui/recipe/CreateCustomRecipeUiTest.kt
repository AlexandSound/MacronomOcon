package com.example.macronomocon.ui.recipe

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.example.macronomocon.domain.model.Recipe
import com.example.macronomocon.ui.common.UiMessage
import com.example.macronomocon.ui.common.ViewState
import com.example.macronomocon.ui.screens.CustomRecipeEditorDialog
import com.example.macronomocon.ui.theme.MacronomOconTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** SRS 3.1.24 Create Custom Recipe: the editor dialog in create mode. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class CreateCustomRecipeUiTest {
    @get:Rule
    val compose = createComposeRule()
    private val editor = CustomRecipeEditorViewModel()
    private val saved = mutableListOf<Recipe>()
    private var dismissed = false
    private var errorsDismissed = 0

    private fun show(
        state: ViewState<RecipeState> = ViewState(RecipeState()),
        accept: Boolean = true
    ) {
        compose.setContent {
            MacronomOconTheme {
                CustomRecipeEditorDialog(
                    null,
                    state,
                    emptyList(),
                    onSave = {
                        saved += it
                        accept
                    },
                    onDismissError = { errorsDismissed++ },
                    onDismiss = { dismissed = true },
                    editor = editor
                )
            }
        }
    }

    private fun fillValidForm() {
        compose.onNodeWithText("Title").performTextReplacement("Pancakes")
        compose.onNodeWithText("Ingredient").performScrollTo().performTextReplacement("Flour")
        compose.onNodeWithText("Amount").performScrollTo().performTextReplacement("200")
        compose.onNodeWithText("Unit").performScrollTo().performTextReplacement("g")
        compose.onNodeWithText("Step 1").performScrollTo().performTextReplacement("Mix and fry")
    }

    @Test
    fun formOpensEmptyInCreateMode() {
        show()
        compose.onNodeWithText("New recipe").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(CustomRecipeDraft(), editor.uiState.value.draft)
            assertTrue(editor.isEditing(null))
        }
    }

    @Test
    fun partlyFilledIngredientRowShowsRowErrorAndDoesNotSave() {
        show()
        compose.onNodeWithText("Title").performTextReplacement("Pancakes")
        compose.onNodeWithText("Ingredient").performScrollTo().performTextReplacement("Flour")
        compose.onNodeWithText("Step 1").performScrollTo().performTextReplacement("Mix")
        compose.onNodeWithText("Save recipe").performScrollTo().performClick()
        compose.onNodeWithText(
            "Enter a name, an amount above 0 and a unit (up to 30 characters), or remove this row."
        ).performScrollTo().assertIsDisplayed()
        compose.runOnIdle {
            assertTrue(saved.isEmpty())
            assertFalse(dismissed)
        }
    }

    @Test
    fun failedCreateKeepsTheFormAndDraftOpenForRetry() {
        show(accept = false)
        fillValidForm()
        compose.onNodeWithText("Save recipe").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals("Pancakes", saved.single().name)
            assertFalse(dismissed)
            assertTrue(editor.uiState.value.active)
            assertEquals("Pancakes", editor.uiState.value.draft.title)
        }
    }

    @Test
    fun cancelDiscardsTheDraftWithoutSaving() {
        show()
        fillValidForm()
        compose.onNodeWithText("Cancel").performScrollTo().performClick()
        compose.runOnIdle {
            assertTrue(saved.isEmpty())
            assertTrue(dismissed)
            assertFalse(editor.uiState.value.active)
            assertEquals(CustomRecipeDraft(), editor.uiState.value.draft)
        }
    }

    @Test
    fun savingDisablesSaveAndCancel() {
        show(ViewState(RecipeState(), isLoading = true))
        compose.onNodeWithText("Save recipe").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Cancel").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun saveErrorIsShownAndCanBeDismissed() {
        show(ViewState(RecipeState(), errorMessage = UiMessage.ERROR_SAVE_THIS_RECIPE))
        compose.onNodeWithText("Unable to save this recipe").assertIsDisplayed()
        compose.onNodeWithText("Dismiss").performClick()
        compose.runOnIdle { assertEquals(1, errorsDismissed) }
    }
}
