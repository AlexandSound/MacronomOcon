package com.example.macronomocon.data.repository

import com.example.macronomocon.data.api.IngredientApiClient
import com.example.macronomocon.data.api.IngredientApiFactory
import com.example.macronomocon.data.supabase.SpoonacularMapper
import com.example.macronomocon.domain.model.Ingredient
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** SRS 3.1.6: validation and de-duplication of a scanned barcode before and after lookup. */
class FindIngredientByBarcodeTest {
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
    fun validCodeIsTrimmedAndResultsAreDeduplicatedById() = runTest {
        results = listOf(
            Ingredient("20040", "brown rice", "0123456789012"),
            Ingredient("20040", "brown rice", "0123456789012"),
            Ingredient("20444", "white rice", "0123456789012")
        )
        val found = repository.findByBarcode(" 0123456789012 ")
        assertEquals(listOf("0123456789012"), sent)
        assertEquals(listOf("20040", "20444"), found.map { it.ingredientId })
    }

    @Test
    fun eightAndFourteenDigitCodesAreAccepted() = runTest {
        repository.findByBarcode("12345678")
        repository.findByBarcode("12345678901234")
        assertEquals(listOf("12345678", "12345678901234"), sent)
    }

    @Test
    fun blankCodeReturnsNothingWithoutTransport() = runTest {
        assertTrue(repository.findByBarcode("   ").isEmpty())
        assertTrue(sent.isEmpty())
    }

    @Test
    fun nonDigitOrOutOfRangeCodesAreRejectedWithoutTransport() = runTest {
        for (code in listOf("01234567890A", "1234567", "123456789012345", "1234/../x")) {
            val failure = runCatching { repository.findByBarcode(code) }.exceptionOrNull()
            assertTrue(code, failure is IllegalArgumentException)
        }
        assertTrue(sent.isEmpty())
    }

    @Test
    fun productSearchTermSkipsBlankBreadcrumbsAndIsNullWithoutAnyName() {
        fun term(json: String) =
            SpoonacularMapper.productSearchTerm(Json.parseToJsonElement(json).jsonObject)
        assertEquals("rice", term("""{"title": "Rice 1kg", "breadcrumbs": ["  ", "rice"]}"""))
        assertNull(term("""{"title": " ", "breadcrumbs": []}"""))
        assertNull(term("""{}"""))
    }
}
