package com.example.macronomocon.ui.components

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.example.macronomocon.domain.model.Difficulty
import com.example.macronomocon.domain.model.MealType
import com.example.macronomocon.domain.model.Recipe
import com.example.macronomocon.ui.account.CommentState
import com.example.macronomocon.ui.common.ViewState
import com.example.macronomocon.ui.recipe.RecipeState
import com.example.macronomocon.ui.screens.RecipeDetailScreen
import com.example.macronomocon.ui.screens.RecipeFilter
import com.example.macronomocon.ui.screens.RecipesScreen
import com.example.macronomocon.ui.theme.MacronomOconTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SpoonacularAttributionUiTest {
    @get:Rule
    val compose = createComposeRule()
    private val opened = mutableListOf<String>()
    private val uriHandler = object : UriHandler {
        override fun openUri(uri: String) {
            opened += uri
        }
    }

    private fun recipe(id: String, name: String) = Recipe(
        id, name, listOf("Cook"), 5, 10, Difficulty.EASY, MealType.DINNER, "", emptyList()
    )

    private val spoonacular = recipe("716429", "Provider pasta")
    private val custom = recipe("123e4567-e89b-12d3-a456-426614174000", "My pasta")

    private fun showDetail(recipe: Recipe) = compose.setContent {
        CompositionLocalProvider(LocalUriHandler provides uriHandler) {
            MacronomOconTheme {
                RecipeDetailScreen(
                    recipe = recipe, pantry = emptyList(), user = null,
                    comments = ViewState(CommentState()), busy = false,
                    onFavorite = {}, onBlock = {}, onCook = {}, onPublish = { false },
                    onLike = {}, onDelete = {}, onDismissError = {}
                )
            }
        }
    }

    private fun showList(recipes: List<Recipe>) = compose.setContent {
        CompositionLocalProvider(LocalUriHandler provides uriHandler) {
            MacronomOconTheme {
                RecipesScreen(
                    state = ViewState(RecipeState(recipes = recipes)),
                    pantry = emptyList(),
                    favorites = emptySet(),
                    filter = RecipeFilter.ALL,
                    onFilter = {},
                    onSearch = {},
                    onOpen = {},
                    onDismiss = {}
                )
            }
        }
    }

    @Test
    fun spoonacularDetailShowsAccessibleAttributionThatOpensSpoonacular() {
        showDetail(spoonacular)
        compose.onNodeWithContentDescription(
            "Powered by Spoonacular. Opens spoonacular.com in your browser."
        ).performScrollTo().assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(listOf(SPOONACULAR_URL), opened) }
    }

    @Test
    fun customRecipeDetailHidesAttribution() {
        showDetail(custom)
        compose.onNodeWithTag(SPOONACULAR_ATTRIBUTION_TAG).assertDoesNotExist()
    }

    @Test
    fun recipesListShowsAttributionFooterForSpoonacularResults() {
        showList(listOf(custom, spoonacular))
        compose.onNode(hasScrollToNodeAction())
            .performScrollToNode(hasTestTag(SPOONACULAR_ATTRIBUTION_TAG))
        compose.onNode(hasContentDescription("Powered by Spoonacular", substring = true))
            .assertIsDisplayed()
            .performClick()
        compose.runOnIdle { assertEquals(listOf(SPOONACULAR_URL), opened) }
    }

    @Test
    fun recipesListWithOnlyCustomRecipesHidesAttribution() {
        showList(listOf(custom))
        compose.onNodeWithTag(SPOONACULAR_ATTRIBUTION_TAG).assertDoesNotExist()
    }
}
