package com.example.macronomocon.data.supabase

import android.util.Log
import com.example.macronomocon.data.repository.RecipeUserDataSource
import com.example.macronomocon.domain.model.BlockedRecipe
import com.example.macronomocon.domain.model.Recipe
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import java.util.UUID
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Owner-only bookmarks and custom recipes using the application's authenticated connection. */
class SupabaseRecipeUserData(private val connection: SupabaseConnection) : RecipeUserDataSource {
    private val client get() = connection.client

    companion object {
        const val TABLE = "recipe_bookmarks"
        const val CUSTOM_TABLE = "custom_recipes"
        const val SHARED_TABLE = "shared_recipes"
        const val DEEP_LINK_SCHEME = "macronomocon"
        const val DEEP_LINK_HOST = "recipe"
        private const val LOG_TAG = "SupabaseRecipeUserData"
    }

    override suspend fun blockedRecipeIds(): Set<String> = bookmarkIds(connection, "blocked")

    override suspend fun setFavorite(recipe: Recipe, value: Boolean) = upsert(recipe.recipeId) {
        put("favorite", value)
        put("title", recipe.name)
        put("image_url", recipe.imageUrl.orEmpty())
    }

    override suspend fun blockRecipe(recipe: Recipe) = upsert(recipe.recipeId) {
        put("blocked", true)
        put("title", recipe.name)
        put("image_url", recipe.imageUrl.orEmpty())
    }

    override suspend fun blockedRecipes(): List<BlockedRecipe> = connection.createQuery(TABLE)
        .select(mapOf("blocked" to "true")).map { row ->
            BlockedRecipe(
                row.getValue("recipe_id").let { (it as JsonPrimitive).content },
                (row["title"] as? JsonPrimitive)?.takeUnless {
                    it is kotlinx.serialization.json.JsonNull
                }?.content.orEmpty()
            )
        }

    // Only change the block flag: a saved bookmark and its metadata must survive unblocking.
    override suspend fun unblockRecipe(recipeId: String) =
        upsert(recipeId) { put("blocked", false) }

    // Postgres assigns recipe_id and user_id; returning the row gives the new ID back.
    override suspend fun saveCustom(recipe: Recipe): Recipe = CustomRecipeMapper.recipe(
        client.from(CUSTOM_TABLE).insert(CustomRecipeMapper.row(recipe)) { select() }
            .decodeSingle<JsonObject>()
    )

    // RLS limits every custom_recipes query to the signed-in user's rows.
    override suspend fun customRecipes(): List<Recipe> = client.from(CUSTOM_TABLE).select {
        order("created_at", Order.DESCENDING)
    }.decodeList<JsonObject>().map(CustomRecipeMapper::recipe)

    override suspend fun findCustom(recipeId: String): Recipe = CustomRecipeMapper.recipe(
        client.from(CUSTOM_TABLE).select { filter { eq("recipe_id", recipeId) } }
            .decodeSingle<JsonObject>()
    )

    // Fails when no row matched, so editing someone else's recipe is reported, not ignored.
    override suspend fun updateCustom(recipe: Recipe): Recipe = CustomRecipeMapper.recipe(
        client.from(CUSTOM_TABLE).update(CustomRecipeMapper.row(recipe)) {
            select()
            filter { eq("recipe_id", recipe.recipeId) }
        }.decodeSingle<JsonObject>()
    )

    // RLS limits the delete to the owner's row; a trigger removes the recipe's comments.
    // Requiring the returned row reports a filtered delete instead of silently succeeding.
    override suspend fun deleteCustom(recipeId: String) {
        val deleted = connection.createQuery(CUSTOM_TABLE).delete(mapOf("recipe_id" to recipeId))
        check(deleted.size == 1) { "Recipe was not deleted" }
    }

    override suspend fun createShareLink(recipeId: String): String {
        val user = connection.client.auth.currentUserOrNull()
        val shareId = UUID.randomUUID().toString()
        if (user != null) {
            runCatching {
                connection.createQuery(SHARED_TABLE).insert(
                    buildJsonObject {
                        put("id", shareId)
                        put("user_id", user.id)
                        put("recipe_id", recipeId)
                    }
                )
            }.onFailure { Log.w(LOG_TAG, "shared_recipes insert failed", it) }
        }
        // The link opens the recipe by ID; the shared_recipes row only records who shared what.
        return "$DEEP_LINK_SCHEME://$DEEP_LINK_HOST?id=$recipeId"
    }

    private suspend fun upsert(recipeId: String, values: JsonObjectBuilder.() -> Unit) {
        val userId = requireNotNull(connection.client.auth.currentUserOrNull()).id
        // Merges only the given columns, so favoriting never clears a block and vice versa.
        connection.createQuery(TABLE).upsert(
            buildJsonObject {
                put("user_id", userId)
                put("recipe_id", recipeId)
                values()
            },
            onConflict = "user_id,recipe_id"
        )
    }
}

/** IDs of the signed-in user's bookmarks where [column] is true. */
internal suspend fun bookmarkIds(connection: SupabaseConnection, column: String): Set<String> =
    connection.createQuery(
        SupabaseRecipeUserData.TABLE
    ).select(mapOf(column to "true")).mapNotNull {
        (it["recipe_id"] as? JsonPrimitive)?.content
    }.toSet()
