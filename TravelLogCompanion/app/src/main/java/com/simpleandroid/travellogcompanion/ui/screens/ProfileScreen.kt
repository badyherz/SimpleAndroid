package com.simpleandroid.travellogcompanion.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.simpleandroid.travellogcompanion.data.Entry
import com.simpleandroid.travellogcompanion.data.MAX_RATING
import com.simpleandroid.travellogcompanion.data.RATING_KEYS
import com.simpleandroid.travellogcompanion.data.VERDICTS
import com.simpleandroid.travellogcompanion.data.computeStatistics
import com.simpleandroid.travellogcompanion.data.formatAverage
import com.simpleandroid.travellogcompanion.data.formatPopulation
import com.simpleandroid.travellogcompanion.data.topPlaces
import com.simpleandroid.travellogcompanion.ui.AppViewModel
import com.simpleandroid.travellogcompanion.ui.LocalTr
import com.simpleandroid.travellogcompanion.ui.components.AppCard
import com.simpleandroid.travellogcompanion.ui.components.FlagImage
import com.simpleandroid.travellogcompanion.ui.components.MutedText
import com.simpleandroid.travellogcompanion.ui.components.SectionBox
import com.simpleandroid.travellogcompanion.ui.components.VerdictBadge
import com.simpleandroid.travellogcompanion.ui.components.verdictColor
import com.simpleandroid.travellogcompanion.ui.components.verdictLabel
import com.simpleandroid.travellogcompanion.ui.theme.AppTheme

@Composable
fun ProfileScreen(vm: AppViewModel) {
    val t = LocalTr.current
    val revision = vm.revision
    val entries = vm.store.entries
    val stats = remember(revision) { computeStatistics(entries.toList()) }
    val top = remember(revision) { topPlaces(entries.toList()) }
    val ranked = vm.store.rankings.values.sumOf { it.size }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(vm.profileScroll)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // --- Shortcuts ---
        NavigationRow(t("profile.wishlist_button", "count" to vm.store.wishlist.size), vm::openWishlist)
        NavigationRow(t("profile.ranking_button", "count" to ranked), vm::openRanking)

        // --- Backup reminder ---
        if (vm.backup.hasData && !vm.backup.enabled) {
            AppCard(Modifier.fillMaxWidth(), container = MaterialTheme.colorScheme.secondaryContainer) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(t("app.protect_title"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(t("app.protect_card_text"), style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(onClick = vm::chooseBackupFolder) { Text(t("app.protect_choose")) }
                }
            }
        }

        // --- Statistics ---
        SectionBox(title = t("stats.title")) {
            StatPanel(t("stats.visited")) {
                StatRow(t("stats.cities"), stats.cityCount.toString())
                StatRow(t("stats.countries"), stats.countryCount.toString())
            }
            StatPanel(t("stats.population")) {
                val largest = stats.largest
                val smallest = stats.smallest
                if (largest != null && smallest != null) {
                    val unknown = t("common.unknown")
                    StatRow(t("stats.most"), "${largest.city} (${largest.country}) \u00B7 ${formatPopulation(largest.population, unknown)}")
                    StatRow(t("stats.fewest"), "${smallest.city} (${smallest.country}) \u00B7 ${formatPopulation(smallest.population, unknown)}")
                } else {
                    StatRow(t("stats.no_data"), "\u2014")
                }
            }
            StatPanel(t("stats.verdicts")) {
                for (verdict in VERDICTS) {
                    val count = stats.verdictCounts.getValue(verdict)
                    val percent = if (stats.cityCount > 0) " (${stats.verdictPercents.getValue(verdict)}%)" else ""
                    StatRow(verdictLabel(t, verdict), "$count$percent", verdictColor(verdict))
                }
            }
            StatPanel(t("stats.per_country")) {
                if (stats.perCountry.isEmpty()) {
                    StatRow(t("stats.no_data"), "\u2014")
                } else {
                    for (item in stats.perCountry) {
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            FlagImage(vm, item.code, 16.dp, showCode = true)
                            Spacer(Modifier.weight(1f))
                            Text(
                                t(if (item.count == 1) "stats.city_one" else "stats.city_other", "count" to item.count),
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
            StatPanel(t("stats.best_per_category"), last = true) {
                for (key in RATING_KEYS) {
                    val best = stats.bestPerCategory[key]
                    val value = if (best != null) "${best.city} (${best.country}) \u00B7 ${best.ratings.getValue(key)}/$MAX_RATING" else "\u2014"
                    StatRow(ratingLabel(t, key), value)
                }
            }
        }

        // --- Top places ---
        TopPlacesBox(vm, t("profile.top_best"), top.first, AppTheme.colors.go)
        TopPlacesBox(vm, t("profile.top_worst"), top.second, AppTheme.colors.danger)
    }
}

@Composable
private fun NavigationRow(text: String, onClick: () -> Unit) {
    AppCard(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text("\u203A", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun StatPanel(title: String, last: Boolean = false, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        HorizontalDivider(Modifier.padding(top = 2.dp, bottom = 6.dp), color = MaterialTheme.colorScheme.outlineVariant)
        content()
        if (!last) Spacer(Modifier.height(14.dp))
    }
}

@Composable
private fun StatRow(label: String, value: String, valueColor: Color = Color.Unspecified) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.Top) {
        MutedText(label, Modifier.weight(1f))
        Spacer(Modifier.width(10.dp))
        Text(
            value,
            modifier = Modifier.weight(1.4f),
            textAlign = TextAlign.End,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = valueColor,
        )
    }
}

@Composable
private fun TopPlacesBox(vm: AppViewModel, title: String, entries: List<Entry>, accent: Color) {
    val t = LocalTr.current
    SectionBox(title = title) {
        if (entries.isEmpty()) {
            MutedText(t("profile.top_empty"))
            return@SectionBox
        }
        entries.forEachIndexed { index, entry ->
            AppCard(
                Modifier.fillMaxWidth().padding(vertical = 3.dp),
                onClick = { vm.openDetail(entry.id) },
                container = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("#${index + 1}", fontWeight = FontWeight.Bold, color = accent, style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.width(10.dp))
                    FlagImage(vm, entry.country, 18.dp)
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(entry.city, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "${formatAverage(entry.averageRating())} / $MAX_RATING",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    VerdictBadge(entry.category)
                }
            }
        }
    }
}
