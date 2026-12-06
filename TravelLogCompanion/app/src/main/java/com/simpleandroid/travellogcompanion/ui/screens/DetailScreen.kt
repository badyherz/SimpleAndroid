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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.simpleandroid.travellogcompanion.data.MAX_RATING
import com.simpleandroid.travellogcompanion.data.RATING_KEYS
import com.simpleandroid.travellogcompanion.data.existingImageFiles
import com.simpleandroid.travellogcompanion.data.formatAverage
import com.simpleandroid.travellogcompanion.data.formatPopulation
import com.simpleandroid.travellogcompanion.ui.AppViewModel
import com.simpleandroid.travellogcompanion.ui.LocalTr
import com.simpleandroid.travellogcompanion.ui.components.ButtonLabel
import com.simpleandroid.travellogcompanion.ui.components.FlagImage
import com.simpleandroid.travellogcompanion.ui.components.GalleryDialog
import com.simpleandroid.travellogcompanion.ui.components.GalleryPager
import com.simpleandroid.travellogcompanion.ui.components.HintText
import com.simpleandroid.travellogcompanion.ui.components.MutedText
import com.simpleandroid.travellogcompanion.ui.components.SectionBox
import com.simpleandroid.travellogcompanion.ui.components.StarRating
import com.simpleandroid.travellogcompanion.ui.components.VerdictBadge
import com.simpleandroid.travellogcompanion.ui.theme.AppTheme

@Composable
fun DetailScreen(vm: AppViewModel, entryId: String) {
    val t = LocalTr.current
    val revision = vm.revision
    val entry = vm.store.getEntry(entryId) ?: return
    val files = remember(revision, entry) { existingImageFiles(entry, vm.files.imagesDir) }
    var viewerIndex by remember { mutableStateOf<Int?>(null) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // --- Buttons ---
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { vm.openEdit(entry.id) }, modifier = Modifier.weight(1f)) { ButtonLabel(t("detail.edit")) }
            OutlinedButton(
                onClick = { vm.deleteEntry(entry.id) },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = AppTheme.colors.danger),
            ) { ButtonLabel(t("detail.delete")) }
        }

        // --- Title ---
        SectionBox(title = null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FlagImage(vm, entry.country, 30.dp)
                Spacer(Modifier.width(10.dp))
                Text(
                    entry.city,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.width(8.dp))
                VerdictBadge(entry.category)
            }
            Spacer(Modifier.height(6.dp))
            MutedText(t("detail.population", "value" to formatPopulation(entry.population, t("common.unknown"))))
            MutedText(t("detail.average", "value" to formatAverage(entry.averageRating()), "max" to MAX_RATING))
            MutedText(t("detail.last_visited", "value" to entry.lastVisited.ifEmpty { "\u2014" }))
            MutedText(t("detail.added", "value" to entry.created.take(10)))
        }

        // --- Gallery ---
        SectionBox(title = t("detail.gallery")) {
            GalleryPager(files, onOpen = { viewerIndex = it })
            if (files.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                HintText(t("app.hint_enlarge"))
            }
        }

        // --- Ratings ---
        SectionBox(title = t("section.ratings")) {
            for (key in RATING_KEYS) {
                val value = entry.ratings[key] ?: 0
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(ratingLabel(t, key), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Text("$value/$MAX_RATING", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                }
                StarRating(value)
                Spacer(Modifier.height(4.dp))
            }
        }

        // --- Review ---
        SectionBox(title = t("detail.review")) {
            if (entry.review.isEmpty()) {
                MutedText(t("detail.no_review"))
            } else {
                Text(entry.review, style = MaterialTheme.typography.bodyMedium)
            }
        }

        // --- Quote ---
        if (entry.quote.isNotEmpty()) {
            SectionBox(title = t("section.quote")) {
                Text(entry.quote, style = MaterialTheme.typography.bodyMedium, fontStyle = FontStyle.Italic)
            }
        }
        Spacer(Modifier.height(8.dp))
    }

    viewerIndex?.let { index ->
        GalleryDialog(files, index, onSave = vm::saveGalleryImage, onClose = { viewerIndex = null })
    }
}
