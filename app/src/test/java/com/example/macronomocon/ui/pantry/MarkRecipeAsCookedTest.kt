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

/** "Mark Recipe as Cooked": PantryViewModel.recordMeal against the atomic commit boundary. */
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
}
