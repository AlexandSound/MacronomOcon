package com.example.macronomocon.ui.account

import com.example.macronomocon.data.notifications.PantryReminders
import com.example.macronomocon.data.repository.AccountRepository
import com.example.macronomocon.domain.model.AuthenticationResult
import com.example.macronomocon.domain.model.Comment
import com.example.macronomocon.domain.model.PantryItem
import com.example.macronomocon.domain.model.Recipe
import com.example.macronomocon.domain.model.User
import com.example.macronomocon.domain.model.UserPreferences
import com.example.macronomocon.ui.common.UiMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Basis path testing for AccountViewModel.logOut (SRS 3.1.3 Log out). logOut's body runs inside
 * StateViewModel.action, whose try/catch decides between the signed-out and failure outcomes.
 *
 * Flow graph nodes (line numbers in AccountViewModel.kt unless marked SVM = StateViewModel.kt):
 *   125     logOut enters action(ERROR_SIGN_OUT)
 *   SVM 43  set isLoading = true, clear errorMessage
 *   126     repository.signOut() throws?                    false -> 127, true -> SVM 46
 *   127     reminders.synchronize(null) throws?             false -> 128, true -> SVM 46
 *   128     updateData { AccountState() } (signed-out state)
 *   SVM 46  exception is CancellationException?             false -> SVM 48, true -> SVM 47
 *   SVM 47  rethrow cancellation (action job is cancelled)
 *   SVM 48  catch Exception
 *   SVM 49  errorFor(e) is non-null?                        false -> ERROR_SIGN_OUT,
 *                                                           true -> errorFor's message
 *   SVM 51  finally: isLoading = false (exit)
 * SupabaseAccountRepository.signOut (lines 253-255) has no decisions (V(G) = 1); its failure
 * reaches logOut as the "126 throws" exit, which the fake repository below reproduces.
 *
 * Cyclomatic complexity V(G) = 4 decision nodes + 1 = 5
 *
 * Independent paths:
 *   P1: 125 -> SVM 43 -> 126 -> 127 -> 128 -> SVM 51
 *       -> p1_signOutSucceeds_clearsAccountAndCancelsReminders
 *   P2: 125 -> SVM 43 -> 126T -> SVM 46F -> SVM 48 -> SVM 49F -> SVM 51
 *       -> p2_repositorySignOutFails_keepsAccountAndShowsSignOutError
 *   P3: 125 -> SVM 43 -> 126 -> 127T -> SVM 46F -> SVM 48 -> SVM 49F -> SVM 51
 *       -> p3_reminderCancellationFails_showsSignOutErrorAndKeepsState
 *   P4: 125 -> SVM 43 -> 126T -> SVM 46T -> SVM 47 -> SVM 51
 *       -> p4_cancelledSignOut_isRethrownWithoutError
 *   P5: ... -> SVM 49T                                      INFEASIBLE: logOut passes no
 *                                                           errorFor, so the default { null }
 *                                                           (SVM 39) always yields ERROR_SIGN_OUT
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AccountLogOutBasisPathTest {
    private val dispatcher = StandardTestDispatcher()
    private val repository = FakeAccounts()
    private val synchronized = mutableListOf<User?>()
    private var failReminderClear = false
    private val reminders = PantryReminders { user ->
        check(user != null || !failReminderClear) { "Alarm service unavailable" }
        synchronized += user
    }

    private suspend fun signedInViewModel() = AccountViewModel(repository, reminders).also {
        it.logIn("student@example.com", "password123").join()
        assertEquals("id", it.uiState.value.data.user?.userId)
    }

    @Before
    fun setup() = Dispatchers.setMain(dispatcher)

    @After
    fun cleanup() = Dispatchers.resetMain()

    @Test
    fun p1_signOutSucceeds_clearsAccountAndCancelsReminders() = runTest(dispatcher) {
        val vm = signedInViewModel()
        vm.logOut().join()
        assertNull(repository.current)
        assertNull(synchronized.last())
        assertEquals(AccountState(), vm.uiState.value.data)
        assertNull(vm.uiState.value.errorMessage)
        assertFalse(vm.uiState.value.isLoading)
    }

    @Test
    fun p2_repositorySignOutFails_keepsAccountAndShowsSignOutError() = runTest(dispatcher) {
        val vm = signedInViewModel()
        repository.signOutFailure = IllegalStateException("Sensitive transport error")
        vm.logOut().join()
        assertEquals("id", vm.uiState.value.data.user?.userId)
        assertEquals("id", synchronized.last()?.userId)
        assertEquals(UiMessage.ERROR_SIGN_OUT, vm.uiState.value.errorMessage)
        assertFalse(vm.uiState.value.isLoading)
    }

    @Test
    fun p3_reminderCancellationFails_showsSignOutErrorAndKeepsState() = runTest(dispatcher) {
        val vm = signedInViewModel()
        failReminderClear = true
        vm.logOut().join()
        assertNull(repository.current)
        assertEquals("id", vm.uiState.value.data.user?.userId)
        assertEquals(UiMessage.ERROR_SIGN_OUT, vm.uiState.value.errorMessage)
        assertFalse(vm.uiState.value.isLoading)
    }

    @Test
    fun p4_cancelledSignOut_isRethrownWithoutError() = runTest(dispatcher) {
        val vm = signedInViewModel()
        repository.signOutFailure = CancellationException("Screen closed")
        val job = vm.logOut()
        job.join()
        assertTrue(job.isCancelled)
        assertEquals("id", vm.uiState.value.data.user?.userId)
        assertNull(vm.uiState.value.errorMessage)
        assertFalse(vm.uiState.value.isLoading)
    }

    private class FakeAccounts : AccountRepository {
        var current: User? = null
        var signOutFailure: Exception? = null

        override suspend fun authenticate(email: String, password: String): AuthenticationResult {
            current = User("id", email, "Student")
            return AuthenticationResult.SignedIn(requireNotNull(current))
        }
        override suspend fun signOut() {
            signOutFailure?.let { throw it }
            current = null
        }
        override suspend fun findUser(): User? = current
        override suspend fun register(email: String, password: String) = error("unused")
        override suspend fun verifyOtp(code: String): User = error("unused")
        override suspend fun saveUser(user: User): User = error("unused")
        override suspend fun savePreferences(preferences: UserPreferences): User = error("unused")
        override suspend fun deleteUser() = error("unused")
        override suspend fun loadPantryItems(): List<PantryItem> = emptyList()
        override suspend fun savePantryItem(item: PantryItem) = Unit
        override suspend fun deletePantryItem(item: PantryItem) = Unit
        override suspend fun loadComments(recipe: Recipe): Recipe = error("unused")
        override suspend fun publishComment(
            recipe: Recipe,
            text: String,
            imageUrl: String?
        ): Comment = error("unused")
        override suspend fun deleteComment(comment: Comment) = error("unused")
        override suspend fun likeComment(comment: Comment): Comment = error("unused")
    }
}
