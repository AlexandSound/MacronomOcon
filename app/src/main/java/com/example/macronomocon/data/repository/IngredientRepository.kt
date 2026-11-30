package com.example.macronomocon.data.repository

import com.example.macronomocon.data.api.IngredientApiFactory
import com.example.macronomocon.domain.model.Ingredient

class IngredientRepository(factory: IngredientApiFactory) {
    companion object {
        const val MAX_QUERY_LENGTH = 100
        fun validQuery(query: String): Boolean = query.trim().let {
            it.isNotEmpty() && it.length <= MAX_QUERY_LENGTH && it.none(Char::isISOControl)
        }
    }

    private val api = factory.createClient()
    suspend fun findByBarcode(barcode: String): List<Ingredient> {
        val code = barcode.trim()
        if (code.isEmpty()) return emptyList()
        require(
            code.length in 8..14 &&
                code.all {
                    it in '0'..'9'
                }
        ) { "A product barcode must contain digits" }
        return api.lookupBarcode(code).distinctBy { it.ingredientId }
    }

    suspend fun search(query: String): List<Ingredient> {
        val term = query.trim()
        return if (term.isEmpty()) {
            emptyList()
        } else {
            require(validQuery(term)) { "Invalid ingredient query" }
            api.searchIngredients(term).distinctBy {
                it.ingredientId
            }
        }
    }
}
