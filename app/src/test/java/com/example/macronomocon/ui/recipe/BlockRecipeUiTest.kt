package com.example.macronomocon.ui.recipe

import android.app.Application
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.example.macronomocon.domain.model.User
import com.example.macronomocon.ui.MacronomoconApp
import com.example.macronomocon.ui.account.CommentState
import com.example.macronomocon.ui.common.ViewState
import com.example.macronomocon.ui.screens.RecipeDetailScreen
import com.example.macronomocon.ui.theme.MacronomOconTheme
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class BlockRecipeUiTest {
    @get:Rule
    val compose = createComposeRule()
    private val fixture = RecipeBlockFixture()

    private fun openRecipe() {
        compose.setContent { MacronomOconTheme { MacronomoconApp(fixture.container) } }
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(fixture.recipe.name))
        compose.onNodeWithText(fixture.recipe.name).performClick()
        compose.onNodeWithText("Do Not Recommend").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun blockButtonSavesClosesDetailAndRefreshesKitchenRecommendations() {
        openRecipe()
        compose.onNodeWithText("Do Not Recommend").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Do Not Recommend").assertDoesNotExist()
        compose.onNodeWithText(fixture.recipe.name).assertDoesNotExist()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(fixture.other.name))
        compose.onNodeWithText(fixture.other.name).assertIsDisplayed()
        compose.runOnIdle { assertEquals(setOf(fixture.recipe.recipeId), fixture.blocked) }
    }

    @Test
    fun failedBlockStaysOnDetailAndCanBeRetried() {
        fixture.saveBlock = { throw IOException("Offline") }
        openRecipe()
        compose.onNodeWithText("Do Not Recommend").performClick()
        compose.onNodeWithText("Unable to block this recipe").assertIsDisplayed()
        compose.onNodeWithText("Do Not Recommend").performScrollTo().assertIsDisplayed()
        compose.runOnIdle {
            assertTrue(fixture.blocked.isEmpty())
            fixture.saveBlock = { fixture.blocked += it }
        }
        compose.onNodeWithText("Do Not Recommend").performClick()
        compose.onNodeWithText("Do Not Recommend").assertDoesNotExist()
    }

    @Test
    fun blockButtonIsDisabledWhileSavingAndDetailClosesOnlyAfterSuccess() {
        val save = CompletableDeferred<Unit>()
        fixture.saveBlock = {
            save.await()
            fixture.blocked += it
        }
        openRecipe()
        compose.onNodeWithText("Do Not Recommend").performClick()
        compose.onNodeWithText("Do Not Recommend").performScrollTo().assertIsNotEnabled()
        compose.runOnIdle {
            assertTrue(fixture.blocked.isEmpty())
            save.complete(Unit)
        }
        compose.onNodeWithText("Do Not Recommend").assertDoesNotExist()
    }

    @Test
    fun blockButtonIsDisabledWithoutSignedInUser() {
        compose.setContent {
            MacronomOconTheme {
                RecipeDetailScreen(
                    recipe = fixture.recipe, pantry = emptyList(), user = null,
                    comments = ViewState(CommentState()), busy = false,
                    onFavorite = {}, onBlock = { error("Must not be called") },
                    onCook = {}, onPublish = { false }, onLike = {}, onDelete = {},
                    onDismissError = {}
                )
            }
        }
        compose.onNodeWithText("Do Not Recommend").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun savedRecipeHidesBlockButtonUntilUnsaved() {
        val user = mutableStateOf(
            User("me", "me@example.com", "Me", favoriteRecipeIds = setOf(fixture.recipe.recipeId))
        )
        compose.setContent {
            MacronomOconTheme {
                RecipeDetailScreen(
                    recipe = fixture.recipe, pantry = emptyList(), user = user.value,
                    comments = ViewState(CommentState()), busy = false,
                    onFavorite = { user.value = user.value.copy(favoriteRecipeIds = emptySet()) },
                    onBlock = {}, onCook = {}, onPublish = { false }, onLike = {}, onDelete = {},
                    onDismissError = {}
                )
            }
        }
        compose.onNodeWithText("Saved recipe").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Do Not Recommend").assertDoesNotExist()
        compose.onNodeWithText("Saved recipe").performClick()
        compose.onNodeWithText("Do Not Recommend").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun savedRecipesMenuListsBlockedRecipeAndUnblockRestoresKitchenRecommendation() {
        openRecipe()
        compose.onNodeWithText("Do Not Recommend").performClick()
        compose.onNodeWithText("Profile").performClick()
        compose.onNodeWithText("Blocked Recipes").assertDoesNotExist()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Browse saved recipes"))
        compose.onNodeWithText("Browse saved recipes").performClick()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Blocked"))
        compose.onNodeWithText("Blocked").performScrollTo().performClick()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Unblock"))
        compose.onNodeWithText(fixture.recipe.name).assertIsDisplayed()
        compose.onNodeWithText("Unblock").performClick()
        compose.onNode(
            hasScrollToNodeAction()
        ).performScrollToNode(hasText("You have no blocked recipes."))
        compose.onNodeWithText("You have no blocked recipes.").assertIsDisplayed()
        compose.runOnIdle { assertTrue(fixture.blocked.isEmpty()) }
        compose.onNodeWithText("Kitchen").performClick()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(fixture.recipe.name))
        compose.onNodeWithText(fixture.recipe.name).assertIsDisplayed()
    }

    @Test
    fun blockedTabFailedUnblockRetainsRowAndOffersRetry() {
        fixture.blocked += fixture.recipe.recipeId
        fixture.removeBlock = { throw IOException("Offline") }
        compose.setContent { MacronomOconTheme { MacronomoconApp(fixture.container) } }
        compose.onNodeWithText("Profile").performClick()
        compose.onNodeWithText("Blocked Recipes").assertDoesNotExist()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Browse saved recipes"))
        compose.onNodeWithText("Browse saved recipes").performClick()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Blocked"))
        compose.onNodeWithText("Blocked").performScrollTo().performClick()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Unblock"))
        compose.onNodeWithText("Unblock").performClick()
        compose.onNode(
            hasScrollToNodeAction()
        ).performScrollToNode(hasText("Unable to unblock this recipe"))
        compose.onNodeWithText("Unable to unblock this recipe").assertIsDisplayed()
        compose.runOnIdle {
            assertTrue(fixture.recipe.recipeId in fixture.blocked)
            fixture.removeBlock = { fixture.blocked -= it }
        }
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Unblock"))
        compose.onNodeWithText("Unblock").performClick()
        compose.onNode(
            hasScrollToNodeAction()
        ).performScrollToNode(hasText("You have no blocked recipes."))
        compose.onNodeWithText("You have no blocked recipes.").assertIsDisplayed()
    }
}
