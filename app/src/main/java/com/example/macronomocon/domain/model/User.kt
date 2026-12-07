package com.example.macronomocon.domain.model

import java.time.LocalDate

/** Account aggregate. Password verification, OTP, and lockouts belong to the authentication service. */
data class User(
    val userId: String,
    val email: String,
    val displayName: String,
    val twoFactorEnabled: Boolean = false,
    val preferences: UserPreferences = UserPreferences(),
    val favoriteRecipeIds: Set<String> = emptySet(),
    val blockedRecipeIds: Set<String> = emptySet(),
    val pantry: Pantry = Pantry()
) {
    init {
        require(userId.isNotBlank())
    }

    /** The user owns its preferences (composition); edits go through these methods (SRS 3.1.5). */
    fun updatePreferences(preferences: UserPreferences): User = copy(preferences = preferences)

    fun setFoodPreferences(
        dietaryRestrictions: List<String>,
        preferredCuisines: List<String>,
        cookingMethods: List<String>
    ): User = updatePreferences(
        preferences.copy(
            dietaryRestrictions = dietaryRestrictions,
            preferredCuisines = preferredCuisines,
            cookingMethods = cookingMethods
        )
    )

    fun setNotificationsEnabled(enabled: Boolean): User =
        updatePreferences(preferences.copy(notificationsEnabled = enabled))

    fun replacePantryItems(items: List<PantryItem>) = pantry.replaceItems(items)

    fun addPantryItem(item: PantryItem) = pantry.addItem(item)

    fun removePantryItems(itemIds: Set<String>) =
        pantry.removeItems(pantry.items.filter { it.pantryItemId in itemIds })

    fun removeExpiredPantryItems(today: LocalDate = LocalDate.now()) =
        pantry.removeItems(pantry.getExpired(today))

    fun recordMeal(recipe: Recipe, today: LocalDate = LocalDate.now()) =
        pantry.deductIngredients(recipe, today)
}
