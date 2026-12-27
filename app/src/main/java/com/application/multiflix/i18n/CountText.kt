package com.application.multiflix.i18n

private val sourceCountRegex = Regex("""^(\d[\d.,]*)\s+(filmes?|s[eé]ries?|títulos?)$""", RegexOption.IGNORE_CASE)

/**
 * Localizes the source-supplied count label of a collection card ("128 filmes", "12 séries")
 * when the app is in English. Titles, genre names and any other source text stay unchanged.
 */
fun localizeSourceCountLabel(label: String?): String? {
    if (label == null) return null
    if (AppStrings.current() != AppLanguage.EN) return label
    val match = sourceCountRegex.matchEntire(label.trim()) ?: return label
    val count = match.groupValues[1]
    val noun = match.groupValues[2].lowercase()
    val english = when {
        noun.startsWith("filme") -> if (count == "1") "movie" else "movies"
        noun.contains("rie") -> "series"
        noun.startsWith("t") -> if (count == "1") "title" else "titles"
        else -> return label
    }
    return "$count $english"
}
