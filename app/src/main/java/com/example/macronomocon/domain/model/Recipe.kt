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
    val requirementsComplete: Boolean = true
) {
    companion object {
        /** Recipes with a total time under this many minutes count as quick. */
        const val QUICK_MAX_MINUTES = 20
    }

    init {
        require(prepTime >= 0 && cookTime >= 0)
        require(prepTime.toLong() + cookTime <= Int.MAX_VALUE)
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

    fun totalTime(): Int = prepTime + cookTime

    fun getIngredients(): List<Ingredient> = requirements.map {
        it.ingredient
    }.distinctBy { it.ingredientId }

    fun matchCount(items: List<PantryItem>): Int {
        val available = items.filter { it.quantity > 0 }.map { it.ingredient.ingredientId }.toSet()
        return getIngredients().count { it.ingredientId in available }
    }

    fun isQuick(): Boolean = totalTime() < QUICK_MAX_MINUTES

    fun hasRequiredInfo(): Boolean = recipeId.isNotBlank() &&
        name.isNotBlank() &&
        instructions.isNotEmpty() &&
        instructions.all { it.isNotBlank() } &&
        requirements.isNotEmpty()
}
