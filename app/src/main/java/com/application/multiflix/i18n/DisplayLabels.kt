package com.application.multiflix.i18n

/** Localized display text for source badges such as "Novo" / "Destaque". */
fun localizeBadgeLabel(badge: String?): String? {
    val value = badge?.trim().orEmpty()
    if (value.isEmpty()) return null
    return when (value.lowercase(java.util.Locale.ROOT)) {
        "novo", "new" -> l("Novo", "New")
        "destaque", "featured" -> l("Destaque", "Featured")
        else -> value
    }
}

private val EN_TO_PT = mapOf(
    "portuguese" to "Português",
    "brazilian portuguese" to "Português (Brasil)",
    "european portuguese" to "Português (Portugal)",
    "english" to "Inglês",
    "spanish" to "Espanhol",
    "castilian" to "Castelhano",
    "romanian" to "Romeno",
    "french" to "Francês",
    "german" to "Alemão",
    "italian" to "Italiano",
    "japanese" to "Japonês",
    "korean" to "Coreano",
    "chinese" to "Chinês",
    "mandarin" to "Mandarim",
    "cantonese" to "Cantonês",
    "russian" to "Russo",
    "arabic" to "Árabe",
    "hindi" to "Híndi",
    "turkish" to "Turco",
    "polish" to "Polonês",
    "dutch" to "Neerlandês",
    "swedish" to "Sueco",
    "norwegian" to "Norueguês",
    "danish" to "Dinamarquês",
    "finnish" to "Finlandês",
    "czech" to "Checo",
    "greek" to "Grego",
    "hebrew" to "Hebraico",
    "thai" to "Tailandês",
    "vietnamese" to "Vietnamita",
    "indonesian" to "Indonésio",
    "malay" to "Malaio",
    "ukrainian" to "Ucraniano",
    "bulgarian" to "Búlgaro",
    "hungarian" to "Húngaro",
    "croatian" to "Croata",
    "serbian" to "Sérvio",
    "slovak" to "Eslovaco",
    "slovenian" to "Esloveno",
    "catalan" to "Catalão",
    "galician" to "Galego",
    "latin" to "Latim",
    "persian" to "Persa",
    "farsi" to "Persa",
    "bengali" to "Bengali",
    "tamil" to "Tâmil",
    "telugu" to "Telugu",
    "malayalam" to "Malaiala",
    "punjabi" to "Punjabi",
    "urdu" to "Urdu",
    "swahili" to "Suaíli",
    "albanian" to "Albanês",
    "lithuanian" to "Lituano",
    "latvian" to "Letão",
    "estonian" to "Estónio",
    "icelandic" to "Islandês",
    "macedonian" to "Macedónio",
    "bosnian" to "Bósnio",
    "georgian" to "Georgiano",
    "armenian" to "Arménio",
    "kazakh" to "Cazaque",
    "mongolian" to "Mongol",
    "nepali" to "Nepalês",
    "sinhala" to "Cingalês",
    "burmese" to "Birmanês",
    "lao" to "Laosiano",
    "tagalog" to "Tagalo",
    "dubbed" to "Dublado",
    "subbed" to "Legendado",
    "subtitled" to "Legendado",
    "default" to "Padrão",
    "channel" to "Canal",
    "brazil" to "Brasil",
    "latin america" to "América Latina",
    "spain" to "Espanha"
)

private val PT_TO_EN = mapOf(
    "português" to "Portuguese",
    "portugues" to "Portuguese",
    "inglês" to "English",
    "ingles" to "English",
    "espanhol" to "Spanish",
    "castelhano" to "Castilian",
    "romeno" to "Romanian",
    "francês" to "French",
    "frances" to "French",
    "alemão" to "German",
    "alemao" to "German",
    "italiano" to "Italian",
    "japonês" to "Japanese",
    "japones" to "Japanese",
    "coreano" to "Korean",
    "chinês" to "Chinese",
    "chines" to "Chinese",
    "mandarim" to "Mandarin",
    "cantonês" to "Cantonese",
    "cantones" to "Cantonese",
    "russo" to "Russian",
    "árabe" to "Arabic",
    "arabe" to "Arabic",
    "híndi" to "Hindi",
    "hindi" to "Hindi",
    "turco" to "Turkish",
    "polonês" to "Polish",
    "polones" to "Polish",
    "neerlandês" to "Dutch",
    "neerlandes" to "Dutch",
    "sueco" to "Swedish",
    "norueguês" to "Norwegian",
    "noruegues" to "Norwegian",
    "dinamarquês" to "Danish",
    "dinamarques" to "Danish",
    "finlandês" to "Finnish",
    "finlandes" to "Finnish",
    "checo" to "Czech",
    "grego" to "Greek",
    "hebraico" to "Hebrew",
    "tailandês" to "Thai",
    "tailandes" to "Thai",
    "vietnamita" to "Vietnamese",
    "indonésio" to "Indonesian",
    "indonesio" to "Indonesian",
    "malaio" to "Malay",
    "ucraniano" to "Ukrainian",
    "búlgaro" to "Bulgarian",
    "bulgaro" to "Bulgarian",
    "húngaro" to "Hungarian",
    "hungaro" to "Hungarian",
    "croata" to "Croatian",
    "sérvio" to "Serbian",
    "servio" to "Serbian",
    "eslovaco" to "Slovak",
    "esloveno" to "Slovenian",
    "catalão" to "Catalan",
    "catalao" to "Catalan",
    "galego" to "Galician",
    "latim" to "Latin",
    "persa" to "Persian",
    "bengali" to "Bengali",
    "tâmil" to "Tamil",
    "tamil" to "Tamil",
    "telugu" to "Telugu",
    "malaiala" to "Malayalam",
    "punjabi" to "Punjabi",
    "urdu" to "Urdu",
    "suaíli" to "Swahili",
    "suaili" to "Swahili",
    "albanês" to "Albanian",
    "albanes" to "Albanian",
    "lituano" to "Lithuanian",
    "letão" to "Latvian",
    "letao" to "Latvian",
    "estónio" to "Estonian",
    "estonio" to "Estonian",
    "islandês" to "Icelandic",
    "islandes" to "Icelandic",
    "macedónio" to "Macedonian",
    "macedonio" to "Macedonian",
    "bósnio" to "Bosnian",
    "bosnio" to "Bosnian",
    "georgiano" to "Georgian",
    "arménio" to "Armenian",
    "armenio" to "Armenian",
    "cazaque" to "Kazakh",
    "mongol" to "Mongolian",
    "nepalês" to "Nepali",
    "nepales" to "Nepali",
    "cingalês" to "Sinhala",
    "cingales" to "Sinhala",
    "birmanês" to "Burmese",
    "birmanes" to "Burmese",
    "laosiano" to "Lao",
    "tagalo" to "Tagalog",
    "dublado" to "Dubbed",
    "legendado" to "Subbed",
    "padrão" to "Default",
    "padrao" to "Default",
    "canal" to "Channel",
    "brasil" to "Brazil",
    "américa latina" to "Latin America",
    "america latina" to "Latin America",
    "espanha" to "Spain"
)

private val EN_KEYS = EN_TO_PT.entries.sortedByDescending { it.key.length }
private val PT_KEYS = PT_TO_EN.entries.sortedByDescending { it.key.length }

private fun compilePatterns(entries: List<Map.Entry<String, String>>): List<Pair<Regex, String>> =
    entries.map { (key, value) ->
        Regex("(?i)(?<![\\p{L}])" + Regex.escape(key) + "(?![\\p{L}])") to value
    }

// Compiled once: this runs in composition code, and rebuilding the regex list on every
// call blocked the main thread when the player OSD opened (ANR on TV).
private val EN_PATTERNS = compilePatterns(EN_KEYS)
private val PT_PATTERNS = compilePatterns(PT_KEYS)
private val EN_CACHE = java.util.concurrent.ConcurrentHashMap<String, String>()
private val PT_CACHE = java.util.concurrent.ConcurrentHashMap<String, String>()
private const val MAX_CACHE_ENTRIES = 256

/**
 * Translates known provider track/language labels to the active app language, for display
 * only. Unknown labels (for example file names like `Movie.srt`) are returned unchanged.
 */
fun localizeTrackLabel(label: String): String {
    val trimmed = label.trim()
    if (trimmed.isEmpty()) return label
    val isEnglish = AppStrings.current() == AppLanguage.EN
    val cache = if (isEnglish) PT_CACHE else EN_CACHE
    cache[trimmed]?.let { return it }
    val patterns = if (isEnglish) PT_PATTERNS else EN_PATTERNS
    var out = trimmed
    for ((pattern, value) in patterns) {
        out = pattern.replace(out, value)
    }
    if (cache.size < MAX_CACHE_ENTRIES) cache[trimmed] = out
    return out
}
