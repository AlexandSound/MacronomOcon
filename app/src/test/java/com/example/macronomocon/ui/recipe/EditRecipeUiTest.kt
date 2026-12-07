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
import com.example.macronomocon.domain.model.User
import com.example.macronomocon.ui.account.CommentState
import com.example.macronomocon.ui.common.ViewState
import com.example.macronomocon.ui.screens.CustomRecipeEditorDialog
import com.example.macronomocon.ui.screens.RecipeDetailScreen
import com.example.macronomocon.ui.theme.MacronomOconTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** SRS 3.1.25 Edit Recipe: owner-only actions on the detail screen and the editor in edit mode. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class EditRecipeUiTest {
    @get:Rule
    val compose = createComposeRule()
    private val owned = OwnedRecipeFixture().owned
    private val editor = CustomRecipeEditorViewModel()
    private val saved = mutableListOf<Recipe>()
    private var edits = 0
    private var deletes = 0
    private var dismissed = false

    private fun showDetail(owner: Boolean, busy: Boolean = false) {
        compose.setContent {
            MacronomOconTheme {
                RecipeDetailScreen(
                    recipe = owned, pantry = emptyList(), user = User("me", "me@example.com", "Me"),
                    comments = ViewState(CommentState()), busy = busy,
                    onFavorite = {}, onBlock = {}, onCook = {}, onPublish = { false },
                    onLike = {}, onDelete = {}, onDismissError = {},
                    onEditRecipe = if (owner) ({ edits++ }) else null,
                    onDeleteRecipe = if (owner) ({ deletes++ }) else null
                )
            }
        }
    }

    private fun showEditor() {
        compose.setContent {
            MacronomOconTheme {
                CustomRecipeEditorDialog(
                    owned,
                    ViewState(RecipeState()),
                    emptyList(),
                    onSave = {
                        saved += it
                        true
                    },
                    onDismissError = {},
                    onDismiss = { dismissed = true },
                    editor = editor
                )
            }
        }
    }

    @Test
    fun ownerSeesEditAndDeleteAndEditOpensTheEditor() {
        showDetail(owner = true)
        compose.onNodeWithText("Delete recipe").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Edit").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(1, edits)
            assertEquals(0, deletes)
        }
    }

    @Test
    fun recipesTheUserDoesNotOwnHaveNoOwnerActions() {
        showDetail(owner = false)
        compose.onNodeWithText("Edit").assertDoesNotExist()
        compose.onNodeWithText("Delete recipe").assertDoesNotExist()
    }

    @Test
    fun deleteAsksForConfirmationFirst() {
        showDetail(owner = true)
        compose.onNodeWithText("Delete recipe").performScrollTo().performClick()
        compose.onNodeWithText("Delete this recipe?").assertIsDisplayed()
        compose.runOnIdle { assertEquals(0, deletes) }
        compose.onNodeWithText("Delete").performClick()
        compose.runOnIdle { assertEquals(1, deletes) }
    }

    @Test
    fun ownerActionsAreDisabledWhileBusy() {
        showDetail(owner = true, busy = true)
        compose.onNodeWithText("Edit").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Delete recipe").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun cancellingAnEditSavesNothing() {
        showEditor()
        compose.onNodeWithText("Toast").performTextReplacement("Cheese toast")
        compose.onNodeWithText("Cancel").performScrollTo().performClick()
        compose.runOnIdle {
            assertTrue(saved.isEmpty())
            assertTrue(dismissed)
            assertFalse(editor.uiState.value.active)
        }
    }

    @Test
    fun clearingTheTitleShowsAnErrorAndDoesNotSave() {
        showEditor()
        compose.onNodeWithText("Toast").performTextReplacement("")
        compose.onNodeWithText("Save recipe").performScrollTo().performClick()
        compose.onNodeWithText("Enter a title of up to 200 characters.").performScrollTo()
            .assertIsDisplayed()
        compose.runOnIdle {
            assertTrue(saved.isEmpty())
            assertFalse(dismissed)
        }
    }

    @Test
    fun savedEditKeepsTheRecipeIdAndCloses() {
        showEditor()
        compose.onNodeWithText("Toast").performTextReplacement("Cheese toast")
        compose.onNodeWithText("Save recipe").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(owned.recipeId, saved.single().recipeId)
            assertEquals("Cheese toast", saved.single().name)
            assertEquals(
                owned.requirements.map { it.ingredient.ingredientId },
                saved.single().requirements.map { it.ingredient.ingredientId }
            )
            assertTrue(dismissed)
        }
    }
}
