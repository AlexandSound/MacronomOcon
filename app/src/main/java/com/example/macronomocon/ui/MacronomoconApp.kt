package com.example.macronomocon.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.macronomocon.R
import com.example.macronomocon.data.notifications.ExpirationNotifications
import com.example.macronomocon.di.AppContainer
import com.example.macronomocon.di.viewModelFactory
import com.example.macronomocon.domain.model.Recipe
import com.example.macronomocon.domain.model.UserPreferences
import com.example.macronomocon.ui.account.AccountViewModel
import com.example.macronomocon.ui.account.CommentState
import com.example.macronomocon.ui.common.ViewState
import com.example.macronomocon.ui.components.StateFeedback
import com.example.macronomocon.ui.pantry.PantryViewModel
import com.example.macronomocon.ui.recipe.RecipeViewModel
import com.example.macronomocon.ui.screens.AddIngredientDialog
import com.example.macronomocon.ui.screens.AuthScreen
import com.example.macronomocon.ui.screens.CustomRecipeEditorDialog
import com.example.macronomocon.ui.screens.KitchenScreen
import com.example.macronomocon.ui.screens.PantryScreen
import com.example.macronomocon.ui.screens.ProfileScreen
import com.example.macronomocon.ui.screens.RecipeDetailScreen
import com.example.macronomocon.ui.screens.RecipeFilter
import com.example.macronomocon.ui.screens.RecipesScreen
import kotlinx.coroutines.launch

enum class Destination(@param:StringRes val label: Int, @param:DrawableRes val icon: Int) {
    KITCHEN(R.string.nav_kitchen, R.drawable.ic_kitchen),
    PANTRY(R.string.nav_pantry, R.drawable.ic_pantry),
    RECIPES(R.string.nav_recipes, R.drawable.ic_recipes),
    PROFILE(R.string.nav_profile, R.drawable.ic_profile)
}

@Composable
fun MacronomoconApp(
    container: AppContainer,
    initialRecipeId: String? = null,
    onDeepLinkConsumed: () -> Unit = {}
) {
    val factory = remember(container) { container.viewModelFactory() }
    val account: AccountViewModel = viewModel(factory = factory)
    val state by account.uiState.collectAsStateWithLifecycle()
    val sessionRestored by account.sessionRestored.collectAsStateWithLifecycle()
    val checkingSession = !sessionRestored
    LaunchedEffect(container) { account.restoreSession(container.authConfigured) }
    if (container.liveAuth && (checkingSession || state.data.user == null)) {
        AuthScreen(
            state = state,
            configured = container.authConfigured,
            checkingSession = checkingSession,
            onLogin = account::logIn,
            onRegister = account::register,
            onGoogle = account::signInWithGoogle,
            onDismiss = account::clearError
        )
    } else {
        key(state.data.user?.userId) {
            SignedInApp(container, account, initialRecipeId, onDeepLinkConsumed)
        }
    }
}

@Composable
private fun SignedInApp(
    container: AppContainer,
    account: AccountViewModel,
    initialRecipeId: String? = null,
    onDeepLinkConsumed: () -> Unit = {}
) {
    val factory = remember(container, account) {
        container.viewModelFactory { account.uiState.value.data.user }
    }
    val pantry: PantryViewModel = viewModel(factory = factory)
    val recipes: RecipeViewModel = viewModel(factory = factory)
    val kitchenRecipes: RecipeViewModel =
        viewModel(key = Destination.KITCHEN.name, factory = factory)
    // Keep blocked-list loading and errors separate from recipe search results.
    val blockedRecipes: RecipeViewModel = viewModel(key = "blocked-recipes", factory = factory)
    val blockedState by blockedRecipes.uiState.collectAsStateWithLifecycle()
    val pantryState by pantry.uiState.collectAsStateWithLifecycle()
    val darkSetting by container.appearance.darkMode.collectAsStateWithLifecycle()
    val recipeState by recipes.uiState.collectAsStateWithLifecycle()
    val kitchenRecipeState by kitchenRecipes.uiState.collectAsStateWithLifecycle()
    val accountState by account.uiState.collectAsStateWithLifecycle()
    val favoriteIds = accountState.data.user?.favoriteRecipeIds.orEmpty()
    val commentRecipe = accountState.data.commentRecipe
    val commentState = ViewState(
        CommentState(commentRecipe?.recipeId, commentRecipe?.comments.orEmpty()),
        accountState.isLoading,
        accountState.errorMessage
    )
    var destination by rememberSaveable { mutableStateOf(Destination.KITCHEN) }
    var filter by rememberSaveable { mutableStateOf(RecipeFilter.ALL) }
    var recipeQuery by rememberSaveable { mutableStateOf("") }
    // Pantry item IDs chosen with "Find recipes" (SRS 3.1.19); empty means whole-pantry results.
    var ingredientFocusIds by rememberSaveable { mutableStateOf(listOf<String>()) }
    // Keep the selected recipe ID across recreation.
    var detailKey by rememberSaveable { mutableStateOf<String?>(initialRecipeId) }
    LaunchedEffect(initialRecipeId) {
        if (initialRecipeId != null) {
            detailKey = initialRecipeId
            onDeepLinkConsumed()
        }
    }
    var showAdd by rememberSaveable { mutableStateOf(false) }
    // Custom recipe being edited: a recipe ID, NEW_CUSTOM_RECIPE, or null when closed.
    var editingRecipeId by rememberSaveable { mutableStateOf<String?>(null) }
    val savedTabs = rememberSaveableStateHolder()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val mealRecordedMessage = stringResource(R.string.meal_recorded)
    val context = LocalContext.current
    val permissionDeniedMessage = stringResource(R.string.notifications_permission_denied)
    val permission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) scope.launch { snackbar.showSnackbar(permissionDeniedMessage) }
        }
    LaunchedEffect(
        accountState.data.user?.userId,
        accountState.data.user?.preferences?.notificationsEnabled
    ) {
        val user = accountState.data.user
        if (container.liveAuth &&
            user?.preferences?.notificationsEnabled == true &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED &&
            ExpirationNotifications(context).mayRequestPermission(user.userId)
        ) {
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun recommendations() {
        val user = account.uiState.value.data.user ?: return
        val preferences = account.uiState.value.data.user?.preferences ?: UserPreferences()
        kitchenRecipes.recommendFromPantry(user)
        if (filter == RecipeFilter.SAVED) {
            recipes.loadSaved(account.uiState.value.data.user?.favoriteRecipeIds.orEmpty())
        } else if (filter == RecipeFilter.MINE) {
            recipes.loadCustom()
        } else if (filter != RecipeFilter.BLOCKED) {
            if (recipeQuery.isBlank() && ingredientFocusIds.isNotEmpty()) {
                recipes.recommendFromSelected(user, ingredientFocusIds.toSet())
            } else if (recipeQuery.isBlank()) {
                recipes.recommendFromPantry(user)
            } else {
                recipes.search(recipeQuery, preferences)
            }
        }
    }
    fun navigate(next: Destination) {
        detailKey = null
        destination = next
    }
    fun openRecipe(recipe: Recipe) {
        detailKey = recipe.recipeId
    }
    fun deleteRecipe(recipe: Recipe) {
        scope.launch {
            recipes.deleteCustomRecipe(recipe).join()
            // Keep the detail and error visible if the delete failed.
            if (recipes.uiState.value.errorMessage == null) {
                if (detailKey == recipe.recipeId) detailKey = null
                account.loadAccount().join()
                recommendations()
            }
        }
    }

    LaunchedEffect(container, accountState.data.user?.preferences) {
        pantry.loadPantry().join()
        recommendations()
    }
    LaunchedEffect(destination, filter, accountState.data.user?.userId) {
        if (destination == Destination.RECIPES && filter == RecipeFilter.BLOCKED) {
            blockedRecipes.loadBlockedRecipes()
        }
    }
    LaunchedEffect(detailKey) {
        detailKey?.let { id ->
            recipes.loadRecipe(id).join()
            recipes.uiState.value.data.selectedRecipe
                ?.takeIf { it.recipeId == id }
                ?.let(account::loadComments)
        }
    }
    BackHandler(enabled = detailKey != null || destination != Destination.KITCHEN) {
        if (detailKey != null) detailKey = null else destination = Destination.KITCHEN
    }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = { KitchenBottomBar(destination) { navigate(it) } }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
                KitchenTopBar(showBack = detailKey != null, onBack = { detailKey = null })
                AnimatedContent(
                    targetState = Screen(destination, detailKey),
                    modifier = Modifier.fillMaxSize(),
                    transitionSpec = { screenTransition() },
                    label = "screen"
                ) { screen ->
                    if (screen.recipeId != null) {
                        Column(Modifier.fillMaxSize()) {
                            StateFeedback(recipeState, recipes::clearError)
                            StateFeedback(pantryState, pantry::clearError)
                            val recipe = recipeState.data.selectedRecipe?.takeIf {
                                it.recipeId ==
                                    screen.recipeId
                            }
                            if (recipe != null) {
                                RecipeDetailScreen(
                                    recipe,
                                    pantryState.data.items,
                                    accountState.data.user,
                                    commentState,
                                    recipeState.isLoading || pantryState.isLoading,
                                    shareLink = recipeState.data.shareLink,
                                    onShare = { recipes.shareRecipe(recipe) },
                                    onShareLinkConsumed = recipes::consumeShareLink,
                                    onFavorite = {
                                        scope.launch {
                                            recipes.setFavorite(
                                                recipe,
                                                recipe.recipeId !in favoriteIds
                                            ).join()
                                            account.loadAccount().join()
                                            recommendations()
                                        }
                                    },
                                    onBlock = {
                                        scope.launch {
                                            recipes.blockRecipe(recipe).join()
                                            // Keep the detail and error visible if persistence failed.
                                            if (recipes.uiState.value.errorMessage == null) {
                                                // A completed request must not close a different recipe.
                                                if (detailKey == recipe.recipeId) detailKey = null
                                                account.loadAccount().join()
                                                recommendations()
                                            }
                                        }
                                    },
                                    onCook = {
                                        scope.launch {
                                            pantry.recordMeal(recipe).join()
                                            if (pantry.uiState.value.errorMessage == null) {
                                                recommendations()
                                                snackbar.showSnackbar(
                                                    mealRecordedMessage
                                                )
                                            }
                                        }
                                    },
                                    onPublish = {
                                        account.publishComment(it).join()
                                        account.uiState.value.errorMessage == null
                                    }, onLike = { account.likeComment(it) },
                                    onDelete = {
                                        account.deleteComment(it)
                                    }, onDismissError = account::clearError,
                                    onPublishPhoto = if (account.canAttachPhotos) {
                                        { text, photoUri ->
                                            account.publishComment(text, photoUri = photoUri).join()
                                            account.uiState.value.errorMessage == null
                                        }
                                    } else {
                                        null
                                    },
                                    onEditRecipe = if (recipe.isCustom()) {
                                        { editingRecipeId = recipe.recipeId }
                                    } else {
                                        null
                                    },
                                    onDeleteRecipe = if (recipe.isCustom()) {
                                        { deleteRecipe(recipe) }
                                    } else {
                                        null
                                    }
                                )
                            }
                        }
                    } else {
                        savedTabs.SaveableStateProvider(screen.destination) {
                            when (screen.destination) {
                                Destination.KITCHEN -> KitchenScreen(
                                    pantryState.data.items,
                                    kitchenRecipeState,
                                    kitchenRecipes::clearError,
                                    { navigate(Destination.PANTRY) },
                                    { navigate(Destination.RECIPES) },
                                    ::openRecipe,
                                    onRecommend = ::recommendations
                                )
                                Destination.PANTRY -> PantryScreen(pantryState, {
                                    pantry.beginAdding()
                                    showAdd = true
                                }, { ids ->
                                    scope.launch {
                                        pantry.removeSelected(ids).join()
                                        ingredientFocusIds = ingredientFocusIds - ids
                                        recommendations()
                                    }
                                }, pantry::clearError, onFindRecipes = { ids ->
                                    ingredientFocusIds = ids.toList()
                                    recipeQuery = ""
                                    filter = RecipeFilter.ALL
                                    navigate(Destination.RECIPES)
                                    recommendations()
                                })
                                Destination.RECIPES -> RecipesScreen(
                                    if (filter ==
                                        RecipeFilter.BLOCKED
                                    ) {
                                        blockedState
                                    } else {
                                        recipeState
                                    },
                                    pantryState.data.items,
                                    accountState.data.user?.favoriteRecipeIds.orEmpty(),
                                    filter,
                                    {
                                        filter = it
                                        ingredientFocusIds = emptyList()
                                        if (it == RecipeFilter.SAVED) {
                                            recipes.loadSaved(
                                                accountState.data.user?.favoriteRecipeIds.orEmpty()
                                            )
                                        } else if (it == RecipeFilter.MINE) {
                                            recipes.loadCustom()
                                        } else {
                                            recommendations()
                                        }
                                    },
                                    {
                                        recipeQuery = it
                                        ingredientFocusIds = emptyList()
                                        recommendations()
                                    },
                                    ::openRecipe,
                                    onDismiss = {
                                        if (filter ==
                                            RecipeFilter.BLOCKED
                                        ) {
                                            blockedRecipes.clearError()
                                        } else {
                                            recipes.clearError()
                                        }
                                    },
                                    onReloadBlocked = { blockedRecipes.loadBlockedRecipes() },
                                    onUnblock = { recipeId ->
                                        scope.launch {
                                            blockedRecipes.unblockRecipe(recipeId).join()
                                            if (blockedRecipes.uiState.value.errorMessage == null) {
                                                account.loadAccount().join()
                                                recommendations()
                                            }
                                        }
                                    },
                                    onApplyFilters = recipes::applyFilters,
                                    onCreateRecipe = { editingRecipeId = NEW_CUSTOM_RECIPE },
                                    onClearIngredientFocus = {
                                        ingredientFocusIds = emptyList()
                                        recommendations()
                                    }
                                )
                                Destination.PROFILE -> ProfileScreen(
                                    accountState,
                                    { enabled ->
                                        accountState.data.user?.let {
                                            account.updatePreferences(
                                                it.setNotificationsEnabled(enabled).preferences
                                            )
                                        }
                                    },
                                    {
                                        filter = RecipeFilter.SAVED
                                        ingredientFocusIds = emptyList()
                                        navigate(Destination.RECIPES)
                                        recipes.loadSaved(
                                            accountState.data.user?.favoriteRecipeIds.orEmpty()
                                        )
                                    },
                                    account::clearError,
                                    liveAuth = container.liveAuth,
                                    darkMode = darkSetting ?: isSystemInDarkTheme(),
                                    onDarkMode = container.appearance::setDarkMode,
                                    onLogout = account::logOut,
                                    onDeleteAccount = account::deleteAccount,
                                    onUpdateAccount = { draft ->
                                        val current = account.uiState.value.data.user
                                        if (current == null) {
                                            false
                                        } else {
                                            account.updateAccount(
                                                current.copy(displayName = draft.displayName)
                                                    .setFoodPreferences(
                                                        draft.preferences.dietaryRestrictions,
                                                        draft.preferences.preferredCuisines,
                                                        draft.preferences.cookingMethods
                                                    )
                                            ).join()
                                            account.uiState.value.errorMessage == null
                                        }
                                    },
                                    onChangeEmail = {
                                        account.changeEmail(it).join()
                                        account.uiState.value.errorMessage == null
                                    },
                                    onChangePassword = {
                                        account.changePassword(it).join()
                                        account.uiState.value.errorMessage == null
                                    },
                                    onDismissNotice = account::clearNotice
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    editingRecipeId?.let { target ->
        val original = recipeState.data.selectedRecipe?.takeIf { it.recipeId == target }
        // An existing recipe opens once its detail has loaded (also after recreation).
        if (target == NEW_CUSTOM_RECIPE || original != null) {
            CustomRecipeEditorDialog(
                original,
                recipeState,
                pantryState.data.items.map { it.ingredient },
                onSave = { draft ->
                    val save = if (original == null) {
                        recipes.saveCustomRecipe(draft)
                    } else {
                        recipes.updateCustomRecipe(draft)
                    }
                    save.join()
                    val saved = recipes.uiState.value.data.selectedRecipe
                    if (recipes.uiState.value.errorMessage == null && saved != null) {
                        detailKey = saved.recipeId
                        if (filter == RecipeFilter.MINE) recipes.loadCustom()
                        true
                    } else {
                        false
                    }
                },
                onDismissError = recipes::clearError,
                onDismiss = { editingRecipeId = null },
                sessionKey = accountState.data.user?.userId
            )
        }
    }
    if (showAdd) {
        AddIngredientDialog(
            pantryState,
            {
                pantry.searchIngredients(it)
            },
            pantry::scanBarcode,
            pantry::selectIngredient,
            onAdd = { quantity, unit, days ->
                val adding = pantry.submitStock(quantity, unit, days)
                if (adding != null) {
                    scope.launch {
                        adding.join()
                        if (pantry.uiState.value.errorMessage == null) {
                            showAdd = false
                            recommendations()
                        }
                    }
                }
            },
            onDismissError = pantry::clearError,
            onDismiss = { showAdd = false }
        )
    }
}

private const val NEW_CUSTOM_RECIPE = ""

/** What the shell's content area shows; [AnimatedContent] animates between these states. */
private data class Screen(val destination: Destination, val recipeId: String? = null) {
    companion object {
        const val SLIDE_MILLIS = 320
        const val FADE_MILLIS = 220
        const val TOP_BAR_HEIGHT_DP = 56

        /** Tabs slide a quarter of the width; recipe details slide in from the full width. */
        const val TAB_SLIDE_DIVISOR = 4
    }
}

/** Details push in from the end and pop back out; tabs slide toward their position in the bar. */
private fun AnimatedContentTransitionScope<Screen>.screenTransition(): ContentTransform {
    val slide = tween<IntOffset>(Screen.SLIDE_MILLIS, easing = FastOutSlowInEasing)
    val fade = tween<Float>(Screen.FADE_MILLIS)
    val opening = initialState.recipeId == null && targetState.recipeId != null
    val closing = initialState.recipeId != null && targetState.recipeId == null
    val forward = when {
        opening -> true
        closing -> false
        else -> targetState.destination.ordinal >= initialState.destination.ordinal
    }
    val sign = if (forward) 1 else -1
    val divisor = if (opening || closing) 1 else Screen.TAB_SLIDE_DIVISOR
    // Every view fills the same area, so no size animation (which would shift the layout) is used.
    return (slideInHorizontally(slide) { sign * it / divisor } + fadeIn(fade)) togetherWith
        (slideOutHorizontally(slide) { -sign * it / divisor } + fadeOut(fade)) using null
}

/**
 * Child of the app shell. Its height is reserved on every view, so showing or hiding the back
 * button never moves the content below it.
 */
@Composable
private fun KitchenTopBar(showBack: Boolean, onBack: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(Screen.TOP_BAR_HEIGHT_DP.dp).padding(horizontal = 4.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        AnimatedVisibility(showBack, enter = fadeIn(), exit = fadeOut()) {
            IconButton(onClick = onBack) {
                Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back))
            }
        }
    }
}

@Composable
private fun KitchenBottomBar(selected: Destination, onSelect: (Destination) -> Unit) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
        Destination.entries.forEach { destination ->
            NavigationBarItem(
                selected = destination == selected,
                onClick = { onSelect(destination) },
                icon = { Icon(painterResource(destination.icon), contentDescription = null) },
                label = { Text(stringResource(destination.label)) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onSurface,
                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                    indicatorColor = MaterialTheme.colorScheme.outlineVariant,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
        }
    }
}
