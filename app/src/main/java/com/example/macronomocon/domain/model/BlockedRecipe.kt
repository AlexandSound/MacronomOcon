package com.example.macronomocon.domain.model

/** A bookmark summary stays manageable even when the original recipe is no longer available. */
data class BlockedRecipe(val recipeId: String, val name: String = "")
