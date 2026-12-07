package com.example.macronomocon.ui.recipe

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.example.macronomocon.domain.model.Comment
import com.example.macronomocon.domain.model.User
import com.example.macronomocon.ui.account.CommentState
import com.example.macronomocon.ui.common.ViewState
import com.example.macronomocon.ui.screens.RecipeDetailScreen
import com.example.macronomocon.ui.theme.MacronomOconTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class CommentPhotosUiTest {
    @get:Rule
    val compose = createComposeRule()
    private val recipe = RecipeBlockFixture().recipe
    private val me = User("me", "me@example.com", "Me")

    private fun show(
        comments: List<Comment> = emptyList(),
        onPublishPhoto: (suspend (String, String) -> Boolean)? = null
    ) {
        compose.setContent {
            MacronomOconTheme {
                RecipeDetailScreen(
                    recipe = recipe, pantry = emptyList(), user = me,
                    comments = ViewState(CommentState(recipe.recipeId, comments)), busy = false,
                    onFavorite = {}, onBlock = {}, onCook = {}, onPublish = { false },
                    onLike = {}, onDelete = {}, onDismissError = {},
                    onPublishPhoto = onPublishPhoto
                )
            }
        }
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Post tip"))
    }

    @Test
    fun photoButtonIsOfferedWhenPhotosCanBePublished() {
        show(onPublishPhoto = { _, _ -> true })
        compose.onNodeWithText("Add photo").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Add photo").assertIsEnabled()
        compose.onNodeWithText("Post tip").assertIsNotEnabled()
    }

    @Test
    fun photoButtonIsHiddenWithoutPhotoSupport() {
        show()
        compose.onNodeWithText("Post tip").assertIsDisplayed()
        compose.onNodeWithText("Add photo").assertDoesNotExist()
    }

    @Test
    fun commentPhotosAreShownWithTheirTip() {
        show(
            comments = listOf(
                Comment(
                    "c1",
                    recipe.recipeId,
                    "other",
                    "Char the peppers",
                    imageUrl = "https://cdn.example.com/comment-images/other/1.jpg"
                ),
                Comment("c2", recipe.recipeId, "other", "No photo here")
            )
        )
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Char the peppers"))
        compose.onNodeWithText("Char the peppers").assertIsDisplayed()
        compose.onNodeWithContentDescription("Photo shared with this tip").assertExists()
        compose.onNodeWithText("No photo here").assertExists()
    }
}
