package com.example.macronomocon.ui.recipe

import com.example.macronomocon.domain.model.Ingredient
import com.example.macronomocon.domain.model.MealType
import com.example.macronomocon.domain.model.Pantry
import com.example.macronomocon.domain.model.PantryItem
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** SRS 3.1.19: recommendations from only the pantry ingredients the user selected. */
@OptIn(ExperimentalCoroutinesApi::class)
class RecommendFromSelectedTest {
    private val dispatcher = StandardTestDispatcher()
    private val fixture = RecommendFromSelectedFixture()
    private val vm = RecipeViewModel(fixture.repository)
    private fun ids() = vm.uiState.value.data.recipes.map { it.recipeId }
    private fun focus() = vm.uiState.value.data.ingredientFocus

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun onlySelectedIngredientsAreRequestedAndBlockedRecipesAreExcluded() = runTest(dispatcher) {
        vm.recommendFromSelected(fixture.user(), setOf(fixture.beansItem.pantryItemId)).join()
        assertEquals(listOf(listOf(fixture.beans)), fixture.requests)
        assertEquals(listOf("Beans"), focus())
        // Makeable from the whole pantry first; the blocked salad never appears.
        assertEquals(listOf("bean-stew", "rice-and-beans", "bean-chili"), ids())
    }

    @Test
    fun favoritesLeadAndMoreSelectedIngredientsRankHigher() = runTest(dispatcher) {
        val both = setOf(fixture.riceItem.pantryItemId, fixture.beansItem.pantryItemId)
        vm.recommendFromSelected(fixture.user(), both).join()
        assertEquals(listOf("rice-and-beans", "rice-bowl", "bean-stew", "bean-chili"), ids())
        assertEquals(setOf("Rice", "Beans"), focus().toSet())

        vm.recommendFromSelected(fixture.user(setOf("bean-stew")), both).join()
        assertEquals(listOf("bean-stew", "rice-and-beans", "rice-bowl", "bean-chili"), ids())
    }

    @Test
    fun unknownSelectionsAreIgnoredAndAnEmptySelectionFallsBackToThePantry() = runTest(dispatcher) {
        vm.recommendFromSelected(
            fixture.user(),
            setOf("deleted-item", fixture.riceItem.pantryItemId)
        ).join()
        assertEquals(listOf(listOf(fixture.rice)), fixture.requests)
        assertEquals(listOf("Rice"), focus())

        vm.recommendFromSelected(fixture.user(), setOf("deleted-item")).join()
        assertTrue(focus().isEmpty())
        assertEquals(setOf(fixture.rice, fixture.beans), fixture.requests.last().toSet())
        assertFalse("blocked-beans" in ids())
    }

    @Test
    fun selectionsWithoutStockAreIgnored() = runTest(dispatcher) {
        val salt = PantryItem(
            Ingredient("salt", "Salt"),
            0.0,
            "g",
            LocalDate.now().plusDays(5),
            "pantry-salt"
        )
        val user = fixture.user().let { it.copy(pantry = Pantry(it.pantry.items + salt)) }
        vm.recommendFromSelected(user, setOf(salt.pantryItemId, fixture.riceItem.pantryItemId))
            .join()
        assertEquals(listOf("Rice"), focus())
        assertEquals(listOf(fixture.rice), fixture.requests.last())

        // Only an out-of-stock item selected: show whole-pantry results without the indicator.
        vm.recommendFromSelected(user, setOf(salt.pantryItemId)).join()
        assertTrue(focus().isEmpty())
        assertEquals(setOf(fixture.rice, fixture.beans), fixture.requests.last().toSet())
    }

    @Test
    fun otherLoadsClearTheIngredientIndicator() = runTest(dispatcher) {
        val beans = setOf(fixture.beansItem.pantryItemId)
        vm.recommendFromSelected(fixture.user(), beans).join()
        vm.recommendFromPantry(fixture.user()).join()
        assertTrue(focus().isEmpty())

        vm.recommendFromSelected(fixture.user(), beans).join()
        vm.search("Bean").join()
        assertTrue(focus().isEmpty())

        vm.recommendFromSelected(fixture.user(), beans).join()
        vm.loadSaved(setOf("bean-stew")).join()
        assertTrue(focus().isEmpty())
    }

    @Test
    fun activeFiltersApplyToSelectedResults() = runTest(dispatcher) {
        vm.applyFilters(mealTypes = setOf(MealType.LUNCH))
        vm.recommendFromSelected(fixture.user(), setOf(fixture.beansItem.pantryItemId)).join()
        assertEquals(listOf("bean-stew"), ids())
        assertEquals(listOf("Beans"), focus())
    }
}
