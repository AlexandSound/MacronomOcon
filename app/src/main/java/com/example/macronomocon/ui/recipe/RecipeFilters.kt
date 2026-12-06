package com.example.macronomocon.ui.recipe

import com.example.macronomocon.domain.model.Difficulty
import com.example.macronomocon.domain.model.MealType
import com.example.macronomocon.domain.model.Recipe

/** OR within each selection, AND across active categories (SRS 3.1.9). */
data class RecipeFilters(
    val mealTypes: Set<MealType> = emptySet(),
    val difficulties: Set<Difficulty> = emptySet(),
    val maxMinutes: Int? = null
) {
    init {
        require(maxMinutes == null || maxMinutes > 0)
    }

    val isActive: Boolean get() = mealTypes.isNotEmpty() ||
        difficulties.isNotEmpty() ||
        maxMinutes != null

    fun matches(recipe: Recipe): Boolean =
        (mealTypes.isEmpty() || (recipe.mealTypeKnown && recipe.mealType in mealTypes)) &&
            (
                difficulties.isEmpty() ||
                    (recipe.difficultyKnown && recipe.difficulty in difficulties)
                ) &&
            (
                maxMinutes == null ||
                    (recipe.completionTimeKnown && recipe.totalTime() in 1..maxMinutes)
                )
}
