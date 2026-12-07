package com.example.macronomocon.ui.pantry

import com.example.macronomocon.data.api.IngredientApiClient
import com.example.macronomocon.data.api.IngredientApiFactory
import com.example.macronomocon.data.repository.AccountRepository
import com.example.macronomocon.data.repository.IngredientRepository
import com.example.macronomocon.domain.model.AuthenticationResult
import com.example.macronomocon.domain.model.Comment
import com.example.macronomocon.domain.model.Ingredient
import com.example.macronomocon.domain.model.Pantry
import com.example.macronomocon.domain.model.PantryItem
import com.example.macronomocon.domain.model.Recipe
import com.example.macronomocon.domain.model.User
import com.example.macronomocon.domain.model.UserPreferences

/** Shared fakes for the pantry use cases (SRS 3.1.6 add by camera, 3.1.7 mark as cooked). */
class PantryFixture {
    val rice = Ingredient("rice", "Rice", "0123456789012")
    val pantry = Pantry()
    val user = User("user", "a@example.com", "A", pantry = pantry)
    var signedIn: User? = user

    // Ingredient API: records every transport call so tests can prove it was (not) used.
    val lookups = mutableListOf<String>()
    val searches = mutableListOf<String>()
    var lookup: suspend (String) -> List<Ingredient> = { listOf(rice) }
    var search: suspend (String) -> List<Ingredient> = { listOf(rice) }
    val api = object : IngredientApiClient {
        override suspend fun lookupBarcode(barcode: String): List<Ingredient> {
            lookups += barcode
            return lookup(barcode)
        }
        override suspend fun searchIngredients(query: String): List<Ingredient> {
            searches += query
            return search(query)
        }
    }
    val ingredients = IngredientRepository(
        object : IngredientApiFactory {
            override fun createClient(): IngredientApiClient = api
        }
    )

    // Account repository: pantry persistence and the atomic meal commit.
    val saved = mutableListOf<PantryItem>()
    val deleted = mutableListOf<PantryItem>()
    val commits = mutableListOf<Pair<List<PantryItem>, List<PantryItem>>>()
    var loads = 0
    var save: suspend (PantryItem) -> Unit = { saved += it }
    var commit: suspend (List<PantryItem>, List<PantryItem>) -> List<PantryItem> =
        { _, after -> after }
    var load: suspend () -> List<PantryItem> = { pantry.items }
    val accounts = object : AccountRepository {
        override suspend fun register(email: String, password: String) = Unit
        override suspend fun authenticate(email: String, password: String) =
            AuthenticationResult.SignedIn(user)
        override suspend fun verifyOtp(code: String) = user
        override suspend fun signOut() = Unit
        override suspend fun findUser() = signedIn
        override suspend fun saveUser(user: User) = user
        override suspend fun savePreferences(preferences: UserPreferences) = user
        override suspend fun deleteUser() = Unit
        override suspend fun loadPantryItems(): List<PantryItem> {
            loads++
            return load()
        }
        override suspend fun savePantryItem(item: PantryItem) = save(item)
        override suspend fun deletePantryItem(item: PantryItem) {
            deleted += item
        }
        override suspend fun commitMeal(
            before: List<PantryItem>,
            after: List<PantryItem>
        ): List<PantryItem> {
            commits += before to after
            return commit(before, after)
        }
        override suspend fun loadComments(recipe: Recipe): Recipe = recipe
        override suspend fun publishComment(
            recipe: Recipe,
            text: String,
            imageUrl: String?
        ): Comment = error("Comments are not used by the pantry")
        override suspend fun deleteComment(comment: Comment) = Unit
        override suspend fun likeComment(comment: Comment) = comment
    }
}
