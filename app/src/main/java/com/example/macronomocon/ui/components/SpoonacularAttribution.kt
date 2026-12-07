package com.example.macronomocon.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.macronomocon.R
import com.example.macronomocon.domain.model.Recipe

/** Attribution link required by the Spoonacular API terms wherever its data is shown. */
const val SPOONACULAR_URL = "https://spoonacular.com/food-api"
const val SPOONACULAR_ATTRIBUTION_TAG = "spoonacular_attribution"

private val SPOONACULAR_ID = Regex("^[0-9]+$")

/**
 * Spoonacular recipes keep their numeric provider IDs; custom recipes use UUIDs and demo
 * recipes use readable slugs, so neither needs Spoonacular attribution.
 */
fun Recipe.isSpoonacularSourced(): Boolean = !isCustom() && SPOONACULAR_ID.matches(recipeId)

fun needsSpoonacularAttribution(recipes: Iterable<Recipe>): Boolean =
    recipes.any { it.isSpoonacularSourced() }

@Composable
fun SpoonacularAttribution(modifier: Modifier = Modifier) {
    val uriHandler = LocalUriHandler.current
    val description = stringResource(R.string.spoonacular_attribution_description)
    val open = { uriHandler.openUri(SPOONACULAR_URL) }
    Text(
        stringResource(R.string.spoonacular_attribution),
        modifier = modifier
            .fillMaxWidth()
            .testTag(SPOONACULAR_ATTRIBUTION_TAG)
            .clickable(onClick = open)
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                onClick {
                    open()
                    true
                }
            }
            .padding(vertical = 12.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textDecoration = TextDecoration.Underline,
        textAlign = TextAlign.Center
    )
}
