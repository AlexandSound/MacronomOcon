package com.example.macronomocon.ui.recipe

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Basis path testing for RecipeRepository.updateCustom (SRS 3.1.25 Edit recipe).
 *
 * Flow graph nodes (line numbers in RecipeRepository.kt):
 *   140  require(r.isCustom()): false -> X, true -> 141
 *   141  require(r.hasRequiredInfo()): false -> X, true -> 142
 *   142  return userData.updateCustom(r) -> R
 *   X    throw IllegalArgumentException
 *   R    return the stored recipe
 * Cyclomatic complexity V(G) = 2 decision nodes + 1 = 3
 *
 * Independent paths:
 *   P1: 140 -> X                -> p1_providerRecipeIsRejected
 *   P2: 140 -> 141 -> X         -> p2_incompleteCustomRecipeIsRejected
 *   P3: 140 -> 141 -> 142 -> R  -> p3_completeCustomRecipeIsStored
 */
class UpdateCustomBasisPathTest {
    private val fixture = OwnedRecipeFixture()
    private val owned = fixture.owned
    private val edited = CustomRecipeDraft.from(owned)
        .copy(title = "Cheese toast", steps = listOf("Toast the bread", "Add cheese"))
        .toRecipe(owned.recipeId, existing = owned)

    @Test
    fun p1_providerRecipeIsRejected() = runTest {
        val failure =
            runCatching { fixture.repository.updateCustom(edited.copy(recipeId = "716429")) }
        val error = failure.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertEquals("Only custom recipes can be edited", error?.message)
        assertTrue(fixture.updated.isEmpty())
    }

    @Test
    fun p2_incompleteCustomRecipeIsRejected() = runTest {
        val failure = runCatching { fixture.repository.updateCustom(edited.copy(name = " ")) }
        val error = failure.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertEquals("Recipe information is incomplete", error?.message)
        assertTrue(fixture.updated.isEmpty())
        assertEquals(owned, fixture.stored[owned.recipeId])
    }

    @Test
    fun p3_completeCustomRecipeIsStored() = runTest {
        assertEquals(edited, fixture.repository.updateCustom(edited))
        assertEquals(listOf(edited), fixture.updated)
        assertEquals(edited, fixture.stored[owned.recipeId])
    }
}
