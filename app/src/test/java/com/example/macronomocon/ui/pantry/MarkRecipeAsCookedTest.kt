package com.example.macronomocon.ui.pantry

import com.example.macronomocon.domain.model.Difficulty
import com.example.macronomocon.domain.model.MealType
import com.example.macronomocon.domain.model.PantryItem
import com.example.macronomocon.domain.model.Recipe
import com.example.macronomocon.domain.model.RecipeIngredient
import com.example.macronomocon.domain.model.User
import com.example.macronomocon.ui.common.UiMessage
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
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
 * "Mark Recipe as Cooked": PantryViewModel.recordMeal against the atomic commit boundary.
 *
 * Basis path testing for PantryViewModel.recordMeal (SRS 3.1.7 Mark Recipe as Cooked).
 *
 * Flow graph nodes (line numbers in PantryViewModel.kt; the action block at 156-173 is the
 * graphed body, and the errorFor lambda at 154 only maps the exception that escapes it):
 *   156  user() finds a signed-in user (requireNotNull at line 36)
 *        false -> E2 (no user), true -> 157
 *   161  planned.recordMeal(recipe) finds enough unexpired stock on the copy
 *        (User.recordMeal -> Pantry.deductIngredients requireNotNull)
 *        false -> E2 (nothing is committed), true -> 164
 *   164  accounts.commitMeal(before, after) succeeds
 *        false -> 165, true -> 171
 *   165  the failure is a CancellationException
 *        false -> 168, true -> C
 *   168  refreshAfterRejectedMeal returns normally (its own graph is below)
 *        false -> its exception escapes (PantryChangedException -> E1, cancellation -> C),
 *        true -> 169 throw failure -> E2
 *   171  the signed-in user is still the owner
 *        false -> R, true -> S
 *   S    172-173 replace the session pantry with the committed stock and show it
 *   R    171 return@action (result ignored, no error)
 *   C    166 rethrow the cancellation (not reported as an error)
 *   E1   154 maps PantryChangedException to ERROR_PANTRY_CHANGED
 *   E2   153 ERROR_RECORD_THIS_MEAL (154 returns null for every other exception)
 * Cyclomatic complexity V(G) = 6 decision nodes + 1 = 7
 *
 * Independent paths:
 *   P1: 156 -> 161 -> 164 -> 171 -> S
 *       -> commitReceivesSnapshotAndPlanAndTheServerResultWins
 *   P2: 156F -> E2
 *       -> p2_noSignedInUserIsRejectedBeforeAnyCommit
 *   P3: 156 -> 161F -> E2
 *       -> shortLocalStockNeverReachesTheServer, incompleteIngredientListCannotBeRecorded
 *   P4: 156 -> 161 -> 164F -> 165T -> C
 *       -> cancelledCommitIsNotReportedAndDoesNotReload
 *   P5: 156 -> 161 -> 164F -> 165F -> 168T -> 169 -> E2
 *       -> p5_rejectedMealWithUnchangedServerStockShowsGenericError
 *   P6: 156 -> 161 -> 164F -> 165F -> 168F -> E1
 *       -> p6_rejectedMealAfterChangeElsewhereShowsLatestStock
 *   P7: 156 -> 161 -> 164 -> 171F -> R
 *       -> resultIsIgnoredWhenTheSignedInUserChangesDuringCommit
 *
 * Basis path testing for PantryViewModel.refreshAfterRejectedMeal (SRS 3.1.7 Mark Recipe as
 * Cooked), reached from recordMeal line 168 after the commit is rejected.
 *
 * Flow graph nodes (line numbers in PantryViewModel.kt):
 *   186  accounts.loadPantryItems() succeeds
 *        false -> 187, true -> 192
 *   187  the failure is a CancellationException
 *        false -> 190, true -> 188
 *   188  rethrow the cancellation (recordMeal ends at C)
 *   190  return (keep the original failure; recordMeal ends at E2)
 *   192  the signed-in user is still the owner
 *        false -> 192 return (recordMeal ends at E2), true -> 193
 *   193  replace the session pantry with the latest stock; 194 show it
 *   195  latest stock differs from the snapshot taken before the meal
 *        false -> return normally (recordMeal ends at E2),
 *        true -> throw PantryChangedException (recordMeal ends at E1)
 * Cyclomatic complexity V(G) = 4 decision nodes + 1 = 5
 *
 * Independent paths:
 *   R1: 186 -> 192 -> 193 -> 195T -> throw PantryChangedException
 *       -> p6_rejectedMealAfterChangeElsewhereShowsLatestStock
 *   R2: 186F -> 187F -> 190
 *       -> r2_failedReloadKeepsStockAndGenericError
 *   R3: 186F -> 187T -> 188
 *       -> r3_cancelledReloadIsNotReported
 *   R4: 186 -> 192F -> return
 *       -> reloadAfterRejectionIsIgnoredWhenTheSignedInUserChanged
 *   R5: 186 -> 192 -> 193 -> 195F -> return
 *       -> p5_rejectedMealWithUnchangedServerStockShowsGenericError
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MarkRecipeAsCookedTest {
    private val dispatcher = StandardTestDispatcher()
    private val fixture = PantryFixture()
    private val rice = fixture.rice
    private val soon = PantryItem(rice, 50.0, "g", LocalDate.now().plusDays(1), "soon")
    private val later = PantryItem(rice, 100.0, "g", LocalDate.now().plusDays(9), "later")
    private val meal = Recipe(
        "rice", "Rice", listOf("Cook"), 1, 1, Difficulty.EASY, MealType.DINNER, "", emptyList(),
        listOf(RecipeIngredient(rice, 70.0, "g"))
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        fixture.user.replacePantryItems(listOf(soon, later))
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() =
        PantryViewModel({ fixture.signedIn }, fixture.accounts, fixture.ingredients)

    @Test
    fun commitReceivesSnapshotAndPlanAndTheServerResultWins() = runTest(dispatcher) {
        val serverResult = listOf(later.copy(quantity = 79.0))
        fixture.commit = { _, _ -> serverResult }
        val vm = viewModel()
        vm.recordMeal(meal).join()

        val (before, after) = fixture.commits.single()
        assertEquals(listOf(soon, later), before)
        // Earliest-expiring lot is used up first and removed; the rest comes from the later lot.
        assertEquals(listOf(later.copy(quantity = 80.0)), after)
        assertEquals(serverResult, fixture.pantry.items)
        assertEquals(serverResult, vm.uiState.value.data.items)
        assertNull(vm.uiState.value.errorMessage)
        assertFalse(vm.uiState.value.isLoading)
        assertTrue(fixture.saved.isEmpty() && fixture.deleted.isEmpty())
    }

    @Test
    fun shortLocalStockNeverReachesTheServer() = runTest(dispatcher) {
        val vm = viewModel()
        vm.recordMeal(meal.copy(requirements = listOf(RecipeIngredient(rice, 151.0, "g")))).join()
        assertTrue(fixture.commits.isEmpty())
        assertEquals(0, fixture.loads)
        assertEquals(UiMessage.ERROR_RECORD_THIS_MEAL, vm.uiState.value.errorMessage)
        assertEquals(listOf(soon, later), fixture.pantry.items)
    }

    @Test
    fun incompleteIngredientListCannotBeRecorded() = runTest(dispatcher) {
        val vm = viewModel()
        vm.recordMeal(meal.copy(requirementsComplete = false)).join()
        vm.recordMeal(meal.copy(requirements = emptyList())).join()
        assertTrue(fixture.commits.isEmpty())
        assertEquals(UiMessage.ERROR_RECORD_THIS_MEAL, vm.uiState.value.errorMessage)
        assertEquals(listOf(soon, later), fixture.pantry.items)
    }

    @Test
    fun resultIsIgnoredWhenTheSignedInUserChangesDuringCommit() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        fixture.commit = { _, after ->
            gate.await()
            after
        }
        val vm = viewModel()
        val job = vm.recordMeal(meal)
        advanceUntilIdle()
        val other = User("other", "o@example.com", "O")
        fixture.signedIn = other
        gate.complete(Unit)
        job.join()
        assertTrue(other.pantry.items.isEmpty())
        assertEquals(listOf(soon, later), fixture.pantry.items)
        assertTrue(vm.uiState.value.data.items.isEmpty())
        assertNull(vm.uiState.value.errorMessage)
    }

    @Test
    fun reloadAfterRejectionIsIgnoredWhenTheSignedInUserChanged() = runTest(dispatcher) {
        val other = User("other", "o@example.com", "O")
        fixture.commit = { _, _ -> throw IOException("Inventory changed") }
        fixture.load = {
            fixture.signedIn = other
            listOf(later.copy(quantity = 5.0))
        }
        val vm = viewModel()
        vm.recordMeal(meal).join()
        assertEquals(1, fixture.loads)
        assertTrue(other.pantry.items.isEmpty())
        assertEquals(listOf(soon, later), fixture.pantry.items)
        assertTrue(vm.uiState.value.data.items.isEmpty())
        assertEquals(UiMessage.ERROR_RECORD_THIS_MEAL, vm.uiState.value.errorMessage)
    }

    @Test
    fun cancelledCommitIsNotReportedAndDoesNotReload() = runTest(dispatcher) {
        fixture.commit = { _, _ -> throw CancellationException("Screen closed") }
        val vm = viewModel()
        vm.recordMeal(meal).join()
        assertEquals(0, fixture.loads)
        assertNull(vm.uiState.value.errorMessage)
        assertFalse(vm.uiState.value.isLoading)
        assertEquals(listOf(soon, later), fixture.pantry.items)
    }

    @Test
    fun mealThatUsesTheWholePantryLeavesItEmpty() = runTest(dispatcher) {
        val vm = viewModel()
        vm.recordMeal(meal.copy(requirements = listOf(RecipeIngredient(rice, 150.0, "g")))).join()
        assertEquals(emptyList<PantryItem>(), fixture.commits.single().second)
        assertTrue(fixture.pantry.items.isEmpty())
        assertTrue(vm.uiState.value.data.items.isEmpty())
    }

    @Test
    fun p2_noSignedInUserIsRejectedBeforeAnyCommit() = runTest(dispatcher) {
        fixture.signedIn = null
        val vm = viewModel()
        vm.recordMeal(meal).join()
        assertTrue(fixture.commits.isEmpty())
        assertEquals(0, fixture.loads)
        assertEquals(UiMessage.ERROR_RECORD_THIS_MEAL, vm.uiState.value.errorMessage)
        assertFalse(vm.uiState.value.isLoading)
        assertEquals(listOf(soon, later), fixture.pantry.items)
    }

    @Test
    fun p5_rejectedMealWithUnchangedServerStockShowsGenericError() = runTest(dispatcher) {
        fixture.commit = { _, _ -> throw IOException("Commit failed") }
        val vm = viewModel()
        vm.recordMeal(meal).join()
        assertEquals(1, fixture.commits.size)
        assertEquals(1, fixture.loads)
        assertEquals(listOf(soon, later), fixture.pantry.items)
        assertEquals(listOf(soon, later), vm.uiState.value.data.items)
        assertEquals(UiMessage.ERROR_RECORD_THIS_MEAL, vm.uiState.value.errorMessage)
    }

    @Test
    fun p6_rejectedMealAfterChangeElsewhereShowsLatestStock() = runTest(dispatcher) {
        val latest = listOf(later.copy(quantity = 5.0))
        fixture.commit = { _, _ -> throw IOException("Inventory changed") }
        fixture.load = { latest }
        val vm = viewModel()
        vm.recordMeal(meal).join()
        assertEquals(1, fixture.loads)
        assertEquals(latest, fixture.pantry.items)
        assertEquals(latest, vm.uiState.value.data.items)
        assertEquals(UiMessage.ERROR_PANTRY_CHANGED, vm.uiState.value.errorMessage)
    }

    @Test
    fun r2_failedReloadKeepsStockAndGenericError() = runTest(dispatcher) {
        fixture.commit = { _, _ -> throw IOException("Inventory changed") }
        fixture.load = { throw IOException("Offline") }
        val vm = viewModel()
        vm.recordMeal(meal).join()
        assertEquals(1, fixture.loads)
        assertEquals(listOf(soon, later), fixture.pantry.items)
        assertTrue(vm.uiState.value.data.items.isEmpty())
        assertEquals(UiMessage.ERROR_RECORD_THIS_MEAL, vm.uiState.value.errorMessage)
    }

    @Test
    fun r3_cancelledReloadIsNotReported() = runTest(dispatcher) {
        fixture.commit = { _, _ -> throw IOException("Inventory changed") }
        fixture.load = { throw CancellationException("Screen closed") }
        val vm = viewModel()
        vm.recordMeal(meal).join()
        assertEquals(1, fixture.loads)
        assertEquals(listOf(soon, later), fixture.pantry.items)
        assertNull(vm.uiState.value.errorMessage)
        assertFalse(vm.uiState.value.isLoading)
    }
}
