package com.example.macronomocon.ui.recipe

import android.app.Application
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import com.example.macronomocon.domain.model.Difficulty
import com.example.macronomocon.domain.model.MealType
import com.example.macronomocon.ui.screens.RecipeFilter
import com.example.macronomocon.ui.screens.RecipesScreen
import com.example.macronomocon.ui.theme.MacronomOconTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class RecipeFiltersUiTest {
    @get:Rule
    val compose = createComposeRule()
    private val fixture = RecipeFilterFixture()
    private val vm = RecipeViewModel(fixture.repository)

    private fun openFilters() {
        compose.setContent {
            val state by vm.uiState.collectAsState()
            LaunchedEffect(Unit) { vm.search("Dish") }
            MacronomOconTheme {
                RecipesScreen(
                    state, emptyList(), emptySet(), RecipeFilter.ALL,
                    onFilter = {}, onSearch = { vm.search(it) }, onOpen = {},
                    onDismiss = vm::clearError, onApplyFilters = vm::applyFilters
                )
            }
        }
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Filters"))
        compose.onNodeWithText("Filters").performClick()
    }

    @Test
    fun chipsAllowMultipleSelectionsAndCombineWithTimeLimit() {
        openFilters()
        for (label in listOf("Lunch", "Dinner", "Easy", "Medium")) {
            compose.onNode(
                hasText(label) and isSelectable()
            ).performScrollTo().performClick().assertIsSelected()
        }
        compose.onNodeWithText("Maximum minutes").performScrollTo().performTextReplacement("30")
        compose.onNodeWithText("Done").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(
                setOf(MealType.LUNCH, MealType.DINNER),
                vm.uiState.value.data.filters.mealTypes
            )
            assertEquals(
                setOf(Difficulty.EASY, Difficulty.MEDIUM),
                vm.uiState.value.data.filters.difficulties
            )
            assertEquals(listOf(fixture.lunch), vm.uiState.value.data.recipes)
        }
    }

    @Test
    fun noMatchMessageAndClearFiltersRestoreTheResults() {
        openFilters()
        compose.onNodeWithText("Maximum minutes").performScrollTo().performTextReplacement("1")
        compose.onNodeWithText("Done").performScrollTo().performClick()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("No matching recipes."))
        compose.onNodeWithText("No matching recipes.").assertIsDisplayed()
        compose.onNodeWithText("Clear filters").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(fixture.recipes, vm.uiState.value.data.recipes)
            assertFalse(vm.uiState.value.data.filters.isActive)
        }
        compose.onNodeWithText("No matching recipes.").assertDoesNotExist()
    }

    @Test
    fun invalidMinutesKeepLastValidFilterAndBlankRemovesLimit() {
        openFilters()
        compose.onNodeWithText("Maximum minutes").performScrollTo().performTextReplacement("20")
        for (invalid in listOf("0", "-5", "abc", "999999999999999")) {
            compose.onNodeWithText(
                "Maximum minutes"
            ).performScrollTo().performTextReplacement(invalid)
            compose.onNodeWithText("Done").performScrollTo().assertIsNotEnabled()
            compose.runOnIdle { assertEquals(20, vm.uiState.value.data.filters.maxMinutes) }
        }
        compose.onNodeWithText("Maximum minutes").performScrollTo().performTextReplacement("")
        compose.onNodeWithText("Done").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(fixture.recipes, vm.uiState.value.data.recipes) }
    }

    @Test
    fun filterControlsAreHiddenOnTheBlockedTab() {
        vm.applyFilters(mealTypes = setOf(MealType.LUNCH))
        compose.setContent {
            val state by vm.uiState.collectAsState()
            MacronomOconTheme {
                RecipesScreen(
                    state, emptyList(), emptySet(), RecipeFilter.BLOCKED,
                    onFilter = {}, onSearch = {}, onOpen = {},
                    onDismiss = {}, onApplyFilters = vm::applyFilters
                )
            }
        }
        compose.onNodeWithText("Blocked Recipes").assertIsDisplayed()
        compose.onAllNodesWithText("Filters").assertCountEquals(0)
        compose.onAllNodesWithText("Clear filters").assertCountEquals(0)
    }
}
