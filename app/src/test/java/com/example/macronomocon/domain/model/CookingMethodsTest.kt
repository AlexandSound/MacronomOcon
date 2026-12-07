package com.example.macronomocon.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CookingMethodsTest {
    private fun recipe(
        id: String,
        name: String = "Chicken",
        steps: List<String> = listOf("Season the chicken"),
        tools: List<String> = emptyList()
    ) = Recipe(id, name, steps, 5, 10, Difficulty.EASY, MealType.DINNER, "", tools)

    @Test
    fun aliasesSpellingAndCaseMapToSupportedMethods() {
        assertEquals("grilling", CookingMethods.canonical(" BBQ "))
        assertEquals("sauteing", CookingMethods.canonical("Sautéing"))
        assertEquals("stir frying", CookingMethods.canonical("stir-fry"))
        assertEquals("air frying", CookingMethods.canonical("Air  Fryer"))
        assertEquals("slow cooking", CookingMethods.canonical("crock-pot"))
        assertNull(CookingMethods.canonical("teleporting"))
        assertEquals(
            listOf("baking", "steaming"),
            CookingMethods.normalize(listOf("steam", "Bake", "baking", "campfire"))
        )
        assertEquals(
            listOf("campfire"),
            CookingMethods.unsupported(listOf("grill", "campfire", " "))
        )
    }

    @Test
    fun methodsMatchEquipmentStepsOrTitle() {
        assertEquals(
            1,
            CookingMethods.score(recipe("a", tools = listOf("Grill pan")), listOf("grilling"))
        )
        assertEquals(
            1,
            CookingMethods.score(recipe("b", steps = listOf("Preheat the oven.")), listOf("baking"))
        )
        assertEquals(
            1,
            CookingMethods.score(recipe("c", name = "Roasted Carrots"), listOf("roasting"))
        )
        assertEquals(
            2,
            CookingMethods.score(
                recipe("d", steps = listOf("Simmer the sauce", "Sautéed onions go on top")),
                listOf("boiling", "sauteing", "grilling")
            )
        )
        assertEquals(0, CookingMethods.score(recipe("e"), emptyList()))
    }

    @Test
    fun relatedMethodsAndLookalikeWordsDoNotMatch() {
        val airFried =
            recipe("a", tools = listOf("air fryer"), steps = listOf("Air-fry until crisp"))
        val stirFried = recipe("b", steps = listOf("Stir-fry the vegetables in a wok"))
        val panFried = recipe("c", steps = listOf("Fry the eggs"))
        assertEquals(0, CookingMethods.score(airFried, listOf("frying")))
        assertEquals(1, CookingMethods.score(airFried, listOf("air frying")))
        assertEquals(0, CookingMethods.score(stirFried, listOf("frying")))
        assertEquals(1, CookingMethods.score(stirFried, listOf("stir frying")))
        assertEquals(1, CookingMethods.score(panFried, listOf("frying")))
        // Ingredients such as smoked paprika or a refrigerator are not cooking methods.
        val pantry = recipe("d", steps = listOf("Add smoked paprika", "Chill in the fridge"))
        assertEquals(0, CookingMethods.score(pantry, listOf("smoking", "frying")))
    }

    @Test
    fun rankingIsStableAndKeepsEveryRecipe() {
        val plain = recipe("plain")
        val steamed = recipe("steamed", tools = listOf("steamer basket"))
        val plain2 = recipe("plain2")
        val grilledAndSteamed = recipe("both", tools = listOf("grill"), steps = listOf("Steam"))
        val input = listOf(plain, steamed, plain2, grilledAndSteamed)
        assertEquals(
            listOf("both", "steamed", "plain", "plain2"),
            CookingMethods.rank(input, listOf("grilling", "steaming")).map { it.recipeId }
        )
        assertEquals(input, CookingMethods.rank(input, emptyList()))
    }
}
