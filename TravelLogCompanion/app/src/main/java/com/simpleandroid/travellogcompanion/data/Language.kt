package com.simpleandroid.travellogcompanion.data

import java.util.Locale

const val DEFAULT_LANGUAGE = "English"
const val MAX_LANGUAGE_ISSUES_SHOWN = 12

private class PlaceholderFormatException : Exception()

/** The `{name}` fields of a text; throws on a single "{" or "}" (Python's `string.Formatter().parse`). */
private fun placeholdersOf(text: String): Set<String> {
    val found = LinkedHashSet<String>()
    var index = 0
    while (index < text.length) {
        val char = text[index]
        if (char == '{') {
            if (index + 1 < text.length && text[index + 1] == '{') {
                index += 2
                continue
            }
            val close = text.indexOf('}', index + 1)
            if (close < 0) throw PlaceholderFormatException()
            found.add(text.substring(index + 1, close).takeWhile { it != '!' && it != ':' })
            index = close + 1
        } else if (char == '}') {
            if (index + 1 < text.length && text[index + 1] == '}') {
                index += 2
                continue
            }
            throw PlaceholderFormatException()
        } else {
            index++
        }
    }
    return found
}

/** Returns "" if the placeholders of [text] match those of [reference], otherwise a description of the problem. */
fun placeholderProblem(reference: String, text: String): String {
    val found = try {
        placeholdersOf(text)
    } catch (error: PlaceholderFormatException) {
        return "contains a single { or } (placeholders must look like {name})"
    }
    val expected = placeholdersOf(reference)
    if (found == expected) return ""
    val parts = ArrayList<String>()
    val missing = (expected - found).sorted()
    val unknown = (found - expected).sorted()
    if (missing.isNotEmpty()) parts.add("missing " + missing.joinToString(", ") { "{$it}" })
    if (unknown.isNotEmpty()) parts.add("unknown " + unknown.joinToString(", ") { "{$it}" })
    return parts.joinToString("; ")
}

/** `text.format(**values)`; throws if a field has no value. */
private fun formatText(text: String, values: Map<String, Any?>): String {
    val out = StringBuilder()
    var index = 0
    while (index < text.length) {
        val char = text[index]
        if (char == '{') {
            if (index + 1 < text.length && text[index + 1] == '{') {
                out.append('{')
                index += 2
                continue
            }
            val close = text.indexOf('}', index + 1)
            if (close < 0) throw PlaceholderFormatException()
            val name = text.substring(index + 1, close).takeWhile { it != '!' && it != ':' }
            if (!values.containsKey(name)) throw PlaceholderFormatException()
            out.append(values[name].toString())
            index = close + 1
        } else if (char == '}') {
            if (index + 1 < text.length && text[index + 1] == '}') {
                out.append('}')
                index += 2
                continue
            }
            throw PlaceholderFormatException()
        } else {
            out.append(char)
            index++
        }
    }
    return out.toString()
}

private fun findJsonLine(lines: List<String>, name: String, start: Int = 0): Int {
    val pattern = Regex("^\\s*\"" + Regex.escape(name) + "\"\\s*:")
    for (index in start until lines.size) {
        if (pattern.containsMatchIn(lines[index])) return index + 1
    }
    return start + 1
}

/** Index of the line (0-based) and column (1-based) for a character position in [text]. */
private fun lineAndColumn(text: String, position: Int): Pair<Int, Int> {
    val clamped = position.coerceIn(0, text.length)
    var line = 1
    var column = 1
    for (i in 0 until clamped) {
        if (text[i] == '\n') {
            line++
            column = 1
        } else {
            column++
        }
    }
    return line to column
}

/** The result of checking one language file: the valid strings per language and the problems found. */
class LanguageCheck(val languages: Map<String, Map<String, String>>, val issues: List<String>)

/**
 * Holds all languages. English is the reference: a language only has to translate the keys it wants,
 * everything else falls back to English.
 *
 * Sources (later ones win): the bundled desktop file, the bundled Android-only texts, and the file of
 * languages the user added. [desktopJson] and [androidJson] are the contents of the two bundled assets.
 */
class LanguageManager(desktopJson: String, androidJson: String) {
    private val bundledDesktop: Map<String, Map<String, String>>
    private val bundledAndroid: Map<String, Map<String, String>>

    /** All English texts (desktop and Android): the list of valid keys and the final fallback. */
    val defaults: Map<String, String>

    private var languages: Map<String, Map<String, String>> = emptyMap()
    private var userLanguages: Map<String, Map<String, String>> = emptyMap()

    var current: String = DEFAULT_LANGUAGE
        private set
    private var strings: Map<String, String> = emptyMap()

    init {
        val desktop = parseBundled(desktopJson)
        val android = parseBundled(androidJson)
        bundledDesktop = desktop
        bundledAndroid = android
        defaults = (desktop[DEFAULT_LANGUAGE] ?: emptyMap()) + (android[DEFAULT_LANGUAGE] ?: emptyMap())
        rebuild()
    }

    private fun parseBundled(text: String): Map<String, Map<String, String>> {
        val data = Json.parse(text.removePrefix("\uFEFF"))
        val result = LinkedHashMap<String, Map<String, String>>()
        for ((name, block) in (data as Map<*, *>)) {
            result[name as String] = (block as Map<*, *>).entries.associate { it.key as String to it.value as String }
        }
        return result
    }

    private fun bundledStrings(language: String): Map<String, String> =
        (bundledDesktop[language] ?: emptyMap()) + (bundledAndroid[language] ?: emptyMap())

    private fun rebuild() {
        val result = LinkedHashMap<String, Map<String, String>>()
        val names = LinkedHashSet<String>()
        names.add(DEFAULT_LANGUAGE)
        names.addAll(bundledDesktop.keys)
        names.addAll(bundledAndroid.keys)
        names.addAll(userLanguages.keys)
        for (name in names) {
            result[name] = defaults + bundledStrings(name) + (userLanguages[name] ?: emptyMap())
        }
        languages = result
        setLanguage(current)
    }

    fun names(): List<String> = languages.keys.toList()

    fun isUserAdded(name: String): Boolean = name in userLanguages

    fun setLanguage(name: String) {
        current = if (name in languages) name else DEFAULT_LANGUAGE
        strings = languages.getValue(current)
    }

    /** Checks the text of a language file. Broken strings are left out (English is shown for them). */
    fun check(text: String): LanguageCheck {
        val issues = ArrayList<String>()
        val accepted = LinkedHashMap<String, Map<String, String>>()
        val source = text.removePrefix("\uFEFF")
        val data: Any? = try {
            Json.parse(source)
        } catch (error: JsonParseException) {
            val (line, column) = lineAndColumn(source, error.position)
            val message = error.message.orEmpty().substringBefore(": char")
            issues.add("Line $line, column $column: JSON syntax error ($message); check this line and the one above it")
            return LanguageCheck(accepted, issues)
        }
        if (data !is Map<*, *>) {
            issues.add("Line 1: the file must contain one object per language")
            return LanguageCheck(accepted, issues)
        }
        val lines = source.lines()
        for ((rawName, block) in data) {
            val language = rawName as String
            val headerLine = findJsonLine(lines, language)
            if (block !is Map<*, *>) {
                issues.add("Line $headerLine: language '$language' must contain key/value pairs")
                continue
            }
            val valid = LinkedHashMap<String, String>()
            for ((rawKey, value) in block) {
                val key = rawKey as String
                val line = findJsonLine(lines, key, headerLine)
                val reference = defaults[key]
                if (reference == null) {
                    issues.add("Line $line: unknown key '$key' in '$language' (ignored)")
                } else if (value !is String) {
                    issues.add("Line $line: '$key' in '$language' must be text in quotes")
                } else {
                    val problem = placeholderProblem(reference, value)
                    if (problem.isNotEmpty()) issues.add("Line $line: '$key' in '$language': $problem") else valid[key] = value
                }
            }
            accepted[language] = valid
        }
        return LanguageCheck(accepted, issues)
    }

    /** Loads the languages the user added earlier (the stored file only holds valid strings). */
    fun loadUserFile(text: String?): List<String> {
        if (text.isNullOrBlank()) {
            userLanguages = emptyMap()
        } else {
            val check = check(text)
            userLanguages = check.languages
            rebuild()
            return check.issues
        }
        rebuild()
        return emptyList()
    }

    /**
     * Adds the languages of a checked file. Strings that equal the bundled text are not stored, so
     * improvements shipped with an app update still reach everyone. Returns the names that changed.
     */
    fun addLanguages(check: LanguageCheck): List<String> {
        val merged = LinkedHashMap(userLanguages)
        val changed = ArrayList<String>()
        for ((name, strings) in check.languages) {
            val bundled = defaults + bundledStrings(name)
            val differing = strings.filter { (key, value) -> bundled[key] != value }
            val isBundled = name == DEFAULT_LANGUAGE || name in bundledDesktop || name in bundledAndroid
            if (differing.isEmpty() && isBundled) {
                if (merged.remove(name) != null) changed.add(name)
            } else if (!isBundled && strings.isEmpty()) {
                continue
            } else {
                merged[name] = differing
                changed.add(name)
            }
        }
        userLanguages = merged
        rebuild()
        return changed
    }

    /** The user-added part as JSON text for the private language file; null if there is nothing to store. */
    fun userFileText(): String? =
        if (userLanguages.isEmpty()) null else Json.stringify(userLanguages, 2)

    /** All languages with all keys, as a file the user can translate or edit and import again. */
    fun exportText(): String {
        val ordered = LinkedHashMap<String, Any?>()
        for (name in languages.keys) {
            val block = LinkedHashMap<String, Any?>()
            val strings = languages.getValue(name)
            for (key in defaults.keys) block[key] = strings[key] ?: defaults[key]
            ordered[name] = block
        }
        return Json.stringify(ordered, 2)
    }

    fun translate(key: String, values: Map<String, Any?> = emptyMap()): String {
        val text = strings[key] ?: defaults[key] ?: key
        if (values.isEmpty()) return text
        return try {
            formatText(text, values)
        } catch (error: PlaceholderFormatException) {
            try {
                formatText(defaults[key] ?: key, values)
            } catch (second: PlaceholderFormatException) {
                key
            }
        }
    }

    /** The first language of the system's language list that the app has; null if none matches. */
    fun matchSystem(locales: List<Locale>): String? {
        val names = names()
        for (locale in locales) {
            val candidates = setOf(
                locale.getDisplayLanguage(locale).lowercase(),
                locale.getDisplayLanguage(Locale.ENGLISH).lowercase(),
            ).filter { it.isNotEmpty() }
            for (name in names) {
                val lower = name.lowercase()
                if (candidates.any { lower == it || lower.startsWith("$it ") }) return name
            }
        }
        return null
    }
}
