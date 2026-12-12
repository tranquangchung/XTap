package com.xtap.app.data

import java.util.Locale

/**
 * Language model.
 * Source list includes "Auto (Latin Characters)"; target list does not.
 */
object Languages {

    const val AUTO = "Auto (Latin Characters)"

    val SOURCE_LIST: List<String> = listOf(
        "Auto (Latin Characters)", "English", "Spanish", "Afrikaans", "Albanian", "Amharic", "Arabic", "Armenian",
        "Azerbaijani", "Basque", "Bengali", "Bulgarian", "Bosnian", "Catalan", "Chinese - Simplified",
        "Chinese - Traditional", "Cebuano", "Croatian", "Czech", "Danish", "Dutch", "Esperanto",
        "Estonian", "Filipino", "Finnish", "French", "Galician", "German", "Georgian", "Greek",
        "Gujarati", "Haitian Creole", "Hausa", "Hindi", "Hungarian", "Hebrew", "Icelandic",
        "Indonesian", "Irish", "Italian", "Japanese", "Javanese", "Kannada", "Kazakh", "Korean",
        "Khmer", "Kyrgyz", "Kurdish", "Latin", "Latvian", "Lao", "Lithuanian", "Luxembourgish",
        "Malagasy", "Malay", "Malayalam", "Maltese", "Maori", "Macedonian", "Marathi", "Myanmar",
        "Nepali", "Norwegian", "Odia", "Pashto", "Persian", "Polish", "Portuguese",
        "Portuguese (Brazil)", "Punjabi", "Russian", "Romanian", "Samoan", "Scots Gaelic", "Shona",
        "Slovak", "Slovenian", "Serbian", "Sinhala", "Somali", "Swahili", "Swedish", "Tajik",
        "Tamil", "Thai", "Telugu", "Turkish", "Ukrainian", "Urdu", "Uzbek", "Vietnamese", "Welsh",
        "Xhosa", "Yiddish", "Zulu"
    )

    val TARGET_LIST: List<String> = listOf(
        "English", "Spanish", "Afrikaans", "Albanian", "Amharic", "Arabic", "Armenian", "Azerbaijani",
        "Basque", "Belarusian", "Bengali", "Bosnian", "Bulgarian", "Catalan", "Cebuano",
        "Chinese - Simplified", "Chinese - Traditional", "Corsican", "Croatian", "Czech", "Danish",
        "Dutch", "Esperanto", "Estonian", "Filipino", "Finnish", "French", "Frisian", "Galician",
        "Georgian", "German", "Greek", "Gujarati", "Haitian Creole", "Hausa", "Hawaiian", "Hebrew",
        "Hindi", "Hmong", "Hungarian", "Icelandic", "Igbo", "Indonesian", "Irish", "Italian",
        "Japanese", "Javanese", "Kannada", "Kazakh", "Khmer", "Korean", "Kurdish", "Kyrgyz", "Lao",
        "Latin", "Latvian", "Lithuanian", "Luxembourgish", "Macedonian", "Malagasy", "Malay",
        "Malayalam", "Maltese", "Maori", "Marathi", "Mongolian", "Myanmar", "Nepali", "Norwegian",
        "Nyanja", "Odia", "Pashto", "Persian", "Polish", "Portuguese", "Portuguese (Brazil)",
        "Punjabi", "Romanian", "Russian", "Samoan", "Scots Gaelic", "Serbian", "Sesotho", "Shona",
        "Sindhi", "Sinhala", "Slovak", "Slovenian", "Somali", "Sundanese", "Swahili", "Swedish",
        "Tagalog", "Tajik", "Tamil", "Telugu", "Thai", "Turkish", "Ukrainian", "Urdu", "Uzbek",
        "Vietnamese", "Welsh", "Xhosa", "Yiddish", "Yoruba", "Zulu"
    )

    /** Languages supported by the multi-language (manga) mode. */
    val MULTI_LANGUAGE: List<String> = listOf(
        "English", "Arabic", "Chinese", "French", "Indonesian", "Japanese", "Korean",
        "Persian", "Portuguese", "Russian", "Spanish", "Thai", "Vietnamese"
    )

    /**
     * Display-name -> code map:
     *  1. every ISO language mapped from its English display name (lowercased)
     *  2. explicit overrides (applied after, so they win)
     */
    private val displayToCode: Map<String, String> = run {
        val map = mutableMapOf<String, String>()
        runCatching {
            for (iso in Locale.getISOLanguages()) {
                val display = Locale(iso).getDisplayLanguage(Locale.ENGLISH).lowercase(Locale.ROOT)
                map[display] = iso
            }
        }
        map["chinese - simplified"] = "zh"
        map["chinese - traditional"] = "zh-TW"
        map["portuguese (brazil)"] = "pt-BR"
        map["greek"] = "el"
        map["hawaiian"] = "haw"
        map["khmer"] = "km"
        map["kyrgyz"] = "ky"
        map["maori"] = "mi"
        map["pashto"] = "ps"
        map["scots"] = "gd"
        map["slovenian"] = "sl"
        map["haitian creole"] = "ht"
        map["filipino"] = "fil"
        map["cebuano"] = "ceb"
        map["frisian"] = "fy"
        map["hmong"] = "hmn"
        map["javanese"] = "jw"
        map["myanmar"] = "my"
        map["burmese"] = "my"
        map["punjabi"] = "pa"
        map["sesotho"] = "st"
        map["odia"] = "or"
        map["auto (latin characters)"] = "auto"
        map["bengali"] = "bn"
        map["galician"] = "gl"
        map["tagalog"] = "tl"
        map["mongolian"] = "mn"
        map
    }

    /**
     * Maps a display name (e.g. "Chinese - Simplified") to a code, mirroring
     * the lookup rule:
     *  - lowercase+trim lookup in the map
     *  - else first [a-z]+ token lookup (if token length > 1)
     *  - else return the input unchanged
     */
    fun toBcp47(displayName: String): String {
        if (displayName.isEmpty()) return displayName
        val trimmed = displayName.lowercase(Locale.ROOT).trim()
        displayToCode[trimmed]?.let { return it }
        val token = Regex("[a-z]+").find(trimmed)?.value
        if (token != null && token.length > 1) {
            displayToCode[token]?.let { return it }
        }
        return displayName
    }

    /**
     * Legacy code fixups kept for compatibility (used when a stored
     * code needs normalization, e.g. old "in" -> "id").
     */
    fun fixLegacyCode(code: String): String = when (code) {
        "in" -> "id"
        "iw" -> "he"
        "jw" -> "jv"
        "nb", "nn" -> "no"
        "tl" -> "fil"
        else -> code
    }

    /** Best-effort device language mapped onto the target list. */
    fun deviceLanguage(): String? {
        val tag = Locale.getDefault().toLanguageTag()
        val base = tag.substringBefore('-')
        return TARGET_LIST.firstOrNull {
            toBcp47(it).substringBefore('-').equals(base, ignoreCase = true)
        }
    }
}