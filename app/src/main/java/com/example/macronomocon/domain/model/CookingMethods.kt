package com.example.macronomocon.domain.model

/**
 * Cooking-method preferences (SRS 3.1.5) are soft: they reorder results and never exclude a
 * recipe. Spoonacular's `equipment` filter would drop every recipe lacking that exact tool, so a
 * recipe instead matches a method when its equipment, steps or title mention one of the method's
 * terms, e.g. "grilling" matches a "grill" tool or a step that says "barbecue the chicken".
 */
object CookingMethods {
    private fun terms(vararg patterns: String) =
        patterns.map { Regex("\\b(?:$it)\\b", RegexOption.IGNORE_CASE) }

    // Fried words preceded by "air" or "stir" belong to those methods, not to frying.
    private const val FRY = "fr(?:y|ies|ied|ying)"

    /** Supported methods mapped to the words that show a recipe uses them. */
    val matchers: Map<String, List<Regex>> = linkedMapOf(
        "air frying" to terms("air[ -]?fr(?:y|yer|yers|ied|ying)"),
        "baking" to terms("bak(?:e|es|ed|ing)", "ovens?"),
        "boiling" to terms("boil(?:s|ed|ing)?", "simmer(?:s|ed|ing)?"),
        "braising" to terms("brais(?:e|es|ed|ing)"),
        "broiling" to terms("broil(?:s|ed|ing|er)?"),
        "frying" to terms("(?<!air )(?<!air-)(?<!stir )(?<!stir-)$FRY", "deep[ -]?fryer"),
        "grilling" to terms("grill(?:s|ed|ing)?", "barbecue[ds]?", "bbq"),
        "microwaving" to terms("microwav(?:e|es|ed|ing)"),
        "poaching" to terms("poach(?:es|ed|ing)?"),
        "pressure cooking" to terms("pressure[ -]?cook(?:er|ed|ing)?", "instant pot"),
        "roasting" to terms("roast(?:s|ed|ing)?"),
        "sauteing" to terms("saut[eé]e?(?:s|d|ing)?"),
        "slow cooking" to terms("slow[ -]?cook(?:er|ed|ing)?", "crock[ -]?pot"),
        "smoking" to terms("smok(?:e|es|ing|er)"),
        "steaming" to terms("steam(?:s|ed|ing|er)?"),
        "stir frying" to terms("stir[ -]?$FRY", "woks?")
    )

    val supported: Set<String> = matchers.keys

    private val aliases = mapOf(
        "air fry" to "air frying", "air fryer" to "air frying", "bake" to "baking",
        "boil" to "boiling", "simmer" to "boiling", "simmering" to "boiling",
        "braise" to "braising", "broil" to "broiling", "fry" to "frying",
        "pan frying" to "frying", "deep frying" to "frying", "grill" to "grilling",
        "barbecue" to "grilling", "barbecuing" to "grilling", "bbq" to "grilling",
        "microwave" to "microwaving", "poach" to "poaching",
        "pressure cooker" to "pressure cooking", "instant pot" to "pressure cooking",
        "roast" to "roasting", "saute" to "sauteing", "sauteeing" to "sauteing",
        "slow cooker" to "slow cooking", "crock pot" to "slow cooking",
        "crockpot" to "slow cooking", "smoke" to "smoking", "steam" to "steaming",
        "stir fry" to "stir frying"
    )

    /** The supported method [value] names, or null when it is not recognized. */
    fun canonical(value: String): String? {
        val text = value.trim().lowercase().replace('é', 'e').replace('-', ' ')
            .replace(Regex("\\s+"), " ")
        val method = aliases[text] ?: text
        return method.takeIf { it in supported }
    }

    /** Recognized methods, deduplicated and sorted; unrecognized entries are dropped. */
    fun normalize(values: List<String>): List<String> =
        values.mapNotNull(::canonical).distinct().sorted()

    /** Entries that are not a supported method or alias. */
    fun unsupported(values: List<String>): List<String> =
        values.filter { it.isNotBlank() && canonical(it) == null }

    /** How many of [methods] (canonical names) the recipe's tools, steps or title mention. */
    fun score(recipe: Recipe, methods: Collection<String>): Int {
        if (methods.isEmpty()) return 0
        val text = (recipe.toolsNeeded + recipe.instructions + recipe.name).joinToString("\n")
        return methods.count { method ->
            matchers[method].orEmpty().any { it.containsMatchIn(text) }
        }
    }

    /** Recipes matching more preferred methods first; ties keep their order (stable sort). */
    fun rank(recipes: List<Recipe>, methods: Collection<String>): List<Recipe> =
        if (methods.isEmpty()) recipes else recipes.sortedByDescending { score(it, methods) }
}
