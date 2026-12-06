@file:OptIn(ExperimentalMaterial3Api::class)

package com.simpleandroid.travellogcompanion.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.simpleandroid.travellogcompanion.data.FLAG_RATIO
import com.simpleandroid.travellogcompanion.data.MAX_RATING
import com.simpleandroid.travellogcompanion.images.PhotoImage
import com.simpleandroid.travellogcompanion.ui.AppViewModel
import com.simpleandroid.travellogcompanion.ui.LocalTr
import com.simpleandroid.travellogcompanion.ui.Tr
import com.simpleandroid.travellogcompanion.ui.theme.AppTheme

// --- Boxes ---
/** A slightly rounded box with a thin border, optionally clickable. */
@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    container: Color = MaterialTheme.colorScheme.surface,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = MaterialTheme.shapes.medium
    val border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    if (onClick != null) {
        Surface(onClick = onClick, modifier = modifier, shape = shape, color = container, border = border) {
            Column(content = content)
        }
    } else {
        Surface(modifier = modifier, shape = shape, color = container, border = border) {
            Column(content = content)
        }
    }
}

/** A box with a bold title, like the group boxes of the desktop program. */
@Composable
fun SectionBox(
    title: String?,
    modifier: Modifier = Modifier,
    required: Boolean = false,
    helpText: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val t = LocalTr.current
    AppCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            if (title != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    if (required) {
                        Spacer(Modifier.width(8.dp))
                        Text(t("common.required"), style = MaterialTheme.typography.labelSmall, color = AppTheme.colors.danger)
                    }
                    if (helpText != null) {
                        Spacer(Modifier.width(2.dp))
                        HelpIcon(helpText)
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            content()
        }
    }
}

/** Replaces the "?" tooltips of the desktop program: tapping the icon shows the help text. */
@Composable
fun HelpIcon(text: String, modifier: Modifier = Modifier) {
    val t = LocalTr.current
    var open by remember { mutableStateOf(false) }
    IconButton(onClick = { open = true }, modifier = modifier.size(32.dp)) {
        Icon(Icons.Filled.Info, contentDescription = t("app.help"), tint = AppTheme.colors.hint, modifier = Modifier.size(18.dp))
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            text = { Text(text) },
            confirmButton = { TextButton(onClick = { open = false }) { Text(t("app.ok")) } },
        )
    }
}

// --- Text ---
/** The label of a button: always one line, so that buttons next to each other never grow taller. */
@Composable
fun ButtonLabel(text: String) {
    Text(text, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
}

/** A label of the desktop texts without its trailing colon ("Search:" becomes "Search"). */
fun plainLabel(text: String): String = text.trim().removeSuffix(":").trim()

@Composable
fun HintText(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier = modifier, style = MaterialTheme.typography.bodySmall, color = AppTheme.colors.hint)
}

@Composable
fun MutedText(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier = modifier, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

// --- Verdicts ---
@Composable
fun verdictColor(verdict: String): Color = when (verdict) {
    "Good" -> AppTheme.colors.go
    "OK" -> AppTheme.colors.warn
    "Bad" -> AppTheme.colors.danger
    else -> MaterialTheme.colorScheme.outline
}

fun verdictLabel(t: Tr, verdict: String): String = t("verdict." + verdict.lowercase())

/** The coloured "Good" / "OK" / "Bad" label. */
@Composable
fun VerdictBadge(verdict: String, modifier: Modifier = Modifier) {
    val t = LocalTr.current
    val color = verdictColor(verdict)
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.extraSmall,
        color = color.copy(alpha = 0.16f).compositeOver(MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, color.copy(alpha = 0.6f)),
    ) {
        Text(
            verdictLabel(t, verdict),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = color,
        )
    }
}

// --- Flags ---
/** The flag icon of a country code; the code itself as bold text if there is no icon for it. */
@Composable
fun FlagImage(vm: AppViewModel, code: String, height: Dp, modifier: Modifier = Modifier, showCode: Boolean = false) {
    val file = remember(vm.flagRevision, code) { vm.store.flagFile(code) }
    if (file == null) {
        Text(code.ifEmpty { "??" }, modifier = modifier, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        return
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        PhotoImage(
            file = file,
            maxSide = 240,
            modifier = Modifier.height(height).aspectRatio(FLAG_RATIO.toFloat()).clip(MaterialTheme.shapes.extraSmall),
            contentScale = ContentScale.Fit,
            placeholder = { Text(code, style = MaterialTheme.typography.labelSmall) },
        )
        if (showCode) {
            Spacer(Modifier.width(6.dp))
            Text(code, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }
    }
}

// --- Rating stars ---
/**
 * The 0 to 10 stars of a rating. With [onChange] the stars can be tapped or dragged over (the circle on the left
 * is "0"); without it they are only shown.
 */
@Composable
fun StarRating(value: Int, modifier: Modifier = Modifier, onChange: ((Int) -> Unit)? = null) {
    val editable = onChange != null
    val cells = if (editable) MAX_RATING + 1 else MAX_RATING
    var width by remember { mutableStateOf(0) }
    fun valueAt(x: Float): Int {
        if (width <= 0) return value
        val cell = ((x / width) * cells).toInt().coerceIn(0, cells - 1)
        return if (editable) cell else cell + 1
    }
    var gestureModifier: Modifier = Modifier
    if (onChange != null) {
        gestureModifier = Modifier
            .pointerInput(width) { detectTapGestures { offset -> onChange(valueAt(offset.x)) } }
            .pointerInput(width) { detectHorizontalDragGestures { change, _ -> onChange(valueAt(change.position.x)) } }
    }
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 32.dp)
            .onSizeChanged { width = it.width }
            .then(gestureModifier)
            .semantics { contentDescription = "$value/$MAX_RATING" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (editable) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .then(
                            if (value == 0) Modifier.background(MaterialTheme.colorScheme.onSurfaceVariant)
                            else Modifier.border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape)
                        ),
                )
            }
        }
        for (index in 1..MAX_RATING) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Filled.Star,
                    contentDescription = null,
                    tint = if (index <= value) AppTheme.colors.star else MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

// --- Inputs ---
@Composable
fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
) {
    val t = LocalTr.current
    val focus = LocalFocusManager.current
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text(label) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = {
            if (value.isNotEmpty()) {
                IconButton(onClick = { onValueChange("") }) { Icon(Icons.Filled.Clear, contentDescription = t("app.clear")) }
            }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        shape = MaterialTheme.shapes.medium,
    )
}

/** A chip that opens a menu: "Verdict: All", "Country: DE", ... Options are (id, text). */
@Composable
fun DropdownChip(
    label: String,
    value: String,
    options: List<Pair<String, String>>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        AssistChip(
            onClick = { expanded = true },
            label = { Text(if (label.isEmpty()) value else "$label $value") },
            trailingIcon = { Icon(Icons.Filled.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp)) },
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            for ((id, text) in options) {
                DropdownMenuItem(text = { Text(text) }, onClick = {
                    expanded = false
                    onSelect(id)
                })
            }
        }
    }
}

/** A number with minus and plus buttons (the spin box for the minimum ratings of the filter). */
@Composable
fun Stepper(
    label: String,
    value: Int,
    max: Int,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = { onChange((value - 1).coerceAtLeast(0)) }, enabled = value > 0, modifier = Modifier.widthIn(min = 44.dp)) { Text("\u2212") }
        Text(value.toString(), modifier = Modifier.widthIn(min = 24.dp), fontWeight = FontWeight.Bold)
        TextButton(onClick = { onChange((value + 1).coerceAtMost(max)) }, enabled = value < max, modifier = Modifier.widthIn(min = 44.dp)) { Text("+") }
    }
}

