package com.example.macronomocon.ui.recipe

import android.app.Application
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import com.example.macronomocon.ui.MacronomoconApp
import com.example.macronomocon.ui.common.ViewState
import com.example.macronomocon.ui.pantry.PantryState
import com.example.macronomocon.ui.screens.PantryScreen
import com.example.macronomocon.ui.screens.RecipeFilter
import com.example.macronomocon.ui.screens.RecipesScreen
import com.example.macronomocon.ui.theme.MacronomOconTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class RecommendFromSelectedUiTest {
    @get:Rule
    val compose = createComposeRule()
    private val fixture = RecommendFromSelectedFixture()
    private val findRecipes = "Find recipes with selected ingredients"

    private fun select(name: String) {
        // Pantry rows are lazy, so bring the row into composition before finding its checkbox.
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(name))
        compose.onNode(isToggleable() and hasAnySibling(hasText(name)))
            .performScrollTo()
            .performClick()
    }

    @Test
    fun findRecipesSendsSelectedIdsAndExitsSelectionMode() {
        var found: Set<String>? = null
        compose.setContent {
            MacronomOconTheme {
                PantryScreen(
                    ViewState(PantryState(items = listOf(fixture.riceItem, fixture.beansItem))),
                    onAdd = {},
                    onRemove = {},
                    onDismiss = {},
                    onFindRecipes = { found = it }
                )
            }
        }
        compose.onNodeWithContentDescription(findRecipes).assertDoesNotExist()
        select("Beans")
        compose.onNodeWithText("1 item selected").assertIsDisplayed()
        compose.onNodeWithContentDescription(findRecipes).performClick()
        compose.runOnIdle { assertEquals(setOf(fixture.beansItem.pantryItemId), found) }
        compose.onNodeWithText("1 item selected").assertDoesNotExist()
    }

    @Test
    fun recipesScreenShowsIndicatorOnlyForForYouResults() {
        val vm = RecipeViewModel(fixture.repository)
        var cleared = false
        compose.setContent {
            val state by vm.uiState.collectAsState()
            LaunchedEffect(Unit) {
                vm.recommendFromSelected(fixture.user(), setOf(fixture.beansItem.pantryItemId))
            }
            MacronomOconTheme {
                RecipesScreen(
                    state, emptyList(), emptySet(), RecipeFilter.ALL,
                    onFilter = {}, onSearch = {}, onOpen = {}, onDismiss = vm::clearError,
                    onClearIngredientFocus = { cleared = true }
                )
            }
        }
        compose.onNodeWithText("Recipes using: Beans").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Show all recommendations").performClick()
        compose.runOnIdle { assertTrue(cleared) }
    }

    @Test
    fun selectedPantryItemsDriveRecipesTabUntilCleared() {
        compose.setContent { MacronomOconTheme { MacronomoconApp(fixture.container) } }
        compose.onNode(hasText("Pantry") and hasClickAction()).performClick()
        select("Beans")
        compose.onNodeWithContentDescription(findRecipes).performClick()

        compose.onNode(hasScrollToNodeAction()).performScrollToNode(
            hasText("Recipes using: Beans")
        )
        compose.onNodeWithText("Recipes using: Beans").assertIsDisplayed()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Bean stew"))
        compose.onNodeWithText("Bean stew").assertIsDisplayed()
        compose.onNodeWithText("Plain rice bowl").assertDoesNotExist()
        compose.onNodeWithText("Blocked bean salad").assertDoesNotExist()
        compose.runOnIdle { assertEquals(listOf(fixture.beans), fixture.requests.last()) }

        compose.onNode(hasScrollToNodeAction()).performScrollToNode(
            hasText("Show all recommendations")
        )
        compose.onNodeWithText("Show all recommendations").performClick()
        compose.onNodeWithText("Recipes using: Beans").assertDoesNotExist()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Plain rice bowl"))
        compose.onNodeWithText("Plain rice bowl").assertIsDisplayed()

        // Selection mode was left when the search started.
        compose.onNode(hasText("Pantry") and hasClickAction()).performClick()
        compose.onNodeWithText("1 item selected").assertDoesNotExist()
    }

    @Test
    fun findRecipesClearsTheTextOfAnEarlierSearch() {
        compose.setContent { MacronomOconTheme { MacronomoconApp(fixture.container) } }
        compose.onNode(hasText("Recipes") and hasClickAction()).performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("stew")
        compose.onNode(hasText("Search") and hasClickAction()).performClick()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Bean stew"))
        compose.onNodeWithText("Plain rice bowl").assertDoesNotExist()
        compose.onNode(hasText("Pantry") and hasClickAction()).performClick()
        compose.onNode(hasText("Recipes") and hasClickAction()).performClick()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasSetTextAction())
        compose.onNode(hasSetTextAction() and hasText("stew")).assertExists()

        compose.onNode(hasText("Pantry") and hasClickAction()).performClick()
        select("Beans")
        compose.onNodeWithContentDescription(findRecipes).performClick()

        compose.onNode(hasScrollToNodeAction()).performScrollToNode(
            hasText("Recipes using: Beans")
        )
        compose.onNodeWithText("Recipes using: Beans").assertIsDisplayed()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasSetTextAction())
        compose.onNode(hasSetTextAction() and hasText("stew")).assertDoesNotExist()
    }
}
