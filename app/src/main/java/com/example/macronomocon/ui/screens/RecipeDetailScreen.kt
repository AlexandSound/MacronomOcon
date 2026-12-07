package com.example.macronomocon.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.example.macronomocon.R
import com.example.macronomocon.domain.model.Comment
import com.example.macronomocon.domain.model.Pantry
import com.example.macronomocon.domain.model.PantryItem
import com.example.macronomocon.domain.model.Recipe
import com.example.macronomocon.domain.model.User
import com.example.macronomocon.ui.account.CommentState
import com.example.macronomocon.ui.common.ViewState
import com.example.macronomocon.ui.components.RecipeSymbol
import com.example.macronomocon.ui.components.SpoonacularAttribution
import com.example.macronomocon.ui.components.StateFeedback
import com.example.macronomocon.ui.components.WarmButton
import com.example.macronomocon.ui.components.isSpoonacularSourced
import com.example.macronomocon.ui.components.quantityLabel
import kotlinx.coroutines.launch

@Composable
fun RecipeDetailScreen(
    recipe: Recipe,
    pantry: List<PantryItem>,
    user: User?,
    comments: ViewState<CommentState>,
    busy: Boolean,
    shareLink: String? = null,
    onShare: () -> Unit = {},
    onShareLinkConsumed: () -> Unit = {},
    onFavorite: () -> Unit,
    onBlock: () -> Unit,
    onCook: () -> Unit,
    onPublish: suspend (String) -> Boolean,
    onLike: (Comment) -> Unit,
    onDelete: (Comment) -> Unit,
    onDismissError: () -> Unit,
    /** Publishes a comment with a picked photo URI; null hides the photo button. */
    onPublishPhoto: (suspend (String, String) -> Boolean)? = null,
    // Set only for the signed-in user's own custom recipes (SRS 3.1.25).
    onEditRecipe: (() -> Unit)? = null,
    onDeleteRecipe: (() -> Unit)? = null
) {
    var confirmDelete by rememberSaveable(recipe.recipeId) { mutableStateOf(false) }
    var confirmMeal by rememberSaveable(recipe.recipeId) { mutableStateOf(false) }
    var draft by rememberSaveable(recipe.recipeId) { mutableStateOf("") }
    var draftPhoto by rememberSaveable(recipe.recipeId) { mutableStateOf<String?>(null) }
    val pickPhoto = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) draftPhoto = uri.toString() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val canCook = Pantry(pantry).hasIngredients(recipe)

    val shareChooserTitle = stringResource(R.string.share_chooser_title)
    val shareMessage = stringResource(R.string.share_message, recipe.name, shareLink.orEmpty())

    LaunchedEffect(shareLink) {
        if (shareLink != null) {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, recipe.name)
                putExtra(Intent.EXTRA_TEXT, shareMessage)
            }
            context.startActivity(Intent.createChooser(send, shareChooserTitle))
            onShareLinkConsumed()
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(24.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        item {
            RecipeSymbol(
                recipe.imageUrl,
                Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(16.dp))
            )
        }
        if (recipe.isSpoonacularSourced()) {
            item { SpoonacularAttribution() }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(recipe.name, style = MaterialTheme.typography.headlineLarge)
                Text(
                    stringResource(R.string.recipe_time, recipe.totalTime()),
                    color = MaterialTheme.colorScheme.onSurface
                )
                recipe.servings?.let {
                    Text(stringResource(R.string.recipe_servings, it))
                }
                Row(Modifier.fillMaxWidth()) {
                    TextButton(
                        onClick = onFavorite,
                        enabled = !busy && user != null,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            stringResource(
                                if (recipe.recipeId in
                                    user?.favoriteRecipeIds.orEmpty()
                                ) {
                                    R.string.saved_recipe
                                } else {
                                    R.string.save_recipe
                                }
                            )
                        )
                    }
                    if (recipe.recipeId !in user?.favoriteRecipeIds.orEmpty()) {
                        // Blocking is account-specific; do not submit during another recipe action.
                        TextButton(
                            onClick = onBlock,
                            enabled = !busy && user != null,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.do_not_recommend))
                        }
                    }
                }
                TextButton(onClick = onShare, enabled = !busy) {
                    Text(stringResource(R.string.share_recipe))
                }
                OwnerRecipeActions(
                    busy,
                    onEditRecipe,
                    onDeleteRecipe?.let { { confirmDelete = true } }
                )
            }
        }
        item {
            Text(
                stringResource(R.string.ingredients_title),
                style = MaterialTheme.typography.titleLarge
            )
        }
        items(recipe.requirements) { required ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(required.ingredient.name, modifier = Modifier.weight(1f))
                Text(
                    quantityLabel(required.quantity, required.unit),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        item {
            Text(stringResource(R.string.tools_needed), style = MaterialTheme.typography.titleLarge)
            Text(
                recipe.toolsNeeded.takeIf { it.isNotEmpty() }?.joinToString(", ")
                    ?: stringResource(R.string.tools_not_provided)
            )
        }
        item { HorizontalDivider() }
        item {
            Text(stringResource(R.string.method_title), style = MaterialTheme.typography.titleLarge)
        }
        items(recipe.instructions.size) { index ->
            InstructionStep(index + 1, recipe.instructions[index])
        }
        item {
            WarmButton(
                stringResource(R.string.cook_recipe),
                {
                    confirmMeal = true
                },
                Modifier.fillMaxWidth(),
                canCook && !busy
            )
            if (!canCook) {
                Text(
                    stringResource(R.string.missing_stock),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
        item { HorizontalDivider() }
        item {
            Text(
                stringResource(R.string.comments_title),
                style = MaterialTheme.typography.titleLarge
            )
        }
        item { StateFeedback(comments, onDismissError) }
        if (comments.data.recipeId == recipe.recipeId) {
            items(comments.data.comments, key = {
                it.commentId
            }) { comment -> CommentRow(comment, user, !comments.isLoading, onLike, onDelete) }
            if (comments.data.comments.isEmpty() &&
                !comments.isLoading
            ) {
                item { Text(stringResource(R.string.no_comments)) }
            }
            item {
                CommentComposer(
                    draft,
                    { draft = it },
                    enabled = !comments.isLoading && user != null,
                    photoUri = draftPhoto.takeIf { onPublishPhoto != null },
                    onPickPhoto = if (onPublishPhoto != null) {
                        {
                            pickPhoto.launch(
                                PickVisualMediaRequest(
                                    ActivityResultContracts.PickVisualMedia.ImageOnly
                                )
                            )
                        }
                    } else {
                        null
                    },
                    onRemovePhoto = { draftPhoto = null },
                    onPublish = {
                        val sent = draft
                        val photo = draftPhoto.takeIf { onPublishPhoto != null }
                        scope.launch {
                            val published = if (photo != null && onPublishPhoto != null) {
                                onPublishPhoto(sent, photo)
                            } else {
                                onPublish(sent)
                            }
                            if (published) {
                                if (draft == sent) draft = ""
                                if (draftPhoto == photo) draftPhoto = null
                            }
                        }
                    }
                )
            }
        }
    }
    if (confirmDelete && onDeleteRecipe != null) {
        DeleteRecipeDialog(recipe.name, busy, onDismiss = { confirmDelete = false }) {
            confirmDelete = false
            onDeleteRecipe()
        }
    }
    if (confirmMeal) {
        AlertDialog(
            onDismissRequest = { confirmMeal = false },
            title = { Text(stringResource(R.string.cook_confirmation_title)) },
            text = { Text(stringResource(R.string.cook_confirmation_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmMeal = false
                    onCook()
                }, enabled = !busy) { Text(stringResource(R.string.confirm_meal)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    confirmMeal = false
                }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

@Composable
private fun InstructionStep(number: Int, instruction: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            stringResource(R.string.step_number, number),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(instruction, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun CommentRow(
    comment: Comment,
    user: User?,
    enabled: Boolean,
    onLike: (Comment) -> Unit,
    onDelete: (Comment) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            comment.authorName.takeIf { it.isNotBlank() } ?: stringResource(
                if (comment.authorId ==
                    user?.userId
                ) {
                    R.string.comment_author_self
                } else {
                    R.string.comment_author_other
                }
            ),
            style = MaterialTheme.typography.labelLarge
        )
        if (comment.text.isNotBlank()) Text(comment.text)
        comment.imageUrl?.takeIf { it.isNotBlank() }?.let { url ->
            AsyncImage(
                model = url,
                contentDescription = stringResource(R.string.comment_photo),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.outlineVariant)
            )
        }
        Row {
            TextButton(
                onClick = { onLike(comment) },
                enabled =
                enabled &&
                    user != null &&
                    !comment.isAuthor(user) &&
                    user.userId !in comment.likedByUserIds
            ) {
                Text(
                    stringResource(
                        if (user?.userId in comment.likedByUserIds) {
                            R.string.liked_count
                        } else {
                            R.string.like_count
                        },
                        comment.likeCount()
                    )
                )
            }
            if (comment.authorId ==
                user?.userId
            ) {
                TextButton(onClick = {
                    onDelete(comment)
                }, enabled = enabled) { Text(stringResource(R.string.delete_comment)) }
            }
        }
    }
}

@Composable
private fun CommentComposer(
    text: String,
    onTextChange: (String) -> Unit,
    enabled: Boolean,
    photoUri: String?,
    onPickPhoto: (() -> Unit)?,
    onRemovePhoto: () -> Unit,
    onPublish: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(text, onTextChange, modifier = Modifier.fillMaxWidth(), label = {
            Text(stringResource(R.string.comment_hint))
        }, minLines = 2)
        if (photoUri != null) CommentPhotoPreview(photoUri, enabled, onRemovePhoto)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onPickPhoto != null) {
                TextButton(onClick = onPickPhoto, enabled = enabled) {
                    Text(
                        stringResource(
                            if (photoUri == null) {
                                R.string.add_comment_photo
                            } else {
                                R.string.change_comment_photo
                            }
                        )
                    )
                }
            }
            WarmButton(
                stringResource(R.string.publish_comment),
                onPublish,
                enabled =
                enabled && (text.isNotBlank() || photoUri != null)
            )
        }
    }
}

@Composable
private fun CommentPhotoPreview(photoUri: String, enabled: Boolean, onRemove: () -> Unit) {
    Box(
        Modifier
            .size(96.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.outlineVariant)
    ) {
        AsyncImage(
            model = photoUri,
            contentDescription = stringResource(R.string.comment_photo_preview),
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize()
        )
        IconButton(
            onClick = onRemove,
            enabled = enabled,
            modifier = Modifier.align(Alignment.TopEnd)
        ) {
            Icon(
                painterResource(R.drawable.ic_close),
                contentDescription = stringResource(R.string.remove_comment_photo),
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.surface)
            )
        }
    }
}

@Composable
private fun OwnerRecipeActions(busy: Boolean, onEdit: (() -> Unit)?, onDelete: (() -> Unit)?) {
    if (onEdit == null && onDelete == null) return
    Row(Modifier.fillMaxWidth()) {
        onEdit?.let {
            TextButton(onClick = it, enabled = !busy, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.edit_recipe))
            }
        }
        onDelete?.let {
            TextButton(onClick = it, enabled = !busy, modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.delete_recipe),
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun DeleteRecipeDialog(
    name: String,
    busy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.delete_recipe_confirmation_title)) },
        text = { Text(stringResource(R.string.delete_recipe_confirmation_body, name)) },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = !busy) {
                Text(
                    stringResource(R.string.delete_recipe_confirm),
                    color = MaterialTheme.colorScheme.error
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}
