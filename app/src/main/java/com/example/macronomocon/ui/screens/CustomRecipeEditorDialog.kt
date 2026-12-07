package com.example.macronomocon.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.macronomocon.R
import com.example.macronomocon.domain.model.Difficulty
import com.example.macronomocon.domain.model.Ingredient
import com.example.macronomocon.domain.model.MealType
import com.example.macronomocon.domain.model.Recipe
import com.example.macronomocon.ui.common.ViewState
import com.example.macronomocon.ui.components.StateFeedback
import com.example.macronomocon.ui.components.WarmButton
import com.example.macronomocon.ui.components.difficultyLabel
import com.example.macronomocon.ui.components.mealLabel
import com.example.macronomocon.ui.recipe.CustomRecipeDraft
import com.example.macronomocon.ui.recipe.CustomRecipeEditorViewModel
import com.example.macronomocon.ui.recipe.DraftErrors
import com.example.macronomocon.ui.recipe.DraftField
import com.example.macronomocon.ui.recipe.IngredientDraft
import com.example.macronomocon.ui.recipe.RecipeState
import kotlinx.coroutines.launch

/**
 * Full-screen form to create a recipe, or edit the owned custom [recipe] (SRS 3.1.24/3.1.25).
 * [saveState] reports the save request; [onSave] returns true once the recipe is stored.
 * Unsaved input survives recreation and is discarded when the form closes.
 */
@Composable
fun CustomRecipeEditorDialog(
    recipe: Recipe?,
    saveState: ViewState<RecipeState>,
    pantry: List<Ingredient>,
    onSave: suspend (Recipe) -> Boolean,
    onDismissError: () -> Unit,
    onDismiss: () -> Unit,
    // Scoping the draft to the signed-in user keeps it from leaking into another session.
    sessionKey: String? = null,
    editor: CustomRecipeEditorViewModel = viewModel(key = "$EDITOR_KEY-$sessionKey") {
        CustomRecipeEditorViewModel()
    }
) {
    val state by editor.uiState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    // A recreated screen keeps its unsaved draft; a different recipe starts a fresh form.
    LaunchedEffect(recipe?.recipeId) {
        if (!editor.isEditing(recipe?.recipeId)) editor.start(recipe)
    }
    val busy = saveState.isLoading
    fun close() {
        editor.reset()
        onDismiss()
    }
    Dialog(
        onDismissRequest = { if (!busy) close() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState())
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        stringResource(
                            if (recipe == null) R.string.new_recipe else R.string.edit_recipe_title
                        ),
                        style = MaterialTheme.typography.headlineLarge
                    )
                    StateFeedback(saveState, onDismissError)
                    RecipeDraftFields(state.draft, state.errors, editor::edit)
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = ::close, enabled = !busy) {
                            Text(stringResource(R.string.cancel))
                        }
                        WarmButton(
                            stringResource(R.string.save_custom_recipe),
                            {
                                editor.submit(pantry)?.let { draft ->
                                    scope.launch { if (onSave(draft)) close() }
                                }
                            },
                            Modifier.weight(1f),
                            enabled = !busy
                        )
                    }
                }
            }
        }
    }
}

private const val EDITOR_KEY = "custom-recipe-editor"

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecipeDraftFields(
    draft: CustomRecipeDraft,
    errors: DraftErrors,
    onEdit: ((CustomRecipeDraft) -> CustomRecipeDraft) -> Unit
) {
    DraftTextField(
        draft.title,
        { value -> onEdit { it.copy(title = value) } },
        stringResource(R.string.recipe_title_label),
        error = R.string.recipe_title_error.takeIf { DraftField.TITLE in errors.fields }
    )
    Text(
        stringResource(R.string.recipe_meal_type_label),
        style = MaterialTheme.typography.titleMedium
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MealType.entries.forEach { meal ->
            FilterChip(
                selected = draft.mealType == meal,
                onClick = { onEdit { it.copy(mealType = meal) } },
                label = { Text(mealLabel(meal)) }
            )
        }
    }
    Text(
        stringResource(R.string.recipe_difficulty_label),
        style = MaterialTheme.typography.titleMedium
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Difficulty.entries.forEach { difficulty ->
            FilterChip(
                selected = draft.difficulty == difficulty,
                onClick = { onEdit { it.copy(difficulty = difficulty) } },
                label = { Text(difficultyLabel(difficulty)) }
            )
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        DraftTextField(
            draft.prepMinutes,
            { value -> onEdit { it.copy(prepMinutes = value) } },
            stringResource(R.string.recipe_prep_label),
            Modifier.weight(1f),
            error = R.string.recipe_minutes_error.takeIf { DraftField.PREP_TIME in errors.fields },
            keyboardType = KeyboardType.Number
        )
        DraftTextField(
            draft.cookMinutes,
            { value -> onEdit { it.copy(cookMinutes = value) } },
            stringResource(R.string.recipe_cook_label),
            Modifier.weight(1f),
            error = R.string.recipe_minutes_error.takeIf { DraftField.COOK_TIME in errors.fields },
            keyboardType = KeyboardType.Number
        )
    }
    DraftTextField(
        draft.servings,
        { value -> onEdit { it.copy(servings = value) } },
        stringResource(R.string.recipe_servings_label),
        error = R.string.recipe_servings_error.takeIf { DraftField.SERVINGS in errors.fields },
        keyboardType = KeyboardType.Number
    )
    DraftTextField(
        draft.cuisine,
        { value -> onEdit { it.copy(cuisine = value) } },
        stringResource(R.string.recipe_cuisine_label),
        error = R.string.recipe_cuisine_error.takeIf { DraftField.CUISINE in errors.fields }
    )
    Text(
        stringResource(R.string.recipe_ingredients_label),
        style = MaterialTheme.typography.titleLarge
    )
    draft.ingredients.forEachIndexed { index, row ->
        IngredientRow(
            index,
            row,
            invalid = index in errors.ingredientRows,
            onChange = { changed -> onEdit { it.updateIngredient(index, changed) } },
            onRemove = { onEdit { it.removeIngredient(index) } }
        )
    }
    if (DraftField.INGREDIENTS in errors.fields) ErrorText(R.string.recipe_ingredients_error)
    TextButton(onClick = { onEdit { it.addIngredient() } }) {
        Text(stringResource(R.string.add_recipe_ingredient))
    }
    Text(stringResource(R.string.recipe_steps_label), style = MaterialTheme.typography.titleLarge)
    draft.steps.forEachIndexed { index, step ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            DraftTextField(
                step,
                { value -> onEdit { it.updateStep(index, value) } },
                stringResource(R.string.recipe_step_label, index + 1),
                Modifier.weight(1f),
                error = R.string.recipe_step_error.takeIf { index in errors.stepRows },
                singleLine = false
            )
            RemoveButton(stringResource(R.string.remove_recipe_step, index + 1)) {
                onEdit { it.removeStep(index) }
            }
        }
    }
    if (DraftField.STEPS in errors.fields) ErrorText(R.string.recipe_steps_error)
    TextButton(onClick = { onEdit { it.addStep() } }) {
        Text(stringResource(R.string.add_recipe_step))
    }
    DraftTextField(
        draft.tools,
        { value -> onEdit { it.copy(tools = value) } },
        stringResource(R.string.recipe_tools_label),
        help = R.string.recipe_tools_help
    )
    DraftTextField(
        draft.imageUrl,
        { value -> onEdit { it.copy(imageUrl = value) } },
        stringResource(R.string.recipe_image_label),
        error = R.string.recipe_image_error.takeIf { DraftField.IMAGE_URL in errors.fields },
        help = R.string.recipe_image_help,
        keyboardType = KeyboardType.Uri
    )
}

@Composable
private fun IngredientRow(
    index: Int,
    row: IngredientDraft,
    invalid: Boolean,
    onChange: (IngredientDraft) -> Unit,
    onRemove: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            DraftTextField(
                row.name,
                { onChange(row.copy(name = it)) },
                stringResource(R.string.recipe_ingredient_name),
                Modifier.weight(1f),
                isError = invalid
            )
            RemoveButton(stringResource(R.string.remove_recipe_ingredient, index + 1), onRemove)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DraftTextField(
                row.amount,
                { onChange(row.copy(amount = it)) },
                stringResource(R.string.recipe_ingredient_amount),
                Modifier.weight(1f),
                isError = invalid,
                keyboardType = KeyboardType.Decimal
            )
            DraftTextField(
                row.unit,
                { onChange(row.copy(unit = it)) },
                stringResource(R.string.recipe_ingredient_unit),
                Modifier.weight(1f),
                isError = invalid
            )
        }
        if (invalid) ErrorText(R.string.recipe_ingredient_row_error)
    }
}

@Composable
private fun DraftTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    error: Int? = null,
    help: Int? = null,
    isError: Boolean = error != null,
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true
) {
    val message = error ?: help
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        label = { Text(label) },
        isError = isError,
        singleLine = singleLine,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        supportingText = message?.let { { Text(stringResource(it)) } }
    )
}

@Composable
private fun RemoveButton(description: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(painterResource(R.drawable.ic_close), contentDescription = description)
    }
}

@Composable
private fun ErrorText(message: Int) {
    Text(
        stringResource(message),
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodySmall
    )
}
