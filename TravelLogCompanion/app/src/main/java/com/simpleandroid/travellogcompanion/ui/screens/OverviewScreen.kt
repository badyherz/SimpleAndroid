package com.simpleandroid.travellogcompanion.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.simpleandroid.travellogcompanion.data.Entry
import com.simpleandroid.travellogcompanion.data.MAX_RATING
import com.simpleandroid.travellogcompanion.data.RATING_KEYS
import com.simpleandroid.travellogcompanion.data.SORT_KEYS
import com.simpleandroid.travellogcompanion.data.VERDICTS
import com.simpleandroid.travellogcompanion.data.existingImageFiles
import com.simpleandroid.travellogcompanion.data.filterEntries
import com.simpleandroid.travellogcompanion.images.PhotoImage
import com.simpleandroid.travellogcompanion.ui.AppViewModel
import com.simpleandroid.travellogcompanion.ui.LocalTr
import com.simpleandroid.travellogcompanion.ui.Tr
import com.simpleandroid.travellogcompanion.ui.components.AppCard
import com.simpleandroid.travellogcompanion.ui.components.DropdownChip
import com.simpleandroid.travellogcompanion.ui.components.FlagImage
import com.simpleandroid.travellogcompanion.ui.components.HintText
import com.simpleandroid.travellogcompanion.ui.components.SearchField
import com.simpleandroid.travellogcompanion.ui.components.SectionBox
import com.simpleandroid.travellogcompanion.ui.components.Stepper
import com.simpleandroid.travellogcompanion.ui.components.VerdictBadge
import com.simpleandroid.travellogcompanion.ui.components.plainLabel
import com.simpleandroid.travellogcompanion.ui.components.verdictLabel

fun ratingLabel(t: Tr, key: String): String = t("rating.$key")

fun sortLabel(t: Tr, key: String): String = if (key in RATING_KEYS) ratingLabel(t, key) else t("sort.$key")

@Composable
fun OverviewScreen(vm: AppViewModel) {
    val t = LocalTr.current
    val query = vm.query
    val revision = vm.revision
    val unknown = t("common.unknown")
    val entries = remember(revision, query, unknown) {
        filterEntries(vm.store.entries, query, vm.files.imagesDir, unknown)
    }
    val total = vm.store.entries.size
    val countries = remember(revision) { vm.store.entries.map { it.country }.filter { it.isNotEmpty() }.toSortedSet().toList() }
    // A country filter for a country that no longer exists is dropped, like on the desktop
    LaunchedEffect(countries, query.country) {
        if (query.country != "All" && query.country !in countries) vm.updateQuery { it.copy(country = "All") }
    }

    val columns = vm.overviewColumns
    val rows = remember(entries, columns) { entries.chunked(columns) }

    // On wide screens (tablets, landscape) the cards keep a sensible width instead of stretching over the screen
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            state = vm.overviewListState,
            modifier = Modifier.fillMaxHeight().widthIn(max = (560 * columns).dp),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "header") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SearchField(query.search, { value -> vm.updateQuery { it.copy(search = value) } }, plainLabel(t("overview.search")))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val active = query.activeFilterCount()
                        val arrow = if (vm.filtersVisible) "\u25B2" else "\u25BC"
                        AssistChip(
                            onClick = { vm.filtersVisible = !vm.filtersVisible },
                            label = { Text(t("filter.toggle") + (if (active > 0) " ($active)" else "") + " " + arrow) },
                        )
                        DropdownChip(
                            label = plainLabel(t("common.sort_by")) + ":",
                            value = sortLabel(t, query.sortKey),
                            options = SORT_KEYS.map { it to sortLabel(t, it) },
                            onSelect = vm::setSort,
                        )
                        AssistChip(
                            onClick = vm::toggleDirection,
                            label = {
                                Text(
                                    if (query.descending) "\u25BC " + t("overview.descending") else "\u25B2 " + t("overview.ascending"),
                                )
                            },
                        )
                    }
                    if (vm.filtersVisible) FilterPanel(vm, countries)
                    HintText(t("overview.showing", "shown" to entries.size, "total" to total))
                }
            }

            if (entries.isEmpty()) {
                item(key = "empty") {
                    Text(
                        if (total == 0) t("overview.empty") else t("overview.no_matches"),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp, horizontal = 8.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(rows, key = { row -> row.first().id }) { row -> CardRow(vm, row, columns) }
            }
        }
    }
}

/** One row of cards. All cards of a row are as tall as the tallest one, so the rows look even. */
@Composable
private fun CardRow(vm: AppViewModel, row: List<Entry>, columns: Int) {
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Max),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        for (entry in row) EntryCard(vm, entry, columns, Modifier.weight(1f).fillMaxHeight())
        // An incomplete last row keeps the width of its cards
        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
    }
}

@Composable
private fun FilterPanel(vm: AppViewModel, countries: List<String>) {
    val t = LocalTr.current
    val query = vm.query
    SectionBox(title = null) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DropdownChip(
                label = plainLabel(t("filter.verdict")) + ":",
                value = if (query.verdict == "All") t("common.all") else verdictLabel(t, query.verdict),
                options = listOf("All" to t("common.all")) + VERDICTS.map { it to verdictLabel(t, it) },
                onSelect = { value -> vm.updateQuery { it.copy(verdict = value) } },
            )
            DropdownChip(
                label = plainLabel(t("filter.country")) + ":",
                value = if (query.country == "All") t("common.all") else query.country,
                options = listOf("All" to t("common.all")) + countries.map { it to it },
                onSelect = { value -> vm.updateQuery { it.copy(country = value) } },
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = query.populationMin,
                onValueChange = { value -> vm.updateQuery { it.copy(populationMin = value) } },
                modifier = Modifier.weight(1f),
                singleLine = true,
                label = { Text(plainLabel(t("filter.population"))) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = MaterialTheme.shapes.medium,
            )
            Text(plainLabel(t("filter.to")))
            OutlinedTextField(
                value = query.populationMax,
                onValueChange = { value -> vm.updateQuery { it.copy(populationMax = value) } },
                modifier = Modifier.weight(1f),
                singleLine = true,
                label = { Text(plainLabel(t("filter.population"))) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = MaterialTheme.shapes.medium,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = query.hasImages, onCheckedChange = { value -> vm.updateQuery { it.copy(hasImages = value) } })
            Text(t("filter.has_images"))
        }
        Text(plainLabel(t("filter.min_rating")), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        for (key in RATING_KEYS) {
            Stepper(
                label = ratingLabel(t, key),
                value = query.minRatings[key] ?: 0,
                max = MAX_RATING,
                onChange = { value -> vm.updateQuery { it.copy(minRatings = it.minRatings + (key to value)) } },
            )
        }
        Spacer(Modifier.height(4.dp))
        OutlinedButton(onClick = vm::resetFilters) { Text(t("filter.reset")) }
    }
}

@Composable
private fun EntryCard(vm: AppViewModel, entry: Entry, columns: Int, modifier: Modifier) {
    val t = LocalTr.current
    val revision = vm.revision
    val photo = remember(revision, entry) { existingImageFiles(entry, vm.files.imagesDir).firstOrNull() }
    // The more cards share a row, the smaller the picture can be decoded
    val photoSide = when (columns) {
        1 -> 700
        2 -> 450
        else -> 320
    }
    AppCard(modifier, onClick = { vm.openDetail(entry.id) }, container = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    entry.city,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(6.dp))
                FlagImage(vm, entry.country, 16.dp)
            }
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(234f / 150f)
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                PhotoImage(
                    file = photo,
                    maxSide = photoSide,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    placeholder = {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(t("card.no_photo"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    },
                )
            }
            Spacer(Modifier.height(6.dp))
            VerdictBadge(entry.category)
            Spacer(Modifier.height(6.dp))
            // The short review is always shown completely, however many cards share a row
            Text(
                entry.shortReview.ifEmpty { "\u2014" },
                style = if (columns >= 3) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
            )
        }
    }
}
