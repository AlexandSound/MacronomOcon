package com.example.macronomocon.ui.account

import com.example.macronomocon.data.notifications.PantryReminders
import com.example.macronomocon.data.repository.AccountRepository
import com.example.macronomocon.domain.model.AuthenticationResult
import com.example.macronomocon.domain.model.Comment
import com.example.macronomocon.domain.model.PantryItem
import com.example.macronomocon.domain.model.Recipe
import com.example.macronomocon.domain.model.User
import com.example.macronomocon.domain.model.UserPreferences
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * SRS 3.1.13: every way a session starts, changes or ends keeps the daily expiration check in
 * step with the signed-in user and their notification preference.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ExpirationReminderSyncTest {
    private val dispatcher = StandardTestDispatcher()
    private val student = User("id", "student@example.com", "Student")
    private val synced = mutableListOf<User?>()
    private val reminders = PantryReminders { synced += it }
    private val repository = Accounts()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun signedIn(): AccountViewModel = AccountViewModel(repository, reminders).also {
        repository.current = student
    }

    @Test
    fun verifyingTheOtpSchedulesForTheVerifiedUser() = runTest(dispatcher) {
        val vm = signedIn()
        vm.verifyOtp(" 123456 ").join()
        assertEquals(listOf<User?>(student), synced)
    }

    @Test
    fun autoConfirmedRegistrationSchedulesForTheNewUser() = runTest(dispatcher) {
        repository.autoConfirm = true
        val vm = AccountViewModel(repository, reminders)
        vm.register("student@example.com", "Password123!").join()
        assertEquals("id", synced.single()?.userId)
    }

    @Test
    fun registrationAwaitingConfirmationSchedulesNothing() = runTest(dispatcher) {
        val vm = AccountViewModel(repository, reminders)
        vm.register("student@example.com", "Password123!").join()
        assertEquals(listOf<User?>(null), synced)
    }

    @Test
    fun savingTheProfileResyncsWithTheSavedPreference() = runTest(dispatcher) {
        val vm = signedIn()
        vm.loadAccount().join()
        val quiet = student.copy(preferences = UserPreferences(notificationsEnabled = false))
        vm.updateAccount(quiet).join()
        assertEquals(false, synced.last()?.preferences?.notificationsEnabled)
    }

    @Test
    fun sessionInvalidationCancelsReminders() = runTest(dispatcher) {
        val vm = signedIn()
        vm.loadAccount().join()
        repository.signedOutEvents.emit(Unit)
        advanceUntilIdle()
        assertNull(synced.last())
        assertNull(vm.user)
    }

    @Test
    fun deletingTheAccountCancelsRemindersOnlyWhenItSucceeds() = runTest(dispatcher) {
        val vm = signedIn()
        vm.loadAccount().join()
        repository.deleteFailure = true
        vm.deleteAccount().join()
        assertTrue(synced.none { it == null })
        assertEquals("id", vm.user?.userId)

        repository.deleteFailure = false
        vm.deleteAccount().join()
        assertNull(synced.last())
        assertNull(vm.user)
    }

    private class Accounts : AccountRepository {
        override val signedOutEvents = MutableSharedFlow<Unit>()
        var current: User? = null
        var autoConfirm = false
        var deleteFailure = false
        override suspend fun register(email: String, password: String) {
            if (autoConfirm) current = User("id", email, "Student")
        }
        override suspend fun authenticate(email: String, password: String) =
            AuthenticationResult.SignedIn(requireNotNull(current))
        override suspend fun verifyOtp(code: String): User {
            check(code == "123456")
            return requireNotNull(current)
        }
        override suspend fun signOut() {
            current = null
        }
        override suspend fun findUser() = current
        override suspend fun saveUser(user: User) = user.also { current = it }
        override suspend fun savePreferences(preferences: UserPreferences) =
            saveUser(requireNotNull(current).copy(preferences = preferences))
        override suspend fun deleteUser() {
            if (deleteFailure) throw IOException("Offline")
            current = null
        }
        override suspend fun loadPantryItems(): List<PantryItem> = emptyList()
        override suspend fun savePantryItem(item: PantryItem) = Unit
        override suspend fun deletePantryItem(item: PantryItem) = Unit
        override suspend fun loadComments(recipe: Recipe): Recipe = recipe
        override suspend fun publishComment(
            recipe: Recipe,
            text: String,
            imageUrl: String?
        ): Comment = error("Not used")
        override suspend fun deleteComment(comment: Comment) = Unit
        override suspend fun likeComment(comment: Comment) = comment
    }
}
