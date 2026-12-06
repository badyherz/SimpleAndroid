package com.simpleandroid.travellogcompanion.data

import java.io.File
import kotlin.math.roundToInt

/** The search, filter and sort settings of the overview page. "All" means no restriction. */
data class OverviewQuery(
    val search: String = "",
    val verdict: String = "All",
    val country: String = "All",
    val populationMin: String = "",
    val populationMax: String = "",
    val hasImages: Boolean = false,
    val minRatings: Map<String, Int> = RATING_KEYS.associateWith { 0 },
    val sortKey: String = "date_added",
    val descending: Boolean = true,
) {
    /** Number of active filters, shown on the filter button (search and sort do not count). */
    fun activeFilterCount(): Int {
        var count = 0
        if (verdict != "All") count++
        if (country != "All") count++
        if (parsePopulation(populationMin) != null) count++
        if (parsePopulation(populationMax) != null) count++
        if (hasImages) count++
        count += minRatings.values.count { it > 0 }
        return count
    }

    /** The same query with all filters cleared (search and sort stay). */
    fun withoutFilters() = copy(
        verdict = "All", country = "All", populationMin = "", populationMax = "", hasImages = false,
        minRatings = RATING_KEYS.associateWith { 0 },
    )
}

/** Everything the search looks in, lower case. [unknownText] is what "no population" is shown as. */
fun searchText(entry: Entry, unknownText: String): String {
    val parts = listOf(
        entry.city, entry.country, entry.category, entry.review, entry.shortReview, entry.quote,
        entry.population.toString(), formatPopulation(entry.population, unknownText), entry.created.take(10),
        entry.lastVisited,
    )
    return parts.joinToString(" ").lowercase()
}

private fun sortKeyComparator(sortKey: String): Comparator<Entry> = when (sortKey) {
    "city_name" -> compareBy { it.city.lowercase() }
    "country" -> compareBy<Entry> { it.country }.thenBy { it.city.lowercase() }
    "population" -> compareBy { it.population }
    "average_rating" -> compareBy { it.averageRating() }
    "last_visited" -> compareBy { it.lastVisited }
    in RATING_KEYS -> compareBy { it.ratings.getValue(sortKey) }
    else -> compareBy { it.created }
}

/** Filters and sorts like the desktop overview page. */
fun filterEntries(entries: List<Entry>, query: OverviewQuery, imagesDir: File, unknownText: String): List<Entry> {
    val tokens = query.search.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    val populationMin = parsePopulation(query.populationMin)
    val populationMax = parsePopulation(query.populationMax)

    val result = ArrayList<Entry>()
    for (entry in entries) {
        if (query.verdict != "All" && entry.category != query.verdict) continue
        if (query.country != "All" && entry.country != query.country) continue
        if (populationMin != null && entry.population < populationMin) continue
        if (populationMax != null && entry.population > populationMax) continue
        if (query.hasImages && existingImageFiles(entry, imagesDir).isEmpty()) continue
        if (query.minRatings.any { (key, minimum) -> (entry.ratings[key] ?: 0) < minimum }) continue
        if (tokens.isNotEmpty()) {
            val haystack = searchText(entry, unknownText)
            if (!tokens.all { it in haystack }) continue
        }
        result.add(entry)
    }

    val comparator = sortKeyComparator(query.sortKey).let { if (query.descending) it.reversed() else it }
    // Newest first as the base order, so ties always show the most recent entry first
    val base = result.sortedWith(compareBy<Entry> { it.created }.reversed())
    if (query.sortKey == "last_visited") {
        // Entries without a visit date always come last, whatever the direction
        val dated = base.filter { it.lastVisited.isNotEmpty() }.sortedWith(comparator)
        val undated = base.filter { it.lastVisited.isEmpty() }
        return dated + undated
    }
    return base.sortedWith(comparator)
}

/** The sort direction a sort key starts with: names A to Z, everything else highest or newest first. */
fun defaultDescending(sortKey: String): Boolean = sortKey !in NAME_SORT_KEYS

// --- Profile statistics ---
class PlaceStat(val entry: Entry, val value: String)

class CountryCount(val code: String, val count: Int)

class Statistics(
    val cityCount: Int,
    val countryCount: Int,
    val largest: Entry?,
    val smallest: Entry?,
    val verdictCounts: Map<String, Int>,
    val verdictPercents: Map<String, Int>,
    val perCountry: List<CountryCount>,
    val bestPerCategory: Map<String, Entry?>,
)

fun computeStatistics(entries: List<Entry>): Statistics {
    val countryCounts = LinkedHashMap<String, Int>()
    for (entry in entries) countryCounts[entry.country] = (countryCounts[entry.country] ?: 0) + 1

    val withPopulation = entries.filter { it.population != 0L }
    var largest: Entry? = null
    var smallest: Entry? = null
    for (entry in withPopulation) {
        if (largest == null || entry.population > largest.population) largest = entry
        if (smallest == null || entry.population < smallest.population) smallest = entry
    }

    val counts = VERDICTS.associateWith { verdict -> entries.count { it.category == verdict } }
    // Python's round() rounds half to even, like kotlin.math.round
    val percents = VERDICTS.associateWith { verdict ->
        if (entries.isEmpty()) 0 else kotlin.math.round(100.0 * counts.getValue(verdict) / entries.size).toInt()
    }

    val perCountry = countryCounts.entries
        .sortedWith(compareBy<Map.Entry<String, Int>>({ -it.value }, { it.key }))
        .map { CountryCount(it.key, it.value) }

    val best = RATING_KEYS.associateWith { key ->
        var top: Entry? = null
        for (entry in entries) {
            if (top == null) {
                top = entry
                continue
            }
            val better = entry.ratings.getValue(key) > top.ratings.getValue(key) ||
                (entry.ratings.getValue(key) == top.ratings.getValue(key) && entry.averageRating() > top.averageRating())
            if (better) top = entry
        }
        top
    }
    return Statistics(entries.size, countryCounts.size, largest, smallest, counts, percents, perCountry, best)
}

/** The three best places and the three worst of the rest, like the desktop profile page. */
fun topPlaces(entries: List<Entry>): Pair<List<Entry>, List<Entry>> {
    val ranked = entries.sortedByDescending { it.averageRating() }
    val best = ranked.take(3)
    val worst = ranked.drop(3).sortedBy { it.averageRating() }.take(3)
    return best to worst
}

/** Order of the wishlist in the chosen sort mode; the stored list is oldest first. */
fun sortWishlist(names: List<String>, mode: String): List<String> = when (mode) {
    "newest" -> names.reversed()
    "az" -> names.sortedBy { it.lowercase() }
    "za" -> names.sortedByDescending { it.lowercase() }
    else -> names.toList() // "oldest"
}
