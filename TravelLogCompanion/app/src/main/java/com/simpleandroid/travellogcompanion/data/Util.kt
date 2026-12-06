package com.simpleandroid.travellogcompanion.data

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.text.Normalizer
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

// --- Limits (same values as the desktop program) ---
const val MAX_IMAGES = 5
const val MAX_RATING = 10
const val SHORT_REVIEW_MAX_LENGTH = 120
const val QUOTE_MAX_LENGTH = 200
const val DATA_VERSION = 1
const val ARCHIVE_DATA_NAME = "travel_log_data.json"

const val FLAG_RATIO = 3.0 / 2.0 // aspect ratio (width : height) of country flags
const val FLAG_RATIO_TOLERANCE = 0.03
const val FLAG_STORE_WIDTH = 120
const val FLAG_STORE_HEIGHT = 80
val FLAG_EXTENSIONS = listOf(".png", ".jpg", ".jpeg", ".webp")
val IMAGE_EXTENSIONS = listOf(".png", ".jpg", ".jpeg", ".gif", ".bmp", ".webp")

// --- Verdicts and rating categories ---
val VERDICTS = listOf("Good", "OK", "Bad")

val RATING_KEYS = listOf(
    "public_transport", "city_climate", "nature_proximity", "hiking_friendliness",
    "fun_factor", "hospitality", "art_culture",
)

val SORT_KEYS = listOf("date_added", "city_name", "country", "population", "average_rating", "last_visited") + RATING_KEYS
val NAME_SORT_KEYS = listOf("city_name", "country") // these default to ascending order
val WISHLIST_SORT_KEYS = listOf("newest", "oldest", "az", "za")

// --- Storage ---
/** All files of the app live in one private directory (no storage permissions needed). */
class AppFiles(val directory: File) {
    val dataFile = File(directory, ARCHIVE_DATA_NAME)
    val settingsFile = File(directory, "config.json")
    val languageFile = File(directory, "languages.json")
    val imagesDir = File(directory, "images")
    val flagsDir = File(directory, "flags")
    val backupDir = File(directory, "backups")

    /** Pictures picked in a form that are not saved yet. Emptied at every start. */
    val stagingDir = File(directory, "staging")

    init {
        for (folder in listOf(directory, imagesDir, flagsDir, backupDir, stagingDir)) folder.mkdirs()
    }

    fun clearStaging() {
        stagingDir.listFiles()?.forEach { it.delete() }
    }
}

fun timestamp(): String = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))

/** `datetime.now().isoformat(timespec="seconds")` */
fun nowIso(): String = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss"))

fun todayIso(): String = LocalDate.now().toString()

fun newId(): String = UUID.randomUUID().toString().replace("-", "").substring(0, 8)

/** Returns (data, warning). A damaged file is copied to the backup folder and the default is used. */
fun loadJson(file: File, default: Any?, files: AppFiles): Pair<Any?, String?> {
    if (!file.exists()) return default to null
    return try {
        Json.parse(file.readText(Charsets.UTF_8)) to null
    } catch (error: Exception) {
        if (error !is JsonParseException && error !is IOException) throw error
        val copyName = "${file.name}.corrupt-${timestamp()}"
        val note = try {
            file.copyTo(File(files.backupDir, copyName), overwrite = true)
            copyName
        } catch (copyError: IOException) {
            ""
        }
        default to "${file.name}\n${error.message ?: error.javaClass.simpleName}\n$note"
    }
}

/** Writes to a temporary file first so a crash cannot leave a half-written file behind. */
fun saveJson(file: File, data: Any?) {
    val temp = File(file.path + ".tmp")
    temp.writeText(Json.stringify(data, 2), Charsets.UTF_8)
    moveReplacing(temp, file)
}

fun moveReplacing(source: File, target: File) {
    try {
        Files.move(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    } catch (error: Exception) {
        Files.move(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }
}

fun removeFile(file: File) {
    try {
        file.delete()
    } catch (error: Exception) {
        // not being able to delete a file is not worth an error
    }
}

// --- Text helpers ---
/** The text after the last "/" or "\" (the desktop program runs on Windows, whose basename knows both). */
fun baseName(path: String): String = path.substringAfterLast('/').substringAfterLast('\\')

fun extensionOf(name: String): String {
    val base = baseName(name)
    val dot = base.lastIndexOf('.')
    return if (dot <= 0) "" else base.substring(dot).lowercase()
}

fun stemOf(name: String): String {
    val base = baseName(name)
    val dot = base.lastIndexOf('.')
    return if (dot <= 0) base else base.substring(0, dot)
}

fun slugify(text: String): String {
    val normalized = Normalizer.normalize(text, Normalizer.Form.NFKD).filter { it.code < 128 }
    val slug = normalized.replace(Regex("[^a-zA-Z0-9]+"), "-").trim('-').lowercase()
    return slug.ifEmpty { "place" }
}

private val POPULATION_NOISE = Regex("[\\s\\p{Z}.,'_\\u2019]")

/** Digits with the usual thousands separators removed; null if it is not a positive whole number. */
fun parsePopulation(text: String?): Long? {
    val cleaned = (text ?: "").replace(POPULATION_NOISE, "")
    if (cleaned.isEmpty() || !cleaned.all { it.isDigit() }) return null
    val value = cleaned.map { it.digitToInt() }.fold(0L) { total, digit ->
        if (total > (Long.MAX_VALUE - digit) / 10) return null
        total * 10 + digit
    }
    return if (value > 0) value else null
}

/** "1,460,000" (always a comma, like the desktop program), or the "unknown" text for 0. */
fun formatPopulation(value: Long, unknown: String): String =
    if (value != 0L) String.format(Locale.ROOT, "%,d", value) else unknown

fun normalizeCountryCode(text: String?): String =
    (text ?: "").filter { it in 'A'..'Z' || it in 'a'..'z' }.uppercase()

private val VISIT_FULL = Regex("^([0-9]{4})-(1[0-2]|0[1-9]|[1-9])-(3[01]|[12][0-9]|0[1-9]|[1-9]| [1-9])$")
private val VISIT_MONTH = Regex("^([0-9]{4})-(1[0-2]|0[1-9]|[1-9])$")
private val VISIT_YEAR = Regex("^([0-9]{4})$")

/** Returns a normalised date (YYYY-MM-DD, YYYY-MM or YYYY), "" if empty, or null if invalid. */
fun parseVisitDate(text: String?): String? {
    val value = (text ?: "").trim()
    if (value.isEmpty()) return ""
    VISIT_FULL.matchEntire(value)?.let { match ->
        val year = match.groupValues[1].toInt()
        val month = match.groupValues[2].toInt()
        val day = match.groupValues[3].trim().toInt()
        if (year >= 1) {
            try {
                return LocalDate.of(year, month, day).toString()
            } catch (error: Exception) {
                // an impossible day such as 2024-02-30: try the shorter patterns, which fail as well
            }
        }
    }
    VISIT_MONTH.matchEntire(value)?.let { match ->
        val year = match.groupValues[1].toInt()
        if (year >= 1) return String.format(Locale.ROOT, "%04d-%02d", year, match.groupValues[2].toInt())
    }
    VISIT_YEAR.matchEntire(value)?.let { match ->
        val year = match.groupValues[1].toInt()
        if (year >= 1) return String.format(Locale.ROOT, "%04d", year)
    }
    return null
}

// --- Python-like conversions, so loosely typed JSON behaves like it does in the desktop program ---
fun pyStr(value: Any?): String = when (value) {
    null -> "None"
    true -> "True"
    false -> "False"
    else -> value.toString()
}

/** Python's `str(value or "")`. */
fun pyStrOr(value: Any?): String = if (pyBool(value)) pyStr(value) else ""

fun pyBool(value: Any?): Boolean = when (value) {
    null -> false
    is Boolean -> value
    is Number -> value.toDouble() != 0.0
    is String -> value.isNotEmpty()
    is Collection<*> -> value.isNotEmpty()
    is Map<*, *> -> value.isNotEmpty()
    else -> true
}

private val PY_INT = Regex("^[+-]?[0-9]+(_[0-9]+)*$")

/** Python's `int(value)`; null where Python would raise a ValueError or TypeError. */
fun pyInt(value: Any?): Long? = when (value) {
    is Boolean -> if (value) 1L else 0L
    is Int -> value.toLong()
    is Long -> value
    is Double -> if (value.isNaN() || value.isInfinite()) null else value.toLong()
    is String -> {
        val text = value.trim()
        if (PY_INT.matches(text)) text.replace("_", "").toLongOrNull() else null
    }
    else -> null
}

/** A date as stored (YYYY-MM-DD), or null if it is not one. */
fun parseIsoDate(text: String): LocalDate? = try {
    LocalDate.parse(text)
} catch (error: Exception) {
    null
}
