package com.example.macronomocon.data.mock

import android.content.res.Resources
import androidx.annotation.VisibleForTesting
import com.example.macronomocon.data.api.RecipeApiClient
import com.example.macronomocon.data.repository.AccountRepository
import com.example.macronomocon.data.repository.IngredientRepository
import com.example.macronomocon.data.repository.RecipeRepository
import com.example.macronomocon.data.repository.RecipeUserDataSource
import com.example.macronomocon.data.scanner.BarcodeScanner
import com.example.macronomocon.data.settings.InMemoryAppearanceSettings
import com.example.macronomocon.di.AppContainer
import com.example.macronomocon.domain.model.AuthenticationResult
import com.example.macronomocon.domain.model.BlockedRecipe
import com.example.macronomocon.domain.model.Comment
import com.example.macronomocon.domain.model.Ingredient
import com.example.macronomocon.domain.model.Pantry
import com.example.macronomocon.domain.model.PantryItem
import com.example.macronomocon.domain.model.Recipe
import com.example.macronomocon.domain.model.User
import com.example.macronomocon.domain.model.UserPreferences
import java.util.UUID
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * One in-memory session per container. No network, credentials, or disk writes. The app uses the
 * process-wide [getInstance]; tests construct isolated containers directly.
 */
class MockAppContainer @VisibleForTesting internal constructor(private val seed: MockSeed) :
    AppContainer {
    companion object {
        const val SHARE_BASE_URL = "https://example.com/recipes/"

        @Volatile
        private var instance: MockAppContainer? = null

        /** Repository Singleton: every screen in the process shares one set of repositories. */
        fun getInstance(resources: Resources): MockAppContainer = instance ?: synchronized(this) {
            instance ?: MockAppContainer(mockSeed(resources)).also { instance = it }
        }
    }

    private val lock = Mutex()
    override val appearance = InMemoryAppearanceSettings()
    private fun initialUser() = seed.user.copy(pantry = Pantry(seed.pantryItems))
    private var user: User? = initialUser()
    private val catalog = seed.recipes.map { it.replaceComments(emptyList()) }
        .associateBy { it.recipeId }.toMutableMap()

    // Shared by every account in this container, like the server's comments table.
    private val discussion = seed.recipes.associate { it.recipeId to it.comments }.toMutableMap()

    private fun recipeOf(comment: Comment): String =
        discussion.entries.first { (_, comments) ->
            comments.any { it.commentId == comment.commentId }
        }.key

    private fun stored(comment: Comment): Comment =
        discussion.getValue(recipeOf(comment)).single { it.commentId == comment.commentId }

    override val accounts = object : AccountRepository {
        override suspend fun register(email: String, password: String) = lock.withLock {
            user = initialUser().copy(email = email)
        }
        override suspend fun authenticate(email: String, password: String) = lock.withLock {
            val profile = (user ?: initialUser()).copy(email = email)
            user = profile
            AuthenticationResult.SignedIn(profile)
        }
        override suspend fun verifyOtp(code: String): User = lock.withLock { requireNotNull(user) }
        override suspend fun signOut() = lock.withLock { user = null }
        override suspend fun findUser(): User? = lock.withLock { user }
        override suspend fun saveUser(user: User): User = lock.withLock {
            require(user.userId == this@MockAppContainer.user?.userId)
            user.also { this@MockAppContainer.user = it }
        }
        override suspend fun savePreferences(preferences: UserPreferences): User = lock.withLock {
            requireNotNull(user).updatePreferences(preferences).also { user = it }
        }
        override suspend fun deleteUser() = lock.withLock {
            val id = user?.userId
            // Mirrors the server's on delete cascade for both comments and comment_likes.
            discussion.replaceAll { _, comments ->
                comments.filterNot { it.authorId == id }
                    .map { it.copy(likedByUserIds = it.likedByUserIds - id.orEmpty()) }
            }
            user = null
        }

        // The pantry already lives on the in-memory User, so there is nothing else to persist.
        override suspend fun loadPantryItems(): List<PantryItem> = lock.withLock {
            user?.pantry?.items.orEmpty()
        }
        override suspend fun savePantryItem(item: PantryItem) = Unit
        override suspend fun deletePantryItem(item: PantryItem) = Unit

        override suspend fun commitMeal(
            before: List<PantryItem>,
            after: List<PantryItem>
        ): List<PantryItem> = lock.withLock {
            val owner = requireNotNull(user)
            require(owner.pantry.items == before) { "Inventory changed" }
            owner.replacePantryItems(after)
            owner.pantry.items
        }

        override suspend fun loadComments(recipe: Recipe): Recipe = lock.withLock {
            recipe.replaceComments(
                discussion[recipe.recipeId].orEmpty().sortedBy { it.timestamp }
            )
        }
        override suspend fun publishComment(
            recipe: Recipe,
            text: String,
            imageUrl: String?
        ): Comment = lock.withLock {
            require(catalog.containsKey(recipe.recipeId))
            val author = requireNotNull(user)
            Comment(
                UUID.randomUUID().toString(),
                author.userId,
                text.trim(),
                imageUrl?.trim()?.takeIf { it.isNotEmpty() },
                authorName = author.displayName
            ).also {
                discussion[recipe.recipeId] = discussion[recipe.recipeId].orEmpty() + it
            }
        }
        override suspend fun deleteComment(comment: Comment) = lock.withLock {
            require(stored(comment).isAuthor(requireNotNull(user)))
            val recipeId = recipeOf(comment)
            discussion[recipeId] =
                discussion.getValue(recipeId).filterNot { it.commentId == comment.commentId }
        }
        override suspend fun likeComment(comment: Comment): Comment = lock.withLock {
            val recipeId = recipeOf(comment)
            stored(comment).like(requireNotNull(user)).also { liked ->
                discussion[recipeId] = discussion.getValue(recipeId).map {
                    if (it.commentId == liked.commentId) liked else it
                }
            }
        }
    }
    override val ingredients = IngredientRepository(MockIngredientApiFactory(seed.ingredients))
    override val recipes = RecipeRepository(
        object : RecipeApiClient {
            override suspend fun findByIngredients(
                items: List<Ingredient>,
                preferences: UserPreferences
            ): List<Recipe> = lock.withLock {
                val ids = items.map { it.ingredientId }.toSet()
                catalog.values.filter { r -> r.getIngredients().any { it.ingredientId in ids } }
                    .sortedByDescending { r ->
                        r.getIngredients().count { it.ingredientId in ids }
                    }
            }
            override suspend fun searchRecipes(
                query: String,
                preferences: UserPreferences
            ): List<Recipe> = lock.withLock {
                catalog.values.filter { it.name.contains(query, ignoreCase = true) }
            }
            override suspend fun getRecipe(recipeId: String): Recipe = lock.withLock {
                requireNotNull(catalog[recipeId])
            }
        },
        object : RecipeUserDataSource {
            override suspend fun blockedRecipeIds(): Set<String> = lock.withLock {
                user?.blockedRecipeIds.orEmpty()
            }
            override suspend fun setFavorite(recipe: Recipe, value: Boolean) = lock.withLock {
                val profile = requireNotNull(user)
                user = profile.copy(
                    favoriteRecipeIds = if (value) {
                        profile.favoriteRecipeIds + recipe.recipeId
                    } else {
                        profile.favoriteRecipeIds - recipe.recipeId
                    }
                )
            }
            override suspend fun blockRecipe(recipe: Recipe) = lock.withLock {
                val recipeId = recipe.recipeId
                require(catalog.containsKey(recipeId))
                val profile = requireNotNull(user)
                user = profile.copy(blockedRecipeIds = profile.blockedRecipeIds + recipeId)
            }
            override suspend fun blockedRecipes(): List<BlockedRecipe> = lock.withLock {
                requireNotNull(user).blockedRecipeIds.map {
                    BlockedRecipe(it, catalog[it]?.name.orEmpty())
                }
            }
            override suspend fun unblockRecipe(recipeId: String) = lock.withLock {
                val profile = requireNotNull(user)
                user = profile.copy(blockedRecipeIds = profile.blockedRecipeIds - recipeId)
            }
            override suspend fun saveCustom(recipe: Recipe): Recipe = lock.withLock {
                val saved = recipe.copy(recipeId = UUID.randomUUID().toString())
                catalog[saved.recipeId] = saved
                saved
            }
            override suspend fun customRecipes(): List<Recipe> = lock.withLock {
                catalog.values.filter { it.isCustom() }.reversed()
            }
            override suspend fun findCustom(recipeId: String): Recipe = lock.withLock {
                requireNotNull(catalog[recipeId]?.takeIf { it.isCustom() })
            }
            override suspend fun updateCustom(recipe: Recipe): Recipe = lock.withLock {
                require(catalog[recipe.recipeId]?.isCustom() == true)
                catalog[recipe.recipeId] = recipe
                recipe
            }
            override suspend fun deleteCustom(recipeId: String) = lock.withLock {
                require(catalog[recipeId]?.isCustom() == true)
                catalog.remove(recipeId)
                // Mirrors the server trigger that removes the recipe's comments and bookmarks.
                discussion.remove(recipeId)
                user = user?.let {
                    it.copy(
                        favoriteRecipeIds = it.favoriteRecipeIds - recipeId,
                        blockedRecipeIds = it.blockedRecipeIds - recipeId
                    )
                }
            }
            override suspend fun createShareLink(recipeId: String): String =
                SHARE_BASE_URL + recipeId
        }
    )
    override fun barcodeScanner(): BarcodeScanner = DemoBarcodeScanner(MockSeed.DEMO_BARCODE)
}
