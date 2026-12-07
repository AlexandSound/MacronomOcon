package com.example.macronomocon.ui.recipe

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.example.macronomocon.domain.model.Difficulty
import com.example.macronomocon.domain.model.Ingredient
import com.example.macronomocon.domain.model.MealType
import com.example.macronomocon.domain.model.PantryItem
import com.example.macronomocon.domain.model.Recipe
import com.example.macronomocon.domain.model.RecipeIngredient
import com.example.macronomocon.domain.model.User
import com.example.macronomocon.ui.account.CommentState
import com.example.macronomocon.ui.common.ViewState
import com.example.macronomocon.ui.screens.RecipeDetailScreen
import com.example.macronomocon.ui.theme.MacronomOconTheme
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** "Mark Recipe as Cooked": the detail screen's gate and confirmation dialog. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class MarkRecipeAsCookedUiTest {
    @get:Rule
    val compose = createComposeRule()
    private val rice = Ingredient("rice", "Rice")
    private val recipe = Recipe(
        "716429", "Rice bowl", listOf("Cook the rice"), 5, 10, Difficulty.EASY, MealType.DINNER,
        "", emptyList(), listOf(RecipeIngredient(rice, 100.0, "g"))
    )
    private val enough = listOf(PantryItem(rice, 150.0, "g", LocalDate.now().plusDays(3)))
    private val missingStock =
        "Add the required quantities to your pantry before recording this meal."
    private var cooked = 0

    private fun show(pantry: List<PantryItem>, busy: Boolean = false) {
        compose.setContent {
            MacronomOconTheme {
                RecipeDetailScreen(
                    recipe = recipe, pantry = pantry, user = User("me", "me@example.com", "Me"),
                    comments = ViewState(CommentState()), busy = busy,
                    onFavorite = {}, onBlock = {}, onCook = { cooked++ },
                    onPublish = { false }, onLike = {}, onDelete = {}, onDismissError = {}
                )
            }
        }
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("I cooked this"))
    }

    @Test
    fun shortStockDisablesTheButtonAndExplainsWhy() {
        show(listOf(enough.single().copy(quantity = 99.0)))
        compose.onNodeWithText("I cooked this").assertIsNotEnabled()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(missingStock))
        compose.onNodeWithText(missingStock).assertIsDisplayed()
    }

    @Test
    fun expiredStockDoesNotCount() {
        show(listOf(enough.single().copy(expirationDate = LocalDate.now().minusDays(1))))
        compose.onNodeWithText("I cooked this").assertIsNotEnabled()
    }

    @Test
    fun confirmingRecordsTheMealExactlyOnce() {
        show(enough)
        compose.onNodeWithText(missingStock).assertDoesNotExist()
        compose.onNodeWithText("I cooked this").assertIsEnabled().performClick()
        compose.onNodeWithText("Record this meal?").assertIsDisplayed()
        compose.runOnIdle { assertEquals(0, cooked) }
        compose.onNodeWithText("Record meal").performClick()
        compose.onNodeWithText("Record this meal?").assertDoesNotExist()
        compose.runOnIdle { assertEquals(1, cooked) }
    }

    @Test
    fun cancellingTheDialogRecordsNothing() {
        show(enough)
        compose.onNodeWithText("I cooked this").performClick()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Record this meal?").assertDoesNotExist()
        compose.runOnIdle { assertEquals(0, cooked) }
    }

    @Test
    fun busyScreenDisablesTheButton() {
        show(enough, busy = true)
        compose.onNodeWithText("I cooked this").assertIsNotEnabled()
    }
}
