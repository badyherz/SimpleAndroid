package com.simpleandroid.travellogcompanion.data

import java.io.File

/** One rated place. The field order is the order of the saved JSON, like the desktop program writes it. */
data class Entry(
    val id: String,
    val city: String,
    val country: String,
    val ratings: Map<String, Int>,
    val population: Long,
    val review: String,
    val images: List<String>,
    val category: String,
    val lastVisited: String,
    val shortReview: String,
    val quote: String,
    val created: String,
    val modified: String,
) {
    fun toJson(): Map<String, Any?> = linkedMapOf(
        "id" to id,
        "city" to city,
        "country" to country,
        "ratings" to RATING_KEYS.associateWith { ratings[it] ?: 0 },
        "population" to population,
        "review" to review,
        "images" to images,
        "category" to category,
        "last_visited" to lastVisited,
        "short_review" to shortReview,
        "quote" to quote,
        "created" to created,
        "modified" to modified,
    )

    fun averageRating(): Double {
        val values = ratings.values
        return if (values.isEmpty()) 0.0 else values.sum().toDouble() / values.size
    }
}

fun clampRating(value: Any?): Int {
    val number = pyInt(value) ?: return 0
    return number.coerceIn(0, MAX_RATING.toLong()).toInt()
}

/** `f"{value:.1f}"` for an average (an average of 7 whole numbers never ends exactly on a tie). */
fun formatAverage(value: Double): String = String.format(java.util.Locale.ROOT, "%.1f", value)

fun existingImageFiles(entry: Entry, imagesDir: File): List<File> =
    entry.images.map { File(imagesDir, it) }.filter { it.isFile }

fun cleanWishlist(items: Any?): List<String> {
    val cleaned = ArrayList<String>()
    val seen = HashSet<String>()
    if (items is List<*>) {
        for (item in items) {
            val name = pyStr(item).trim()
            if (name.isNotEmpty() && seen.add(name.lowercase())) cleaned.add(name)
        }
    }
    return cleaned
}

/** Builds an [Entry] from loosely typed JSON; null if it is not usable. Same rules as the desktop program. */
fun normalizeEntry(raw: Any?): Entry? {
    if (raw !is Map<*, *>) return null
    val city = (if (raw.containsKey("city")) pyStr(raw["city"]) else "").trim()
    if (city.isEmpty()) return null

    val ratingsRaw = raw["ratings"] as? Map<*, *> ?: emptyMap<Any?, Any?>()
    val category = (raw["category"] as? String)?.takeIf { it in VERDICTS } ?: "OK"
    val imagesRaw = raw["images"] as? List<*> ?: emptyList<Any?>()
    val images = imagesRaw.filterIsInstance<String>().filter { it.isNotBlank() }.map { baseName(it) }
    val population = if (pyBool(raw["population"])) (pyInt(raw["population"]) ?: 0L).coerceAtLeast(0L) else 0L

    val created = if (pyBool(raw["created"])) pyStr(raw["created"]) else nowIso()
    val lastVisited = parseVisitDate(pyStrOr(raw["last_visited"])) ?: ""
    return Entry(
        id = if (pyBool(raw["id"])) pyStr(raw["id"]) else newId(),
        city = city,
        country = normalizeCountryCode(if (raw.containsKey("country")) pyStr(raw["country"]) else ""),
        ratings = RATING_KEYS.associateWith { clampRating(ratingsRaw[it]) },
        population = population,
        review = (if (raw.containsKey("review")) pyStr(raw["review"]) else "").trim(),
        images = images.take(MAX_IMAGES),
        category = category,
        lastVisited = lastVisited,
        shortReview = (if (raw.containsKey("short_review")) pyStr(raw["short_review"]) else "").trim().take(SHORT_REVIEW_MAX_LENGTH),
        quote = (if (raw.containsKey("quote")) pyStr(raw["quote"]) else "").trim().take(QUOTE_MAX_LENGTH),
        created = created,
        modified = if (pyBool(raw["modified"])) pyStr(raw["modified"]) else created,
    )
}
