@file:OptIn(ExperimentalMaterial3Api::class)

package com.simpleandroid.travellogcompanion.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.simpleandroid.travellogcompanion.data.Countries
import com.simpleandroid.travellogcompanion.data.MAX_IMAGES
import com.simpleandroid.travellogcompanion.data.MAX_RATING
import com.simpleandroid.travellogcompanion.data.QUOTE_MAX_LENGTH
import com.simpleandroid.travellogcompanion.data.RATING_KEYS
import com.simpleandroid.travellogcompanion.data.SHORT_REVIEW_MAX_LENGTH
import com.simpleandroid.travellogcompanion.data.VERDICTS
import com.simpleandroid.travellogcompanion.data.formatAverage
import com.simpleandroid.travellogcompanion.images.PhotoImage
import com.simpleandroid.travellogcompanion.ui.AppViewModel
import com.simpleandroid.travellogcompanion.ui.FormState
import com.simpleandroid.travellogcompanion.ui.LocalTr
import com.simpleandroid.travellogcompanion.ui.components.ButtonLabel
import com.simpleandroid.travellogcompanion.ui.components.FlagImage
import com.simpleandroid.travellogcompanion.ui.components.HelpIcon
import com.simpleandroid.travellogcompanion.ui.components.SectionBox
import com.simpleandroid.travellogcompanion.ui.components.StarRating
import com.simpleandroid.travellogcompanion.ui.components.verdictColor
import com.simpleandroid.travellogcompanion.ui.components.verdictLabel
import com.simpleandroid.travellogcompanion.ui.theme.AppTheme

@Composable
fun FormScreen(vm: AppViewModel, form: FormState) {
    val t = LocalTr.current
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PlaceBox(vm, form)
            RatingsBox(form)
            VerdictBox(form)
            LastVisitedBox(vm, form)
            ImagesBox(vm, form)
            ReviewsBox(form)
            Spacer(Modifier.height(4.dp))
        }
        Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { vm.saveForm(form) },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = AppTheme.colors.go, contentColor = MaterialTheme.colorScheme.surface),
                ) { ButtonLabel(if (form.isNew) t("form.save_entry") else t("form.save_changes")) }
                OutlinedButton(
                    onClick = { if (form.isNew) vm.clearNewForm() else vm.cancelEdit() },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = AppTheme.colors.danger),
                ) { ButtonLabel(if (form.isNew) t("form.clear") else t("common.cancel")) }
            }
        }
    }
}

/** A field label with the "required" mark and the help icon next to it. */
@Composable
private fun FieldLabel(text: String, required: Boolean = false, help: String? = null) {
    val t = LocalTr.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        if (required) {
            Spacer(Modifier.width(8.dp))
            Text(t("common.required"), style = MaterialTheme.typography.labelSmall, color = AppTheme.colors.danger)
        }
        if (help != null) HelpIcon(help)
    }
}

@Composable
private fun PlaceBox(vm: AppViewModel, form: FormState) {
    val t = LocalTr.current
    SectionBox(title = t("form.place")) {
        FieldLabel(t("form.city"), required = true)
        OutlinedTextField(
            value = form.city,
            onValueChange = { form.city = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
        )
        Spacer(Modifier.height(10.dp))

        FieldLabel(t("form.country"), help = t("help.country"))
        OutlinedTextField(
            value = form.countryName,
            onValueChange = form::changeCountryName,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
        )
        if (form.suggestions.isNotEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Column {
                    for ((code, name) in form.suggestions) {
                        Text(
                            "$name  ($code)",
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { form.pickSuggestion(code, name) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))

        FieldLabel(t("form.country_code"), required = true, help = t("help.country_code"))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = form.countryCode,
                onValueChange = form::changeCountryCode,
                modifier = Modifier.width(96.dp),
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                shape = MaterialTheme.shapes.medium,
            )
            Spacer(Modifier.width(12.dp))
            val code = form.countryCode
            if (Countries.isValid(code)) {
                if (vm.store.flagFile(code) != null) {
                    FlagImage(vm, code, 22.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text("\u2713 " + Countries.nameOf(code), color = AppTheme.colors.go, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            } else if (code.length == 2) {
                Text("\u2717 " + t("form.unknown_code"), color = AppTheme.colors.danger, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(10.dp))

        FieldLabel(t("form.population"), required = true, help = t("help.population"))
        OutlinedTextField(
            value = form.population,
            onValueChange = { form.population = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            shape = MaterialTheme.shapes.medium,
        )
    }
}

@Composable
private fun RatingsBox(form: FormState) {
    val t = LocalTr.current
    SectionBox(title = t("section.ratings"), helpText = t("help.ratings", "max" to MAX_RATING)) {
        for (key in RATING_KEYS) {
            val value = form.ratings[key] ?: 0
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(ratingLabel(t, key), style = MaterialTheme.typography.bodyMedium)
                HelpIcon(t("rating_help.$key"))
                Spacer(Modifier.weight(1f))
                Text("$value/$MAX_RATING", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            }
            StarRating(value, onChange = { form.ratings[key] = it })
            Spacer(Modifier.height(4.dp))
        }
        Text(
            t("form.average", "value" to formatAverage(form.averageRating()), "max" to MAX_RATING),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = AppTheme.colors.hint,
        )
    }
}

@Composable
private fun VerdictBox(form: FormState) {
    val t = LocalTr.current
    SectionBox(title = t("form.verdict"), required = true) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (verdict in VERDICTS) {
                val color = verdictColor(verdict)
                FilterChip(
                    selected = form.category == verdict,
                    onClick = { form.toggleVerdict(verdict) },
                    label = { Text(verdictLabel(t, verdict), fontWeight = FontWeight.Bold) },
                    colors = FilterChipDefaults.filterChipColors(
                        labelColor = color,
                        selectedLabelColor = color,
                        selectedContainerColor = color.copy(alpha = 0.2f),
                    ),
                )
            }
        }
    }
}

@Composable
private fun LastVisitedBox(vm: AppViewModel, form: FormState) {
    val t = LocalTr.current
    SectionBox(title = t("form.last_visited"), helpText = t("help.last_visited")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = form.lastVisited,
                onValueChange = { form.lastVisited = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                placeholder = { Text("YYYY-MM-DD") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = MaterialTheme.shapes.medium,
            )
            IconButton(onClick = { vm.askVisitDate(form) }) {
                Icon(Icons.Filled.DateRange, contentDescription = t("form.last_visited"))
            }
        }
        Spacer(Modifier.height(6.dp))
        OutlinedButton(onClick = { vm.setVisitToday(form) }) { Text(t("form.today")) }
    }
}

@Composable
private fun ImagesBox(vm: AppViewModel, form: FormState) {
    val t = LocalTr.current
    SectionBox(title = t("form.images"), helpText = t("help.images", "max" to MAX_IMAGES)) {
        if (form.images.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                form.images.forEachIndexed { index, image ->
                    // The key makes a picture keep its place in the composition when it is moved or removed
                    key(image.key) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier
                                .size(width = 96.dp, height = 72.dp)
                                .clip(MaterialTheme.shapes.small)
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                        ) {
                            PhotoImage(
                                file = image.file,
                                maxSide = 240,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                                placeholder = { Text("?") },
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { form.moveImage(index, -1) }, modifier = Modifier.size(width = 36.dp, height = 40.dp), contentPadding = PaddingValues(0.dp), enabled = index > 0) {
                                Text("\u25C0")
                            }
                            IconButton(onClick = { form.images.removeAt(index) }, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Filled.Clear, contentDescription = t("app.remove"), tint = AppTheme.colors.danger)
                            }
                            TextButton(onClick = { form.moveImage(index, 1) }, modifier = Modifier.size(width = 36.dp, height = 40.dp), contentPadding = PaddingValues(0.dp), enabled = index < form.images.size - 1) {
                                Text("\u25B6")
                            }
                        }
                    }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { vm.requestFormImages(form) }, enabled = form.images.size < MAX_IMAGES) {
                ButtonLabel(t("form.add_images"))
            }
            Spacer(Modifier.width(12.dp))
            Text("${form.images.size} / $MAX_IMAGES", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ReviewsBox(form: FormState) {
    val t = LocalTr.current
    SectionBox(title = t("form.reviews")) {
        FieldLabel(t("form.general_review"), help = t("help.general_review"))
        OutlinedTextField(
            value = form.review,
            onValueChange = { form.review = it },
            modifier = Modifier.fillMaxWidth(),
            minLines = 5,
            shape = MaterialTheme.shapes.medium,
        )
        Spacer(Modifier.height(10.dp))

        CountedLabel(t("form.short_review"), t("help.short_review", "max" to SHORT_REVIEW_MAX_LENGTH), form.shortReview.length, SHORT_REVIEW_MAX_LENGTH)
        OutlinedTextField(
            value = form.shortReview,
            onValueChange = form::changeShortReview,
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
            maxLines = 4,
            shape = MaterialTheme.shapes.medium,
        )
        Spacer(Modifier.height(10.dp))

        CountedLabel(t("section.quote"), t("help.quote", "max" to QUOTE_MAX_LENGTH), form.quote.length, QUOTE_MAX_LENGTH)
        OutlinedTextField(
            value = form.quote,
            onValueChange = form::changeQuote,
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
            maxLines = 4,
            textStyle = MaterialTheme.typography.bodyLarge.copy(fontStyle = FontStyle.Italic),
            shape = MaterialTheme.shapes.medium,
        )
    }
}

/** A label with help icon and the "12 / 120" counter on the right. */
@Composable
private fun CountedLabel(text: String, help: String, length: Int, max: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        FieldLabel(text, help = help)
        Spacer(Modifier.weight(1f))
        Text(
            "$length / $max",
            style = MaterialTheme.typography.labelSmall,
            color = if (length >= max) AppTheme.colors.danger else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
