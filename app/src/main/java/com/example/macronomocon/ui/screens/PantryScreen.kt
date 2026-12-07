package com.example.macronomocon.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.macronomocon.R
import com.example.macronomocon.domain.model.PantryItem
import com.example.macronomocon.ui.common.ViewState
import com.example.macronomocon.ui.components.EmptyState
import com.example.macronomocon.ui.components.ScreenHeading
import com.example.macronomocon.ui.components.StateFeedback
import com.example.macronomocon.ui.components.WarmButton
import com.example.macronomocon.ui.components.quantityLabel
import com.example.macronomocon.ui.pantry.PantryState
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun PantryScreen(
    state: ViewState<PantryState>,
    onAdd: () -> Unit,
    onRemove: (Set<String>) -> Unit,
    onDismiss: () -> Unit,
    onFindRecipes: (Set<String>) -> Unit = {}
) {
    var soonOnly by rememberSaveable { mutableStateOf(false) }
    var selectedIds by rememberSaveable { mutableStateOf(setOf<String>()) }
    var showDeleteConfirm by rememberSaveable { mutableStateOf(false) }
    var menuExpanded by rememberSaveable { mutableStateOf(false) }

    val visible = state.data.items.filter {
        !soonOnly ||
            it.isExpired() ||
            it.isExpiringWithin(PantryItem.EXPIRING_SOON_DAYS)
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(
                start = 24.dp,
                top = 24.dp,
                end = 24.dp,
                bottom = if (selectedIds.isNotEmpty()) 100.dp else 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                ScreenHeading(
                    stringResource(R.string.pantry_title),
                    stringResource(R.string.pantry_subtitle)
                )
            }
            item { WarmButton(stringResource(R.string.add_ingredient), onAdd, Modifier.fillMaxWidth()) }
            item { StateFeedback(state, onDismiss) }
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = !soonOnly,
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = !soonOnly,
                            selectedBorderColor = MaterialTheme.colorScheme.primary,
                            selectedBorderWidth = 2.dp
                        ),
                        onClick = {
                            if (soonOnly) selectedIds = emptySet()
                            soonOnly = false
                        },
                        label = {
                            Text(stringResource(R.string.all_ingredients))
                        }
                    )
                    FilterChip(
                        selected = soonOnly,
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = soonOnly,
                            selectedBorderColor = MaterialTheme.colorScheme.primary,
                            selectedBorderWidth = 2.dp
                        ),
                        onClick = {
                            if (!soonOnly) selectedIds = emptySet()
                            soonOnly = true
                        },
                        label = {
                            Text(stringResource(R.string.use_soon))
                        }
                    )
                    Box {
                        FilterChip(
                            selected = false,
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = false,
                                selectedBorderColor = MaterialTheme.colorScheme.primary,
                                selectedBorderWidth = 2.dp
                            ),
                            onClick = { menuExpanded = true },
                            label = {
                                Text(stringResource(R.string.select_menu_button))
                            }
                        )
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.select_all_on_screen)) },
                                onClick = {
                                    menuExpanded = false
                                    selectedIds = selectedIds + visible.map { it.pantryItemId }.toSet()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.select_all_expired)) },
                                onClick = {
                                    menuExpanded = false
                                    selectedIds = selectedIds + visible.filter { it.isExpired() }.map { it.pantryItemId }.toSet()
                                }
                            )
                        }
                    }
                }
            }
            if (visible.isEmpty()) {
                item {
                    EmptyState(
                        stringResource(R.string.empty_pantry),
                        stringResource(
                            if (soonOnly) R.string.empty_expiring else R.string.empty_pantry_body
                        )
                    )
                }
            }
            items(visible, key = {
                it.pantryItemId
            }) { item ->
                val isSelected = item.pantryItemId in selectedIds
                PantryItemRow(
                    item = item,
                    isSelected = isSelected,
                    enabled = !state.isLoading,
                    onToggleSelect = {
                        selectedIds = if (isSelected) {
                            selectedIds - item.pantryItemId
                        } else {
                            selectedIds + item.pantryItemId
                        }
                    }
                )
            }
        }

        AnimatedVisibility(
            visible = selectedIds.isNotEmpty(),
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                shadowElevation = 8.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        pluralStringResource(
                            R.plurals.items_selected,
                            selectedIds.size,
                            selectedIds.size
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val findRecipesDescription =
                            stringResource(R.string.find_recipes_with_selected_description)
                        TextButton(
                            onClick = {
                                val chosen = selectedIds
                                selectedIds = emptySet()
                                onFindRecipes(chosen)
                            },
                            enabled = !state.isLoading,
                            modifier = Modifier.semantics {
                                contentDescription = findRecipesDescription
                            }
                        ) {
                            Text(stringResource(R.string.find_recipes_with_selected))
                        }
                        Button(
                            onClick = { showDeleteConfirm = true },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(stringResource(R.string.confirm_delete))
                        }
                        IconButton(onClick = { selectedIds = emptySet() }) {
                            Icon(
                                painterResource(R.drawable.ic_close),
                                contentDescription = stringResource(R.string.clear_selection)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.delete_confirmation_title)) },
            text = { Text(stringResource(R.string.delete_confirmation_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        val toDelete = selectedIds
                        selectedIds = emptySet()
                        onRemove(toDelete)
                    },
                    enabled = !state.isLoading
                ) {
                    Text(
                        stringResource(R.string.confirm_delete),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun PantryItemRow(
    item: PantryItem,
    isSelected: Boolean,
    enabled: Boolean,
    onToggleSelect: () -> Unit
) {
    val expiry = when {
        item.isExpired() -> stringResource(R.string.expired)
        item.expirationDate == LocalDate.now() -> stringResource(R.string.expires_today)
        else -> stringResource(
            R.string.expires_on,
            item.expirationDate.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
        )
    }
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(20.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(item.ingredient.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    quantityLabel(item.quantity, item.unit),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    expiry,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (item.isExpired()) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
            Checkbox(
                checked = isSelected,
                onCheckedChange = { onToggleSelect() },
                enabled = enabled
            )
        }
    }
}
