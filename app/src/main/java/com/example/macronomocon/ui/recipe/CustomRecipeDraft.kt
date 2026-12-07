package com.example.macronomocon.ui.recipe

import com.example.macronomocon.domain.model.Difficulty
import com.example.macronomocon.domain.model.Ingredient
import com.example.macronomocon.domain.model.MealType
import com.example.macronomocon.domain.model.Recipe
import com.example.macronomocon.domain.model.RecipeIngredient
import java.net.URI
import java.text.NumberFormat
import java.util.Locale

/** One editable ingredient row. Amounts stay text so partial input is never lost. */
data class IngredientDraft(val name: String = "", val amount: String = "", val unit: String = "") {
    val isBlank: Boolean get() = name.isBlank() && amount.isBlank() && unit.isBlank()

    /** Accepts a comma or a point as the decimal separator. */
    fun parsedAmount(): Double? = amount.trim().replace(',', '.').toDoubleOrNull()
        ?.takeIf { it.isFinite() && it > 0 && it <= CustomRecipeDraft.MAX_AMOUNT }

    fun isValid(): Boolean = name.trim().length in 1..CustomRecipeDraft.MAX_NAME &&
        parsedAmount() != null &&
        unit.trim().length in 1..CustomRecipeDraft.MAX_UNIT
}

/** Form fields that can fail validation; each maps to one message in the editor. */
enum class DraftField {
    TITLE,
    PREP_TIME,
    COOK_TIME,
    SERVINGS,
    CUISINE,
    IMAGE_URL,
    INGREDIENTS,
    STEPS
}

/** [ingredientRows] and [stepRows] are indexes of rows that need correcting. */
data class DraftErrors(
    val fields: Set<DraftField> = emptySet(),
    val ingredientRows: Set<Int> = emptySet(),
    val stepRows: Set<Int> = emptySet()
) {
    val isEmpty: Boolean get() = fields.isEmpty() && ingredientRows.isEmpty() && stepRows.isEmpty()
}

/**
 * Editable copy of a custom recipe (SRS 3.1.24/3.1.25). Limits match the `custom_recipes`
 * checks, so a draft that passes [validate] is accepted by the database.
 */
data class CustomRecipeDraft(
    val title: String = "",
    val mealType: MealType = MealType.DINNER,
    val difficulty: Difficulty = Difficulty.EASY,
    val prepMinutes: String = "",
    val cookMinutes: String = "",
    val servings: String = "",
    val cuisine: String = "",
    val imageUrl: String = "",
    val ingredients: List<IngredientDraft> = listOf(IngredientDraft()),
    val steps: List<String> = listOf(""),
    /** Comma-separated, e.g. "Pot, Knife". */
    val tools: String = ""
) {
    companion object {
        const val MAX_TITLE = 200
        const val MAX_CUISINE = 100
        const val MAX_NAME = 100
        const val MAX_UNIT = 30
        const val MAX_STEP = 2000
        const val MAX_MINUTES = 10080
        const val MAX_SERVINGS = 100
        const val MAX_IMAGE_URL = 2048
        const val MAX_AMOUNT = 1_000_000.0
        const val CUSTOM_INGREDIENT_PREFIX = "custom:"

        fun from(recipe: Recipe): CustomRecipeDraft = CustomRecipeDraft(
            title = recipe.name,
            mealType = recipe.mealType,
            difficulty = recipe.difficulty,
            prepMinutes = recipe.prepTime.toString(),
            cookMinutes = recipe.cookTime.toString(),
            servings = recipe.servings?.toString().orEmpty(),
            cuisine = recipe.cuisine,
            imageUrl = recipe.imageUrl.orEmpty(),
            ingredients = recipe.requirements.map {
                IngredientDraft(it.ingredient.name, amountText(it.quantity), it.unit)
            }.ifEmpty { listOf(IngredientDraft()) },
            steps = recipe.instructions.ifEmpty { listOf("") },
            tools = recipe.toolsNeeded.joinToString(", ")
        )

        // Locale-independent and without a trailing ".0", so editing does not change amounts.
        private fun amountText(quantity: Double): String =
            NumberFormat.getNumberInstance(Locale.ROOT).apply {
                isGroupingUsed = false
                maximumFractionDigits = 6
            }.format(quantity)
    }

    fun updateIngredient(index: Int, row: IngredientDraft): CustomRecipeDraft =
        copy(ingredients = ingredients.mapIndexed { i, old -> if (i == index) row else old })

    fun addIngredient(): CustomRecipeDraft = copy(ingredients = ingredients + IngredientDraft())

    /** The last row is cleared rather than removed so the form always offers one row. */
    fun removeIngredient(index: Int): CustomRecipeDraft = copy(
        ingredients = ingredients.filterIndexed { i, _ -> i != index }
            .ifEmpty { listOf(IngredientDraft()) }
    )

    fun updateStep(index: Int, text: String): CustomRecipeDraft =
        copy(steps = steps.mapIndexed { i, old -> if (i == index) text else old })

    fun addStep(): CustomRecipeDraft = copy(steps = steps + "")

    fun removeStep(index: Int): CustomRecipeDraft =
        copy(steps = steps.filterIndexed { i, _ -> i != index }.ifEmpty { listOf("") })

    fun validate(): DraftErrors {
        val fields = mutableSetOf<DraftField>()
        if (title.trim().length !in 1..MAX_TITLE) fields += DraftField.TITLE
        if (minutes(prepMinutes) == null) fields += DraftField.PREP_TIME
        if (minutes(cookMinutes) == null) fields += DraftField.COOK_TIME
        if (servings.isNotBlank() && parsedServings() == null) fields += DraftField.SERVINGS
        if (cuisine.trim().length > MAX_CUISINE) fields += DraftField.CUISINE
        if (imageUrl.isNotBlank() && !isHttpsUrl(imageUrl.trim())) fields += DraftField.IMAGE_URL
        // Untouched rows are ignored; a partly filled row must be completed or removed.
        val ingredientRows = ingredients.indices.filter {
            !ingredients[it].isBlank && !ingredients[it].isValid()
        }.toSet()
        if (ingredients.none { !it.isBlank && it.isValid() }) fields += DraftField.INGREDIENTS
        val stepRows = steps.indices.filter { steps[it].trim().length > MAX_STEP }.toSet()
        if (steps.none { it.isNotBlank() }) fields += DraftField.STEPS
        return DraftErrors(fields, ingredientRows, stepRows)
    }

    /**
     * Builds the recipe to save. Ingredient IDs are kept from [existing] or reused from a
     * [pantry] ingredient with the same name, so cooking the recipe deducts that stock.
     * Other names get a stable `custom:` ID.
     */
    fun toRecipe(
        recipeId: String,
        pantry: List<Ingredient> = emptyList(),
        existing: Recipe? = null
    ): Recipe {
        require(validate().isEmpty) { "Recipe draft is invalid" }
        val known = existing?.requirements.orEmpty().map { it.ingredient } + pantry
        return Recipe(
            recipeId = recipeId,
            name = title.trim(),
            instructions = steps.map { it.trim() }.filter { it.isNotEmpty() },
            prepTime = requireNotNull(minutes(prepMinutes)),
            cookTime = requireNotNull(minutes(cookMinutes)),
            difficulty = difficulty,
            mealType = mealType,
            cuisine = cuisine.trim(),
            toolsNeeded = tools.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                .distinctBy { it.lowercase() },
            requirements = ingredients.filterNot { it.isBlank }.map { row ->
                val name = row.name.trim()
                val ingredient = known.firstOrNull { it.name.trim().equals(name, true) }
                    ?.let { Ingredient(it.ingredientId, name, category = it.category) }
                    ?: Ingredient(CUSTOM_INGREDIENT_PREFIX + name.lowercase(Locale.ROOT), name)
                RecipeIngredient(
                    ingredient,
                    requireNotNull(row.parsedAmount()),
                    row.unit.trim()
                )
            },
            imageUrl = imageUrl.trim().takeIf { it.isNotEmpty() },
            servings = parsedServings()
        )
    }

    private fun parsedServings(): Int? =
        servings.trim().toIntOrNull()?.takeIf { it in 1..MAX_SERVINGS }

    /** Blank means zero minutes. */
    private fun minutes(text: String): Int? = if (text.isBlank()) {
        0
    } else {
        text.trim().toIntOrNull()?.takeIf { it in 0..MAX_MINUTES }
    }

    private fun isHttpsUrl(text: String): Boolean = text.length <= MAX_IMAGE_URL &&
        runCatching {
            val uri = URI(text)
            uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
        }.getOrDefault(false)
}
