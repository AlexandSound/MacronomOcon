package com.example.macronomocon.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.macronomocon.R
import com.example.macronomocon.domain.model.Difficulty
import com.example.macronomocon.domain.model.MealType
import com.example.macronomocon.domain.model.PantryItem
import com.example.macronomocon.domain.model.Recipe
import com.example.macronomocon.ui.common.ViewState
import com.example.macronomocon.ui.components.EmptyState
import com.example.macronomocon.ui.components.RecipeCard
import com.example.macronomocon.ui.components.ScreenHeading
import com.example.macronomocon.ui.components.SpoonacularAttribution
import com.example.macronomocon.ui.components.StateFeedback
import com.example.macronomocon.ui.components.WarmButton
import com.example.macronomocon.ui.components.needsSpoonacularAttribution
import com.example.macronomocon.ui.recipe.RecipeState

enum class RecipeFilter { ALL, SAVED, MINE, BLOCKED }

@Composable
fun RecipesScreen(
    state: ViewState<RecipeState>,
    pantry: List<PantryItem>,
    favorites: Set<String>,
    filter: RecipeFilter,
    onFilter: (RecipeFilter) -> Unit,
    onSearch: (String) -> Unit,
    onOpen: (Recipe) -> Unit,
    onDismiss: () -> Unit,
    onApplyFilters: (Set<MealType>, Set<Difficulty>, Int?) -> Unit = { _, _, _ -> },
    onUnblock: (String) -> Unit = {},
    onReloadBlocked: () -> Unit = {},
    onCreateRecipe: () -> Unit = {},
    onClearIngredientFocus: () -> Unit = {}
) {
    var showFilters by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    // Results from selected pantry items (SRS 3.1.19) replace any earlier search, so drop its text.
    var shownFocus by rememberSaveable { mutableStateOf(state.data.ingredientFocus) }
    LaunchedEffect(state.data.ingredientFocus) {
        val focus = state.data.ingredientFocus
        if (focus != shownFocus) {
            shownFocus = focus
            if (focus.isNotEmpty()) query = ""
        }
    }
    val visible = state.data.recipes.filter { recipe ->
        when (filter) {
            RecipeFilter.ALL -> true
            RecipeFilter.BLOCKED -> false
            RecipeFilter.SAVED -> recipe.recipeId in favorites
            RecipeFilter.MINE -> recipe.isCustom()
        }
    }
    LazyColumn(
        contentPadding = PaddingValues(24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            ScreenHeading(
                stringResource(R.string.recipes_title),
                stringResource(R.string.recipes_subtitle)
            )
        }
        // Search looks up provider recipes, so it is hidden for the user's own collection.
        if (filter != RecipeFilter.BLOCKED && filter != RecipeFilter.MINE) {
            item {
                OutlinedTextField(query, {
                    query = it
                }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = {
                    Text(stringResource(R.string.search_recipes))
                }, trailingIcon = {
                    TextButton(onClick = {
                        onSearch(query)
                    }, enabled = !state.isLoading) { Text(stringResource(R.string.search)) }
                })
            }
        }
        item {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RecipeFilter.entries.forEach { option ->
                    FilterChip(
                        selected = filter == option,
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = filter == option,
                            selectedBorderColor = MaterialTheme.colorScheme.primary,
                            selectedBorderWidth = 2.dp
                        ),
                        onClick = { onFilter(option) },
                        label = {
                            Text(
                                when (option) {
                                    RecipeFilter.ALL -> stringResource(R.string.for_you)
                                    RecipeFilter.SAVED -> stringResource(R.string.saved_recipes)
                                    RecipeFilter.MINE -> stringResource(R.string.my_recipes_tab)
                                    RecipeFilter.BLOCKED -> stringResource(
                                        R.string.blocked_recipes_tab
                                    )
                                }
                            )
                        }
                    )
                }
            }
        }
        if (filter == RecipeFilter.ALL && state.data.ingredientFocus.isNotEmpty()) {
            item {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(
                            R.string.recipes_using_selected,
                            state.data.ingredientFocus.joinToString(", ")
                        ),
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium
                    )
                    TextButton(onClick = onClearIngredientFocus, enabled = !state.isLoading) {
                        Text(stringResource(R.string.show_all_recommendations))
                    }
                }
            }
        }
        if (filter == RecipeFilter.BLOCKED) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(R.string.blocked_recipes_title),
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(stringResource(R.string.blocked_recipes_body))
                    StateFeedback(state, onDismiss)
                    if (state.errorMessage != null) {
                        TextButton(onClick = onReloadBlocked, enabled = !state.isLoading) {
                            Text(stringResource(R.string.retry_blocked_recipes))
                        }
                    } else if (!state.isLoading &&
                        state.data.blockedRecipes.isEmpty()
                    ) {
                        Text(stringResource(R.string.no_blocked_recipes))
                    }
                }
            }
            items(state.data.blockedRecipes, key = { "blocked-${it.recipeId}" }) { blocked ->
                val name = blocked.name.ifBlank {
                    stringResource(R.string.blocked_recipe_unknown, blocked.recipeId)
                }
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(name, Modifier.weight(1f))
                    val label = stringResource(R.string.unblock_recipe_description, name)
                    TextButton(
                        onClick = { onUnblock(blocked.recipeId) },
                        enabled = !state.isLoading,
                        modifier = Modifier.semantics { contentDescription = label }
                    ) {
                        Text(stringResource(R.string.unblock_recipe))
                    }
                }
            }
        } else {
            if (filter == RecipeFilter.MINE) {
                item {
                    WarmButton(
                        stringResource(R.string.new_recipe),
                        onCreateRecipe,
                        Modifier.fillMaxWidth(),
                        !state.isLoading
                    )
                }
            }
            // Filters only narrow recipe results; they do not apply to the Blocked list.
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { showFilters = true }) {
                        Text(stringResource(R.string.recipe_filters))
                    }
                    if (state.data.filters.isActive) {
                        TextButton(onClick = { onApplyFilters(emptySet(), emptySet(), null) }) {
                            Text(stringResource(R.string.clear_recipe_filters))
                        }
                    }
                }
            }
            item { StateFeedback(state, onDismiss) }
            if (visible.isEmpty() &&
                !state.isLoading &&
                state.errorMessage == null
            ) {
                item {
                    if (filter == RecipeFilter.MINE && !state.data.filters.isActive) {
                        EmptyState(
                            stringResource(R.string.no_custom_recipes),
                            stringResource(R.string.no_custom_recipes_body)
                        )
                        return@item
                    }
                    EmptyState(
                        stringResource(
                            if (state.data.filters.isActive) {
                                R.string.no_matching_recipes
                            } else {
                                R.string.no_recipes
                            }
                        ),
                        stringResource(
                            if (state.data.filters.isActive) {
                                R.string.no_matching_recipes_body
                            } else {
                                R.string.no_recipes_body
                            }
                        )
                    )
                }
            }
            items(visible, key = {
                it.recipeId
            }) { recipe -> RecipeCard(recipe, pantry) { onOpen(recipe) } }
            if (needsSpoonacularAttribution(visible)) {
                item { SpoonacularAttribution() }
            }
        }
    }
    if (showFilters && filter != RecipeFilter.BLOCKED) {
        RecipeFiltersSheet(state.data.filters, onApplyFilters) { showFilters = false }
    }
}
