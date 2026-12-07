package com.example.macronomocon.ui.pantry

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.example.macronomocon.domain.model.Ingredient
import com.example.macronomocon.ui.common.ViewState
import com.example.macronomocon.ui.screens.AddIngredientDialog
import com.example.macronomocon.ui.theme.MacronomOconTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** SRS 3.1.6: the add dialog's scan, fallback, confirm and loading states. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AddIngredientDialogUiTest {
    @get:Rule
    val compose = createComposeRule()
    private val rice = Ingredient("rice", "Rice", "0123456789012")
    private var scans = 0
    private val selected = mutableListOf<Ingredient>()
    private val added = mutableListOf<Triple<String, String, String>>()
    private var dismissed = false

    private fun show(state: ViewState<PantryState>) {
        compose.setContent {
            MacronomOconTheme {
                AddIngredientDialog(
                    state,
                    onSearch = {},
                    onScan = { scans++ },
                    onSelect = { selected += it },
                    onAdd = { quantity, unit, days -> added += Triple(quantity, unit, days) },
                    onDismissError = {},
                    onDismiss = { dismissed = true }
                )
            }
        }
    }

    @Test
    fun scanButtonStartsScanAndFallbackTextAppearsWhenSearchIsOffered() {
        show(ViewState(PantryState(showIngredientSearch = true)))
        compose.onNodeWithText("No barcode match? Search for an ingredient below.")
            .assertIsDisplayed()
        compose.onNodeWithText("Scan barcode").performClick()
        compose.runOnIdle { assertEquals(1, scans) }
    }

    @Test
    fun identifiedIngredientIsListedAndSelectable() {
        show(ViewState(PantryState(searchResults = listOf(rice))))
        compose.onNodeWithText("No barcode match? Search for an ingredient below.")
            .assertDoesNotExist()
        compose.onNodeWithText("Rice").performClick()
        compose.runOnIdle { assertEquals(listOf(rice), selected) }
    }

    @Test
    fun selectionShowsQuantityFieldsAndConfirmSendsTheInput() {
        show(ViewState(PantryState(searchResults = listOf(rice), selectedIngredient = rice)))
        compose.onNodeWithText("Scan barcode").assertDoesNotExist()
        compose.onNodeWithText("Quantity").performTextReplacement("100")
        compose.onNodeWithText("Unit (g, cup, piece…)").performTextReplacement("g")
        compose.onNodeWithText("Days until expiration").performTextReplacement("7")
        compose.onNodeWithText("Add to pantry").performClick()
        compose.runOnIdle { assertEquals(listOf(Triple("100", "g", "7")), added) }
    }

    @Test
    fun invalidStockMessageIsShown() {
        show(ViewState(PantryState(selectedIngredient = rice, invalidStock = true)))
        compose.onNodeWithText(
            "Enter a positive decimal quantity, a unit of 1–30 characters, and whole days from 0–365."
        ).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun cancelClosesWithoutAdding() {
        show(ViewState(PantryState(selectedIngredient = rice)))
        compose.onNodeWithText("Cancel").performClick()
        compose.runOnIdle {
            assertTrue(dismissed)
            assertTrue(added.isEmpty())
        }
    }

    @Test
    fun buttonsAreDisabledWhileLoading() {
        show(ViewState(PantryState(), isLoading = true))
        compose.onNodeWithText("Scan barcode").assertIsNotEnabled()
        compose.onNodeWithText("Cancel").assertIsNotEnabled()
    }

    @Test
    fun addButtonIsDisabledWhileSaving() {
        show(ViewState(PantryState(selectedIngredient = rice), isLoading = true))
        compose.onNodeWithText("Add to pantry").assertIsNotEnabled()
    }
}
