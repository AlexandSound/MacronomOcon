package com.example.macronomocon.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.macronomocon.R
import com.example.macronomocon.domain.model.Difficulty
import com.example.macronomocon.domain.model.MealType
import com.example.macronomocon.ui.components.difficultyLabel
import com.example.macronomocon.ui.components.mealLabel
import com.example.macronomocon.ui.recipe.RecipeFilters

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun RecipeFiltersSheet(
    filters: RecipeFilters,
    onApply: (Set<MealType>, Set<Difficulty>, Int?) -> Unit,
    onDismiss: () -> Unit
) {
    var minutes by rememberSaveable(filters.maxMinutes) {
        mutableStateOf(filters.maxMinutes?.toString().orEmpty())
    }
    val parsed = minutes.toIntOrNull()
    val invalid = minutes.isNotBlank() && (parsed == null || parsed <= 0)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                stringResource(R.string.filter_recipes_title),
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                stringResource(R.string.filter_meal_types),
                style = MaterialTheme.typography.titleMedium
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MealType.entries.forEach { meal ->
                    FilterChip(
                        selected = meal in filters.mealTypes,
                        onClick = {
                            val selected = if (meal in
                                filters.mealTypes
                            ) {
                                filters.mealTypes - meal
                            } else {
                                filters.mealTypes +
                                    meal
                            }
                            onApply(selected, filters.difficulties, filters.maxMinutes)
                        },
                        label = { Text(mealLabel(meal)) }
                    )
                }
            }
            Text(
                stringResource(R.string.filter_difficulties),
                style = MaterialTheme.typography.titleMedium
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Difficulty.entries.forEach { difficulty ->
                    FilterChip(
                        selected = difficulty in filters.difficulties,
                        onClick = {
                            val selected = if (difficulty in
                                filters.difficulties
                            ) {
                                filters.difficulties - difficulty
                            } else {
                                filters.difficulties +
                                    difficulty
                            }
                            onApply(filters.mealTypes, selected, filters.maxMinutes)
                        },
                        label = { Text(difficultyLabel(difficulty)) }
                    )
                }
            }
            OutlinedTextField(
                value = minutes,
                onValueChange = { value ->
                    minutes = value
                    val limit = value.toIntOrNull()
                    // Invalid input never replaces the last valid filter or reaches the ViewModel.
                    if (value.isBlank() || (limit != null && limit > 0)) {
                        onApply(
                            filters.mealTypes,
                            filters.difficulties,
                            if (value.isBlank()) null else limit
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.filter_max_minutes)) },
                supportingText = {
                    Text(
                        stringResource(
                            if (invalid) {
                                R.string.filter_invalid_minutes
                            } else {
                                R.string.filter_time_help
                            }
                        )
                    )
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                isError = invalid
            )
            TextButton(onClick = {
                minutes = ""
                onApply(emptySet(), emptySet(), null)
            }) { Text(stringResource(R.string.clear_recipe_filters)) }
            TextButton(onClick = onDismiss, enabled = !invalid) {
                Text(stringResource(R.string.recipe_filters_done))
            }
        }
    }
}
