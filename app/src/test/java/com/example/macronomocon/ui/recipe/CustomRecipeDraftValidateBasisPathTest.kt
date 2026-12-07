package com.example.macronomocon.ui.recipe

import org.junit.Assert.*
import org.junit.Test

/**
 * Basis path testing for CustomRecipeDraft.validate (SRS 3.1.24 Create custom recipe), the
 * validation that decides whether the custom recipe form may be saved.
 *
 * Flow graph nodes (line numbers in CustomRecipeDraft.kt; a, b mark separate conditions on
 * one line joined by a short-circuit &&; the row predicates inside filter/none are treated as
 * one condition per node, as the `any` checks are in PasswordPolicyTest):
 *   120   start with an empty set of field errors
 *   121   title (trimmed) length is not in 1..200            true: add TITLE
 *   122   prep minutes do not parse                          true: add PREP_TIME
 *   123   cook minutes do not parse                          true: add COOK_TIME
 *   124a  servings is not blank                              false: skip to 125
 *   124b  servings do not parse to 1..100                    true: add SERVINGS
 *   125   cuisine (trimmed) longer than 100 characters       true: add CUISINE
 *   126a  image URL is not blank                             false: skip to 128
 *   126b  image URL is not a valid https URL                 true: add IMAGE_URL
 *   128   collect indexes of partly filled, invalid ingredient rows
 *   131   no ingredient row is filled and valid              true: add INGREDIENTS
 *   132   collect indexes of steps longer than 2000 characters
 *   133   no step is non-blank                               true: add STEPS
 *   134   return DraftErrors(fields, ingredientRows, stepRows)
 * Each decision's false exit falls through to the next line; 124a/126a false skip their b
 * condition, and 124b/126b false skip the "add" (no error).
 *
 * Cyclomatic complexity V(G) = 10 decision nodes + 1 = 11
 *
 * Independent paths ("T" = condition true, unlisted conditions take the false branch;
 * the base draft leaves servings and image URL blank):
 *   P1:  120 -> 121 -> 122 -> 123 -> 124a -> 125 -> 126a -> 128 -> 131 -> 132 -> 133 -> 134
 *                                                        -> p1_validDraftHasNoErrors
 *   P2:  120 -> 121T -> 122 ... -> 134                   -> p2_blankTitle
 *   P3:  120 -> 121 -> 122T -> 123 ... -> 134            -> p3_invalidPrepTime
 *   P4:  ... -> 122 -> 123T -> 124a ... -> 134           -> p4_invalidCookTime
 *   P5:  ... -> 123 -> 124aT -> 124b -> 125 ... -> 134   -> p5_validServings
 *   P6:  ... -> 123 -> 124aT -> 124bT -> 125 ... -> 134  -> p6_invalidServings
 *   P7:  ... -> 124a -> 125T -> 126a ... -> 134          -> p7_cuisineTooLong
 *   P8:  ... -> 125 -> 126aT -> 126b -> 128 ... -> 134   -> p8_validHttpsImageUrl
 *   P9:  ... -> 125 -> 126aT -> 126bT -> 128 ... -> 134  -> p9_nonHttpsImageUrl
 *   P10: ... -> 128 -> 131T -> 132 -> 133 -> 134         -> p10_noValidIngredient
 *   P11: ... -> 131 -> 132 -> 133T -> 134                -> p11_noSteps
 */
class CustomRecipeDraftValidateBasisPathTest {
    private val base = CustomRecipeDraft(
        title = "Lemon rice",
        ingredients = listOf(IngredientDraft("Rice", "200", "g")),
        steps = listOf("Cook the rice")
    )

    private fun fields(draft: CustomRecipeDraft) = draft.validate().fields

    @Test
    fun p1_validDraftHasNoErrors() {
        val errors = base.validate()
        assertTrue(errors.isEmpty)
        assertTrue(errors.ingredientRows.isEmpty())
        assertTrue(errors.stepRows.isEmpty())
    }

    @Test
    fun p2_blankTitle() = assertEquals(setOf(DraftField.TITLE), fields(base.copy(title = "  ")))

    @Test
    fun p3_invalidPrepTime() =
        assertEquals(setOf(DraftField.PREP_TIME), fields(base.copy(prepMinutes = "-1")))

    @Test
    fun p4_invalidCookTime() =
        assertEquals(setOf(DraftField.COOK_TIME), fields(base.copy(cookMinutes = "10081")))

    @Test
    fun p5_validServings() = assertTrue(base.copy(servings = "4").validate().isEmpty)

    @Test
    fun p6_invalidServings() =
        assertEquals(setOf(DraftField.SERVINGS), fields(base.copy(servings = "0")))

    @Test
    fun p7_cuisineTooLong() = assertEquals(
        setOf(DraftField.CUISINE),
        fields(base.copy(cuisine = "c".repeat(CustomRecipeDraft.MAX_CUISINE + 1)))
    )

    @Test
    fun p8_validHttpsImageUrl() =
        assertTrue(base.copy(imageUrl = "https://example.com/rice.jpg").validate().isEmpty)

    @Test
    fun p9_nonHttpsImageUrl() = assertEquals(
        setOf(DraftField.IMAGE_URL),
        fields(base.copy(imageUrl = "http://example.com/rice.jpg"))
    )

    @Test
    fun p10_noValidIngredient() {
        val errors = base.copy(ingredients = listOf(IngredientDraft())).validate()
        assertEquals(setOf(DraftField.INGREDIENTS), errors.fields)
        assertTrue(errors.ingredientRows.isEmpty())
    }

    @Test
    fun p11_noSteps() =
        assertEquals(setOf(DraftField.STEPS), fields(base.copy(steps = listOf(" "))))
}
