package com.example.macronomocon.ui.recipe

import com.example.macronomocon.domain.model.Difficulty
import com.example.macronomocon.domain.model.MealType
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RecipeViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val fixture = RecipeFilterFixture()
    private val vm = RecipeViewModel(fixture.repository)
    private fun ids() = vm.uiState.value.data.recipes.map { it.recipeId }

    @Before
    fun setup() = Dispatchers.setMain(dispatcher)

    @After
    fun cleanup() = Dispatchers.resetMain()

    @Test
    fun multipleSelectionsUseOrWithinCategoriesAndAndAcrossCategories() = runTest(dispatcher) {
        vm.search("Dish").join()
        vm.applyFilters(
            setOf(MealType.LUNCH, MealType.DINNER),
            setOf(Difficulty.EASY, Difficulty.MEDIUM),
            60
        )
        assertEquals(listOf("lunch"), ids())
        vm.applyFilters(
            setOf(MealType.LUNCH, MealType.DINNER),
            setOf(Difficulty.MEDIUM, Difficulty.HARD)
        )
        assertEquals(listOf("lunch", "dinner"), ids())
    }

    @Test
    fun timeLimitIsInclusiveAndIncludesBothPrepAndCookTime() = runTest(dispatcher) {
        fixture.load = { listOf(fixture.breakfast, fixture.lunch, fixture.snack) }
        vm.search("Dish").join()
        vm.applyFilters(maxMinutes = 20)
        assertEquals(listOf("breakfast", "snack"), ids())
        vm.applyFilters(maxMinutes = 19)
        assertEquals(listOf("snack"), ids())
    }

    @Test
    fun onlyActiveCategoriesExcludeMissingInformation() = runTest(dispatcher) {
        vm.search("Dish").join()
        vm.applyFilters()
        assertEquals(fixture.recipes, vm.uiState.value.data.recipes)
        vm.applyFilters(mealTypes = setOf(MealType.BREAKFAST))
        assertFalse("no-meal" in ids())
        assertTrue("no-time" in ids())
        vm.applyFilters(difficulties = setOf(Difficulty.EASY))
        assertFalse("no-difficulty" in ids())
        assertFalse("no-time" in ids())
        assertTrue("no-meal" in ids())
        vm.applyFilters(maxMinutes = 100)
        assertFalse("no-time" in ids())
        assertFalse("partial-time" in ids())
        assertTrue("no-difficulty" in ids())
    }

    @Test
    fun clearRestoresOriginalOrderAndDoesNotFilterAnAlreadyFilteredList() = runTest(dispatcher) {
        vm.search("Dish").join()
        vm.applyFilters(mealTypes = setOf(MealType.LUNCH))
        assertEquals(listOf("lunch"), ids())
        vm.applyFilters(mealTypes = setOf(MealType.DINNER))
        assertEquals(listOf("dinner"), ids())
        vm.applyFilters()
        assertEquals(fixture.recipes, vm.uiState.value.data.recipes)
        assertFalse(vm.uiState.value.data.filters.isActive)
    }

    @Test
    fun noMatchProducesEmptyListAndInvalidLimitsDoNotChangeState() = runTest(dispatcher) {
        vm.search("Dish").join()
        vm.applyFilters(maxMinutes = 1)
        assertTrue(ids().isEmpty())
        val before = vm.uiState.value.data
        for (limit in listOf(0, -1)) {
            assertTrue(
                runCatching {
                    vm.applyFilters(maxMinutes = limit)
                }.exceptionOrNull() is IllegalArgumentException
            )
            assertEquals(before, vm.uiState.value.data)
        }
    }

    @Test
    fun refreshSearchSavedAndCustomLoadsKeepActiveFilters() = runTest(dispatcher) {
        vm.applyFilters(mealTypes = setOf(MealType.LUNCH))
        vm.search("Dish").join()
        assertEquals(listOf("lunch"), ids())
        vm.findRecipes(listOf(fixture.ingredient)).join()
        assertEquals(listOf("lunch"), ids())
        vm.recommendFromPantry(requireNotNull(fixture.demo.accounts.findUser())).join()
        assertEquals(listOf("lunch"), ids())
        vm.loadSaved(setOf("breakfast", "lunch")).join()
        assertEquals(listOf("lunch"), ids())
        vm.loadCustom().join()
        assertEquals(listOf("lunch"), ids())
    }

    @Test
    fun filterChangedWhileRequestIsPendingAppliesToIncomingResults() = runTest(dispatcher) {
        val response = CompletableDeferred<Unit>()
        fixture.load = {
            response.await()
            fixture.recipes
        }
        val request = vm.search("Dish")
        runCurrent()
        vm.applyFilters(mealTypes = setOf(MealType.DINNER))
        response.complete(Unit)
        request.join()
        assertEquals(listOf("dinner"), ids())
    }

    @Test
    fun callerCannotMutateTheActiveSelections() = runTest(dispatcher) {
        vm.search("Dish").join()
        val meals = mutableSetOf(MealType.LUNCH)
        vm.applyFilters(mealTypes = meals)
        meals += MealType.DINNER
        vm.search("Dish").join()
        assertEquals(listOf("lunch"), ids())
    }
}
