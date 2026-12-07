package com.example.macronomocon.domain.model

data class Recipe(
    val recipeId: String,
    val name: String,
    val instructions: List<String>,
    val prepTime: Int,
    val cookTime: Int,
    val difficulty: Difficulty,
    val mealType: MealType,
    val cuisine: String,
    val toolsNeeded: List<String>,
    val requirements: List<RecipeIngredient> = emptyList(),
    val imageUrl: String? = null,
    val requirementsComplete: Boolean = true,
    // Provider fallbacks remain displayable, but must not satisfy filters for missing data.
    val mealTypeKnown: Boolean = true,
    val difficultyKnown: Boolean = true,
    val completionTimeKnown: Boolean = true,
    /** Number of servings when known; provider recipes may leave it unset. */
    val servings: Int? = null,
    val comments: List<Comment> = emptyList()
) {
    companion object {
        /** Recipes with a total time under this many minutes count as quick. */
        const val QUICK_MAX_MINUTES = 20

        // Postgres generates UUIDs for custom recipes; provider recipes keep their own IDs.
        private val CUSTOM_ID = Regex(
            "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$"
        )

        fun isCustomId(recipeId: String): Boolean = CUSTOM_ID.matches(recipeId)
    }

    init {
        require(prepTime >= 0 && cookTime >= 0)
        require(prepTime.toLong() + cookTime <= Int.MAX_VALUE)
        require(servings == null || servings > 0)
    }

    /** Index-based edits support repeated ingredients, e.g. in a sauce and filling. */
    fun addIngredient(requirement: RecipeIngredient): Recipe =
        copy(requirements = requirements + requirement)

    fun updateIngredient(index: Int, requirement: RecipeIngredient): Recipe {
        require(index in requirements.indices) { "Unknown recipe ingredient" }
        return copy(
            requirements = requirements.mapIndexed { i, existing ->
                if (i == index) requirement else existing
            }
        )
    }

    fun removeIngredient(index: Int): Recipe {
        require(index in requirements.indices) { "Unknown recipe ingredient" }
        return copy(requirements = requirements.filterIndexed { i, _ -> i != index })
    }

    /**
     * The recipe owns its comments (composition); replacing the list keeps them in order
     * (SRS 3.1.20-3.1.22).
     */
    fun replaceComments(comments: List<Comment>): Recipe = copy(comments = comments)

    /** Adds a published comment (SRS 3.1.20); one with the same ID is replaced. */
    fun addComment(comment: Comment): Recipe =
        copy(comments = comments.filterNot { it.commentId == comment.commentId } + comment)

    /** Replaces a comment the recipe already holds, such as after a like (SRS 3.1.22). */
    fun updateComment(comment: Comment): Recipe {
        require(comments.any { it.commentId == comment.commentId }) { "Unknown comment" }
        return copy(
            comments = comments.map { if (it.commentId == comment.commentId) comment else it }
        )
    }

    /** Removes a deleted comment (SRS 3.1.21). */
    fun removeComment(comment: Comment): Recipe =
        copy(comments = comments.filterNot { it.commentId == comment.commentId })

    fun totalTime(): Int = prepTime + cookTime

    fun getIngredients(): List<Ingredient> = requirements.map {
        it.ingredient
    }.distinctBy { it.ingredientId }

    fun matchCount(items: List<PantryItem>): Int {
        val available = items.filter { it.quantity > 0 }.map { it.ingredient.ingredientId }.toSet()
        return getIngredients().count { it.ingredientId in available }
    }

    fun isQuick(): Boolean = totalTime() < QUICK_MAX_MINUTES

    fun isCustom(): Boolean = isCustomId(recipeId)

    /** A [new] recipe has no ID until the backend assigns one on insert. */
    fun hasRequiredInfo(new: Boolean = false): Boolean = (new || recipeId.isNotBlank()) &&
        name.isNotBlank() &&
        instructions.isNotEmpty() &&
        instructions.all { it.isNotBlank() } &&
        requirements.isNotEmpty()
}
