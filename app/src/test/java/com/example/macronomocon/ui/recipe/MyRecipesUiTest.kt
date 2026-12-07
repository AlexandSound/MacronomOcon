package com.example.macronomocon.ui.recipe

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.macronomocon.domain.model.Recipe
import com.example.macronomocon.ui.common.ViewState
import com.example.macronomocon.ui.screens.RecipeFilter
import com.example.macronomocon.ui.screens.RecipesScreen
import com.example.macronomocon.ui.theme.MacronomOconTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** SRS 3.1.24 trigger: the "My recipes" tab is where a custom recipe is started and listed. */
@RunWith(RobolectricTestRunner::class)
// Tall screen so every list item is composed and assertDoesNotExist cannot pass off-screen.
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h2400dp")
class MyRecipesUiTest {
    @get:Rule
    val compose = createComposeRule()
    private val owned = OwnedRecipeFixture().owned
    private val provider = owned.copy(recipeId = "716429", name = "Provider pasta")
    private var creates = 0

    private fun show(recipes: List<Recipe>, loading: Boolean = false) {
        compose.setContent {
            MacronomOconTheme {
                RecipesScreen(
                    ViewState(RecipeState(recipes = recipes), isLoading = loading),
                    emptyList(), emptySet(), RecipeFilter.MINE,
                    onFilter = {}, onSearch = {}, onOpen = {}, onDismiss = {},
                    onCreateRecipe = { creates++ }
                )
            }
        }
    }

    @Test
    fun newRecipeButtonStartsTheEditor() {
        show(emptyList())
        compose.onNodeWithText("New recipe").performScrollTo().assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(1, creates) }
        compose.onNodeWithText("Search recipes").assertDoesNotExist()
    }

    @Test
    fun emptyCollectionInvitesTheUserToCreateOne() {
        show(emptyList())
        compose.onNodeWithText("No recipes of your own yet").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun onlyTheUsersOwnRecipesAreListed() {
        show(listOf(provider, owned))
        compose.onNodeWithText(owned.name).assertIsDisplayed()
        compose.onNodeWithText(provider.name).assertDoesNotExist()
        compose.onNodeWithText("No recipes of your own yet").assertDoesNotExist()
    }

    @Test
    fun newRecipeIsDisabledWhileBusy() {
        show(emptyList(), loading = true)
        compose.onNodeWithText("New recipe").performScrollTo().assertIsNotEnabled()
        compose.runOnIdle { assertEquals(0, creates) }
    }
}
