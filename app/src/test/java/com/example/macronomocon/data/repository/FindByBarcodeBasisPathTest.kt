package com.example.macronomocon.data.repository

import com.example.macronomocon.data.api.IngredientApiClient
import com.example.macronomocon.data.api.IngredientApiFactory
import com.example.macronomocon.domain.model.Ingredient
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Basis path testing for IngredientRepository.findByBarcode (SRS 3.1.6 Add pantry item using
 * camera), the validation and de-duplication applied to a scanned barcode.
 *
 * Flow graph nodes (line numbers in IngredientRepository.kt; && short-circuits):
 *   16  trim barcode
 *   17  code is empty                     true -> R0, false -> 19
 *   19  length in 8..14                   false -> X, true -> 20
 *   20  every character is a digit        false -> X, true -> 24
 *   24  lookup and distinctBy ingredientId, return results
 *   R0  return emptyList() (line 17)
 *   X   require throws IllegalArgumentException (line 23)
 * Cyclomatic complexity V(G) = 3 decision nodes + 1 = 4
 *
 * Independent paths:
 *   P1: 16 -> 17 -> R0                    -> p1_blankCodeReturnsEmptyWithoutLookup
 *   P2: 16 -> 17 -> 19 -> X               -> p2_wrongLengthIsRejected
 *   P3: 16 -> 17 -> 19 -> 20 -> X         -> p3_nonDigitIsRejected
 *   P4: 16 -> 17 -> 19 -> 20 -> 24        -> p4_validCodeIsLookedUpAndDeduplicated
 */
class FindByBarcodeBasisPathTest {
    private val sent = mutableListOf<String>()
    private var results: List<Ingredient> = emptyList()
    private val repository = IngredientRepository(object : IngredientApiFactory {
        override fun createClient() = object : IngredientApiClient {
            override suspend fun lookupBarcode(barcode: String): List<Ingredient> {
                sent += barcode
                return results
            }
            override suspend fun searchIngredients(query: String): List<Ingredient> = emptyList()
        }
    })

    @Test
    fun p1_blankCodeReturnsEmptyWithoutLookup() = runTest {
        assertTrue(repository.findByBarcode("   ").isEmpty())
        assertTrue(sent.isEmpty())
    }

    @Test
    fun p2_wrongLengthIsRejected() = runTest {
        val failure = runCatching { repository.findByBarcode("1234567") }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
        assertTrue(sent.isEmpty())
    }

    @Test
    fun p3_nonDigitIsRejected() = runTest {
        val failure = runCatching { repository.findByBarcode("01234567890A") }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
        assertTrue(sent.isEmpty())
    }

    @Test
    fun p4_validCodeIsLookedUpAndDeduplicated() = runTest {
        results = listOf(
            Ingredient("20040", "brown rice", "0123456789012"),
            Ingredient("20040", "brown rice", "0123456789012"),
            Ingredient("20444", "white rice", "0123456789012")
        )
        val found = repository.findByBarcode(" 0123456789012 ")
        assertEquals(listOf("0123456789012"), sent)
        assertEquals(listOf("20040", "20444"), found.map { it.ingredientId })
    }
}
