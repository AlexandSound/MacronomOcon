package com.example.macronomocon.ui.recipe

import androidx.lifecycle.ViewModel
import com.example.macronomocon.domain.model.Ingredient
import com.example.macronomocon.domain.model.Recipe
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * [original] is null while creating a recipe. Errors are shown only after the first save
 * attempt ([submitted]), then kept current as the user corrects the form.
 */
data class CustomRecipeEditorState(
    val active: Boolean = false,
    val original: Recipe? = null,
    val draft: CustomRecipeDraft = CustomRecipeDraft(),
    val errors: DraftErrors = DraftErrors(),
    val submitted: Boolean = false
) {
    val isNew: Boolean get() = original == null
}

/**
 * Holds the create/edit form so it survives configuration changes. Saving is left to
 * [RecipeViewModel], which owns the repository and the recipe lists.
 */
class CustomRecipeEditorViewModel : ViewModel() {
    private val mutableState = MutableStateFlow(CustomRecipeEditorState())
    val uiState = mutableState.asStateFlow()

    /** Starts a new form, or an edit of the owned custom [recipe]. */
    fun start(recipe: Recipe? = null) {
        require(recipe == null || recipe.isCustom()) { "Only custom recipes can be edited" }
        mutableState.value = CustomRecipeEditorState(
            active = true,
            original = recipe,
            draft = recipe?.let(CustomRecipeDraft::from) ?: CustomRecipeDraft()
        )
    }

    /** True when the form is already open for [recipeId] (null for a new recipe). */
    fun isEditing(recipeId: String?): Boolean =
        uiState.value.active && uiState.value.original?.recipeId == recipeId

    fun edit(transform: (CustomRecipeDraft) -> CustomRecipeDraft) = mutableState.update {
        val draft = transform(it.draft)
        it.copy(draft = draft, errors = if (it.submitted) draft.validate() else DraftErrors())
    }

    /** Returns the recipe to save, or null and shows what needs correcting. */
    fun submit(pantry: List<Ingredient> = emptyList()): Recipe? {
        val state = uiState.value
        val errors = state.draft.validate()
        mutableState.update { it.copy(errors = errors, submitted = true) }
        if (!errors.isEmpty) return null
        return state.draft.toRecipe(state.original?.recipeId.orEmpty(), pantry, state.original)
    }

    fun reset() {
        mutableState.value = CustomRecipeEditorState()
    }
}
