package com.example.macronomocon.ui.account

import com.example.macronomocon.data.mock.MockAppContainer
import com.example.macronomocon.data.mock.MockSeed
import com.example.macronomocon.data.notifications.PantryReminders
import com.example.macronomocon.data.repository.AccountRepository
import com.example.macronomocon.data.repository.CommentImageStore
import com.example.macronomocon.domain.model.Comment
import com.example.macronomocon.domain.model.Difficulty
import com.example.macronomocon.domain.model.MealType
import com.example.macronomocon.domain.model.Recipe
import com.example.macronomocon.domain.model.User
import com.example.macronomocon.ui.common.UiMessage
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AccountCommentImagesTest {
    private val dispatcher = StandardTestDispatcher()
    private val recipe = Recipe(
        "recipe-1", "Recipe", listOf("Cook"), 0, 0, Difficulty.EASY, MealType.LUNCH, "Any", emptyList()
    )
    private val published = mutableListOf<Comment>()
    private val uploaded = mutableListOf<String>()
    private val deleted = mutableListOf<String>()
    private val removed = mutableListOf<String>()
    private var deleteComment: suspend (Comment) -> Unit = { deleted += it.commentId }
    private val base = MockAppContainer(
        MockSeed(User("me", "me@example.com", "Me"), emptyList(), emptyList(), emptyList())
    ).accounts
    private val repository = object : AccountRepository by base {
        override suspend fun publishComment(
            recipe: Recipe,
            text: String,
            imageUrl: String?
        ): Comment = Comment("c${published.size}", "me", text, imageUrl)
            .also { published += it }

        override suspend fun deleteComment(comment: Comment) = deleteComment.invoke(comment)
    }
    private var upload: suspend (String) -> String = {
        uploaded += it
        "https://cdn.example.com/comment-images/me/1.jpg"
    }
    private var remove: suspend (String) -> Unit = { removed += it }
    private val images = object : CommentImageStore {
        override suspend fun upload(localUri: String): String = upload.invoke(localUri)
        override suspend fun remove(imageUrl: String) = remove.invoke(imageUrl)
    }

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private suspend fun loaded(store: CommentImageStore? = images) =
        AccountViewModel(repository, images = store).also {
            it.loadAccount().join()
            it.loadComments(recipe).join()
        }

    @Test
    fun remindersAndPhotoUploadsWorkInTheSameAccountSession() = runTest(dispatcher) {
        val scheduled = mutableListOf<String?>()
        val vm = AccountViewModel(
            repository,
            reminders = PantryReminders { scheduled += it?.userId },
            images = images
        )
        vm.loadAccount().join()
        vm.loadComments(recipe).join()
        vm.publishComment("Photo", photoUri = "content://media/picker/1").join()
        assertEquals("me", scheduled.last())
        assertEquals(published.single(), requireNotNull(vm.uiState.value.data.commentRecipe).comments.single())
        vm.logOut().join()
        assertNull(scheduled.last())
        assertNull(vm.user)
    }

    @Test
    fun photoIsUploadedBeforeTheCommentIsPublishedWithItsUrl() = runTest(dispatcher) {
        val vm = loaded()
        vm.publishComment("  Toast the spices  ", photoUri = "content://media/picker/1").join()
        assertEquals(listOf("content://media/picker/1"), uploaded)
        val comment = requireNotNull(vm.uiState.value.data.commentRecipe).comments.single()
        assertEquals("Toast the spices", comment.text)
        assertEquals("https://cdn.example.com/comment-images/me/1.jpg", comment.imageUrl)
        assertEquals(published.single(), comment)
    }

    @Test
    fun textOnlyCommentsDoNotUpload() = runTest(dispatcher) {
        val vm = loaded()
        vm.publishComment("Add salt").join()
        assertTrue(uploaded.isEmpty())
        assertNull(published.single().imageUrl)
    }

    @Test
    fun existingImageUrlsRemainSupportedWithoutUploading() = runTest(dispatcher) {
        val vm = loaded()
        vm.publishComment("", imageUrl = "https://example.com/photo.jpg").join()
        assertTrue(uploaded.isEmpty())
        assertEquals("https://example.com/photo.jpg", published.single().imageUrl)
    }

    @Test
    fun photoOnlyCommentsAreSupported() = runTest(dispatcher) {
        val vm = loaded()
        vm.publishComment("", photoUri = "content://media/picker/1").join()
        assertEquals("", published.single().text)
        assertEquals(1, uploaded.size)
        assertNull(vm.uiState.value.errorMessage)
    }

    @Test
    fun failedUploadPublishesNothingAndReportsTheError() = runTest(dispatcher) {
        upload = { throw IOException("offline") }
        val vm = loaded()
        vm.publishComment("Add salt", photoUri = "content://media/picker/1").join()
        assertTrue(published.isEmpty())
        assertEquals(UiMessage.ERROR_PUBLISH_THIS_COMMENT, vm.uiState.value.errorMessage)
    }

    @Test
    fun photosAreOnlyOfferedWhenAStoreIsAvailable() = runTest(dispatcher) {
        assertTrue(loaded().canAttachPhotos)
        val vm = loaded(store = null)
        assertFalse(vm.canAttachPhotos)
        vm.publishComment("Add salt", photoUri = "content://media/picker/1").join()
        assertTrue(published.isEmpty())
        assertEquals(UiMessage.ERROR_PUBLISH_THIS_COMMENT, vm.uiState.value.errorMessage)
    }

    @Test
    fun deletingAPhotoCommentRemovesItsStoredPhotoAfterTheComment() = runTest(dispatcher) {
        val order = mutableListOf<String>()
        deleteComment = { order += "comment:${it.commentId}" }
        remove = { order += "photo:$it" }
        val vm = loaded()
        vm.publishComment("Toast the spices", photoUri = "content://media/picker/1").join()
        val comment = requireNotNull(vm.uiState.value.data.commentRecipe).comments.single()
        vm.deleteComment(comment).join()
        advanceUntilIdle()
        assertEquals(
            listOf("comment:c0", "photo:https://cdn.example.com/comment-images/me/1.jpg"),
            order
        )
        assertTrue(requireNotNull(vm.uiState.value.data.commentRecipe).comments.isEmpty())
        assertNull(vm.uiState.value.errorMessage)
    }

    @Test
    fun deletingATextCommentDoesNotTouchTheStore() = runTest(dispatcher) {
        val vm = loaded()
        vm.publishComment("Add salt").join()
        vm.deleteComment(requireNotNull(vm.uiState.value.data.commentRecipe).comments.single()).join()
        advanceUntilIdle()
        assertEquals(listOf("c0"), deleted)
        assertTrue(removed.isEmpty())
    }

    @Test
    fun photoCleanupFailureDoesNotBlockTheDelete() = runTest(dispatcher) {
        remove = { throw IOException("offline") }
        val vm = loaded()
        vm.publishComment("", photoUri = "content://media/picker/1").join()
        vm.deleteComment(requireNotNull(vm.uiState.value.data.commentRecipe).comments.single()).join()
        advanceUntilIdle()
        assertEquals(listOf("c0"), deleted)
        assertTrue(requireNotNull(vm.uiState.value.data.commentRecipe).comments.isEmpty())
        assertNull(vm.uiState.value.errorMessage)
    }

    @Test
    fun failedCommentDeleteKeepsThePhoto() = runTest(dispatcher) {
        deleteComment = { throw IOException("offline") }
        val vm = loaded()
        vm.publishComment("", photoUri = "content://media/picker/1").join()
        vm.deleteComment(requireNotNull(vm.uiState.value.data.commentRecipe).comments.single()).join()
        advanceUntilIdle()
        assertTrue(removed.isEmpty())
        assertEquals(1, requireNotNull(vm.uiState.value.data.commentRecipe).comments.size)
        assertEquals(UiMessage.ERROR_DELETE_THIS_COMMENT, vm.uiState.value.errorMessage)
    }

    @Test
    fun deletingWithoutAStoreStillDeletesPhotoComments() = runTest(dispatcher) {
        val vm = loaded(store = null)
        vm.publishComment("", imageUrl = "https://example.com/photo.jpg").join()
        vm.deleteComment(requireNotNull(vm.uiState.value.data.commentRecipe).comments.single()).join()
        advanceUntilIdle()
        assertEquals(listOf("c0"), deleted)
        assertTrue(removed.isEmpty())
        assertNull(vm.uiState.value.errorMessage)
    }

    @Test
    fun slowPhotoCleanupDoesNotHoldUpTheDeleteOrLaterActions() = runTest(dispatcher) {
        val storage = CompletableDeferred<Unit>()
        remove = {
            storage.await()
            removed += it
        }
        val vm = loaded()
        vm.publishComment("", photoUri = "content://media/picker/1").join()
        vm.deleteComment(requireNotNull(vm.uiState.value.data.commentRecipe).comments.single()).join()
        assertFalse(vm.uiState.value.isLoading)
        assertTrue(requireNotNull(vm.uiState.value.data.commentRecipe).comments.isEmpty())
        vm.publishComment("Next tip").join()
        assertEquals(1, requireNotNull(vm.uiState.value.data.commentRecipe).comments.size)
        assertTrue(removed.isEmpty())
        storage.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf("https://cdn.example.com/comment-images/me/1.jpg"), removed)
    }
}
