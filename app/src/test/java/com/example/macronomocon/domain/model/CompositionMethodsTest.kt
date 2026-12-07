package com.example.macronomocon.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CompositionMethodsTest {
    private val user = User("me", "me@example.com", "Me")
    private val recipe = Recipe(
        "recipe", "Recipe", listOf("Cook"), 0, 0, Difficulty.EASY, MealType.LUNCH, "Any", emptyList()
    )

    @Test
    fun userChangesItsOwnPreferences() {
        val edited = user.setFoodPreferences(listOf("vegan"), listOf("thai"), listOf("bake"))
        assertEquals(listOf("vegan"), edited.preferences.dietaryRestrictions)
        assertEquals(listOf("thai"), edited.preferences.preferredCuisines)
        assertEquals(listOf("bake"), edited.preferences.cookingMethods)
        assertTrue(edited.preferences.notificationsEnabled)

        val muted = edited.setNotificationsEnabled(false)
        assertFalse(muted.preferences.notificationsEnabled)
        assertEquals(listOf("vegan"), muted.preferences.dietaryRestrictions)

        assertEquals(UserPreferences(), muted.updatePreferences(UserPreferences()).preferences)
        assertEquals(UserPreferences(), user.preferences)
    }

    @Test
    fun recipeOwnsItsComments() {
        val first = Comment("one", "author", "First")
        val second = Comment("two", "author", "Second")
        val discussed = recipe.addComment(first).addComment(second)
        assertEquals(listOf(first, second), discussed.comments)
        assertTrue(recipe.comments.isEmpty())

        val liked = second.like(user)
        assertEquals(listOf(first, liked), discussed.updateComment(liked).comments)
        assertEquals(listOf(second), discussed.removeComment(first).comments)
        assertEquals(listOf(first), discussed.replaceComments(listOf(first)).comments)
    }

    @Test(expected = IllegalArgumentException::class)
    fun recipeRejectsUpdatesToCommentsItDoesNotOwn() {
        recipe.updateComment(Comment("missing", "author", "Text"))
    }
}
