package com.example.macronomocon.data.repository

import com.example.macronomocon.data.api.IngredientApiClient
import com.example.macronomocon.data.api.IngredientApiFactory
import com.example.macronomocon.domain.model.Ingredient
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class IngredientRepositoryTest {
    @Test
    fun queryValidationBoundsInputWithoutRejectingFoodPunctuation() {
        assertTrue(IngredientRepository.validQuery("garlic, minced"))
        assertTrue(IngredientRepository.validQuery("jalapeño"))
        assertFalse(IngredientRepository.validQuery(" "))
        assertFalse(IngredientRepository.validQuery("a".repeat(101)))
        assertFalse(IngredientRepository.validQuery("rice\ncup"))
    }

    @Test
    fun invalidBarcodeNeverCallsTransport() = runTest {
        var calls = 0
        val repository = IngredientRepository(object : IngredientApiFactory {
            override fun createClient() = object : IngredientApiClient {
                override suspend fun lookupBarcode(barcode: String): List<Ingredient> {
                    calls++
                    return emptyList()
                }
                override suspend fun searchIngredients(query: String): List<Ingredient> =
                    emptyList()
            }
        })
        try {
            repository.findByBarcode("123")
            fail("Short code accepted")
        } catch (_: IllegalArgumentException) {
            assertEquals(0, calls)
        }
    }
}
