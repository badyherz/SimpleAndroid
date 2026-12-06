package com.simpleandroid.travellogcompanion.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.simpleandroid.travellogcompanion.data.Countries
import com.simpleandroid.travellogcompanion.data.Entry
import com.simpleandroid.travellogcompanion.data.QUOTE_MAX_LENGTH
import com.simpleandroid.travellogcompanion.data.RATING_KEYS
import com.simpleandroid.travellogcompanion.data.SHORT_REVIEW_MAX_LENGTH
import com.simpleandroid.travellogcompanion.data.normalizeCountryCode
import java.io.File

/** A picture of the form: a file (a saved picture or a copy of a picked one) and what makes it unique. */
class FormImage(val file: File, val key: String)

/** All fields of the "New Entry" and "Edit Entry" form, kept in the view model while the form is open. */
class FormState(val entryId: String?, existing: Entry?, prefillCity: String, existingFiles: List<File>) {
    val oldImages: List<String> = existing?.images ?: emptyList()

    var city by mutableStateOf(existing?.city ?: prefillCity)
    var countryCode by mutableStateOf(existing?.country ?: "")
    var countryName by mutableStateOf(Countries.nameOf(existing?.country ?: ""))
    var population by mutableStateOf(if (existing != null && existing.population != 0L) existing.population.toString() else "")
    var category by mutableStateOf(existing?.category ?: "")
    var lastVisited by mutableStateOf(existing?.lastVisited ?: "")
    var review by mutableStateOf(existing?.review ?: "")
    var shortReview by mutableStateOf(existing?.shortReview ?: "")
    var quote by mutableStateOf(existing?.quote ?: "")
    val ratings = mutableStateMapOf<String, Int>().also { map ->
        for (key in RATING_KEYS) map[key] = existing?.ratings?.get(key) ?: 0
    }
    val images = mutableStateListOf<FormImage>().also { list ->
        existingFiles.forEach { list.add(FormImage(it, it.path)) }
    }

    /** Country names that match what is typed in the name field. */
    var suggestions by mutableStateOf<List<Pair<String, String>>>(emptyList())

    val isNew: Boolean get() = entryId == null

    private var baseline: List<Any?> = snapshot()

    private fun snapshot(): List<Any?> = listOf(
        city.trim(), countryCode, countryName.trim(), population.trim(), category, lastVisited.trim(),
        RATING_KEYS.map { ratings[it] ?: 0 }, review.trim(), shortReview.trim(), quote.trim(),
        images.map { it.key },
    )

    /** True if something was changed since the form was opened (leaving would lose it). */
    fun isDirty(): Boolean = snapshot() != baseline

    // --- Country: the name field fills the code field and the other way round ---
    fun changeCountryName(text: String) {
        countryName = text
        countryCode = Countries.resolveName(text) ?: ""
        var results = if (text.trim().length >= 2) Countries.search(text) else emptyList()
        if (results.size == 1 &&
            Countries.normalizeSearchText(results[0].second) == Countries.normalizeSearchText(text)
        ) results = emptyList()
        suggestions = results
    }

    fun changeCountryCode(text: String) {
        val cleaned = normalizeCountryCode(text).take(2)
        countryCode = cleaned
        countryName = Countries.nameOf(cleaned)
        suggestions = emptyList()
    }

    fun pickSuggestion(code: String, name: String) {
        countryCode = code
        countryName = name
        suggestions = emptyList()
    }

    fun changeShortReview(text: String) {
        shortReview = text.replace("\r\n", " ").replace('\n', ' ').replace('\r', ' ').take(SHORT_REVIEW_MAX_LENGTH)
    }

    fun changeQuote(text: String) {
        quote = text.replace("\r\n", " ").replace('\n', ' ').replace('\r', ' ').take(QUOTE_MAX_LENGTH)
    }

    /** Ticking the chosen verdict again clears the choice. */
    fun toggleVerdict(verdict: String) {
        category = if (category == verdict) "" else verdict
    }

    fun moveImage(index: Int, delta: Int) {
        val target = index + delta
        if (index in images.indices && target in images.indices) {
            val moved = images.removeAt(index)
            images.add(target, moved)
        }
    }

    fun averageRating(): Double {
        val values = RATING_KEYS.map { ratings[it] ?: 0 }
        return values.sum().toDouble() / values.size
    }
}
