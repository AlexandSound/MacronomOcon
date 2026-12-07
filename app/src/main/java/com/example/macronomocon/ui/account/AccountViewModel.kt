package com.example.macronomocon.ui.account

import androidx.lifecycle.viewModelScope
import com.example.macronomocon.data.notifications.PantryReminders
import com.example.macronomocon.data.repository.AccountRepository
import com.example.macronomocon.data.repository.CommentImageStore
import com.example.macronomocon.domain.model.AccountException
import com.example.macronomocon.domain.model.AuthenticationResult
import com.example.macronomocon.domain.model.Comment
import com.example.macronomocon.domain.model.PasswordPolicy
import com.example.macronomocon.domain.model.RecipePreferences
import com.example.macronomocon.domain.model.User
import com.example.macronomocon.domain.model.UserPreferences
import com.example.macronomocon.ui.common.StateViewModel
import com.example.macronomocon.ui.common.UiMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class CommentState(val recipeId: String? = null, val comments: List<Comment> = emptyList())

data class AccountState(
    val user: User? = null,
    val registrationSubmitted: Boolean = false,
    val requiresOtp: Boolean = false,
    val commentRecipeId: String? = null,
    val notice: UiMessage? = null
)

class AccountViewModel(
    private val repository: AccountRepository,
    private val reminders: PantryReminders = PantryReminders.NONE,
    private val images: CommentImageStore? = null
) : StateViewModel<AccountState>(AccountState()) {
    val user: User? get() = data.user
    val canAttachPhotos: Boolean get() = images != null

    init {
        viewModelScope.launch {
            repository.signedOutEvents.collect {
                reminders.synchronize(null)
                updateData { AccountState() }
            }
        }
        viewModelScope.launch {
            repository.signedInEvents.collect { loadAccount() }
        }
    }

    private val restored = MutableStateFlow(false)
    private var restoreStarted = false

    /**
     * True once the saved session has been checked. It lives here rather than in the screen so a
     * configuration change (rotation, switching light/dark mode) does not check it again.
     */
    val sessionRestored: StateFlow<Boolean> = restored.asStateFlow()

    fun restoreSession(authConfigured: Boolean) {
        if (restoreStarted) return
        restoreStarted = true
        viewModelScope.launch {
            if (authConfigured) loadAccount().join()
            restored.value = true
        }
    }

    fun loadAccount() = action(UiMessage.ERROR_LOAD_YOUR_ACCOUNT) {
        val user = mergeSession(repository.findUser())
        reminders.synchronize(user)
        updateData { it.copy(user = user) }
    }

    fun register(email: String, password: String) = action(
        UiMessage.ERROR_REGISTER,
        { (it as? AccountException)?.reason?.let(::registrationError) }
    ) {
        require(PasswordPolicy.isValid(password)) { "Invalid password" }
        repository.register(email.trim(), password)
        val user = mergeSession(repository.findUser())
        reminders.synchronize(user)
        updateData { it.copy(registrationSubmitted = true, user = user) }
    }

    private fun registrationError(reason: AccountException.Reason) = when (reason) {
        AccountException.Reason.EMAIL_IN_USE -> UiMessage.ERROR_EMAIL_IN_USE
        AccountException.Reason.INVALID_EMAIL -> UiMessage.ERROR_INVALID_EMAIL
        AccountException.Reason.WEAK_PASSWORD -> UiMessage.ERROR_WEAK_PASSWORD
        AccountException.Reason.EMAIL_NOT_AUTHORIZED -> UiMessage.ERROR_EMAIL_NOT_AUTHORIZED
        AccountException.Reason.EMAIL_RATE_LIMITED -> UiMessage.ERROR_EMAIL_RATE_LIMITED
        AccountException.Reason.SIGNUP_DISABLED -> UiMessage.ERROR_SIGNUP_DISABLED
    }

    fun logIn(email: String, password: String) = action(UiMessage.ERROR_SIGN_IN) {
        val result = repository.authenticate(email.trim(), password)
        reminders.synchronize((result as? AuthenticationResult.SignedIn)?.user)
        updateData {
            when (result) {
                is AuthenticationResult.SignedIn -> AccountState(user = result.user)
                AuthenticationResult.AwaitingOtp -> AccountState(requiresOtp = true)
            }
        }
    }

    fun signInWithGoogle() = action(UiMessage.ERROR_GOOGLE_SIGN_IN) {
        repository.signInWithGoogle()
    }

    fun verifyOtp(code: String) = action(UiMessage.ERROR_VERIFY_THE_CODE) {
        val user = repository.verifyOtp(code.trim())
        reminders.synchronize(user)
        updateData { AccountState(user) }
    }

    fun logOut() = action(UiMessage.ERROR_SIGN_OUT) {
        repository.signOut()
        reminders.synchronize(null)
        updateData { AccountState() }
    }

    fun updateAccount(user: User) = action(UiMessage.ERROR_UPDATE_YOUR_ACCOUNT) {
        require(user.displayName.isNotBlank())
        RecipePreferences.validate(user.preferences)
        val saved = mergeSession(repository.saveUser(user))
        reminders.synchronize(saved)
        updateData { it.copy(user = saved) }
    }

    fun updatePreferences(preferences: UserPreferences) = action(UiMessage.ERROR_SAVE_PREFERENCES) {
        val saved = mergeSession(repository.savePreferences(preferences))
        reminders.synchronize(saved)
        updateData { it.copy(user = saved) }
    }

    fun clearNotice() = updateData { it.copy(notice = null) }

    fun changeEmail(email: String) = action(
        UiMessage.ERROR_UPDATE_EMAIL,
        { (it as? AccountException)?.reason?.let(::registrationError) }
    ) {
        clearNotice()
        val trimmed = email.trim()
        require(trimmed.isNotBlank() && '@' in trimmed && trimmed.none { it.isWhitespace() })
        val effectiveEmail = repository.updateEmail(trimmed)
        updateData {
            it.copy(
                user = it.user?.let { user ->
                    if (effectiveEmail.isBlank()) user else user.copy(email = effectiveEmail)
                },
                notice = UiMessage.EMAIL_CHANGE_REQUESTED
            )
        }
    }

    fun changePassword(password: String) = action(
        UiMessage.ERROR_UPDATE_PASSWORD,
        { (it as? AccountException)?.reason?.let(::registrationError) }
    ) {
        clearNotice()
        require(PasswordPolicy.isValid(password))
        repository.updatePassword(password)
        updateData { it.copy(notice = UiMessage.PASSWORD_UPDATED) }
    }

    /** Refresh remote profile fields without dropping this session's pantry or loaded comments. */
    private fun mergeSession(remote: User?): User? {
        val current = data.user
        return if (remote != null && current?.userId == remote.userId) {
            remote.copy(pantry = current.pantry, comments = current.comments)
        } else {
            remote
        }
    }

    fun commentsForRecipe(recipeId: String): List<Comment> =
        data.user?.comments.orEmpty().filter { it.recipeId == recipeId }.sortedBy { it.timestamp }

    /** Loads every user's comments on [recipeId] into the signed-in [User]. */
    fun loadComments(recipeId: String) = action(UiMessage.ERROR_LOAD_COMMENTS) {
        requireNotNull(data.user)
        require(recipeId.isNotBlank())
        updateData { it.copy(commentRecipeId = recipeId) }
        val shared = repository.loadComments(recipeId)
        updateData { state ->
            require(shared.all { it.recipeId == recipeId })
            state.copy(
                user = state.user?.let { user ->
                    user.copy(
                        comments =
                        user.comments.filterNot { it.recipeId == recipeId } + shared
                    )
                }
            )
        }
    }

    /** Accepts an existing image URL or uploads a local picker URI before publishing. */
    fun publishComment(text: String, imageUrl: String? = null, photoUri: String? = null) =
        action(UiMessage.ERROR_PUBLISH_THIS_COMMENT) {
            val recipeId = requireNotNull(data.commentRecipeId)
            requireNotNull(data.user)
            require(imageUrl == null || photoUri == null)
            require(text.isNotBlank() || !imageUrl.isNullOrBlank() || !photoUri.isNullOrBlank())
            val uploadedUrl = photoUri?.let { requireNotNull(images).upload(it) } ?: imageUrl
            val published = repository.publishComment(recipeId, text.trim(), uploadedUrl)
            updateData { state ->
                val user = requireNotNull(state.user)
                require(published.isAuthor(user))
                state.copy(
                    user = user.copy(
                        comments =
                        user.comments.filterNot { it.commentId == published.commentId } + published
                    )
                )
            }
        }

    fun deleteComment(comment: Comment) = action(UiMessage.ERROR_DELETE_THIS_COMMENT) {
        // Validates authorship before the request; the server enforces it again.
        require(comment.isAuthor(requireNotNull(data.user)))
        repository.deleteComment(comment)
        updateData { state ->
            val user = requireNotNull(state.user)
            state.copy(
                user = user.copy(
                    comments = user.comments.filterNot {
                        it.commentId == comment.commentId
                    }
                )
            )
        }
        comment.imageUrl?.takeIf { it.isNotBlank() }?.let { removePhoto(it) }
    }

    /**
     * Removes a deleted comment's stored photo. The comment is already gone, so a failure here
     * (logged by the store) must not surface as a failed delete. It runs outside the action lock
     * so a slow storage request does not keep the composer disabled or delay later actions.
     */
    private fun removePhoto(imageUrl: String) {
        val store = images ?: return
        viewModelScope.launch {
            try {
                store.remove(imageUrl)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (ignored: Exception) {
                // The store logs its own failures; an orphaned photo is harmless.
            }
        }
    }

    fun likeComment(comment: Comment) = action(UiMessage.ERROR_LIKE_THIS_COMMENT) {
        // Rejects self-likes before the request; the server enforces it again.
        require(!comment.isAuthor(requireNotNull(data.user)))
        val liked = repository.likeComment(comment)
        updateData { state ->
            val user = requireNotNull(state.user)
            require(!liked.isAuthor(user) && user.userId in liked.likedByUserIds)
            state.copy(
                user = user.copy(
                    comments = user.comments.map {
                        if (it.commentId == liked.commentId) liked else it
                    }
                )
            )
        }
    }

    fun deleteAccount() = action(UiMessage.ERROR_DELETE_YOUR_ACCOUNT) {
        repository.deleteUser()
        reminders.synchronize(null)
        updateData { AccountState() }
    }
}
