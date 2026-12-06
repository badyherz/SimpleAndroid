package com.simpleandroid.travellogcompanion.ui.screens

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.simpleandroid.travellogcompanion.data.VERDICTS
import com.simpleandroid.travellogcompanion.ui.AppViewModel
import com.simpleandroid.travellogcompanion.ui.LocalTr
import com.simpleandroid.travellogcompanion.ui.components.AppCard
import com.simpleandroid.travellogcompanion.ui.components.ButtonLabel
import com.simpleandroid.travellogcompanion.ui.components.FlagImage
import com.simpleandroid.travellogcompanion.ui.components.HintText
import com.simpleandroid.travellogcompanion.ui.components.verdictColor
import com.simpleandroid.travellogcompanion.ui.components.verdictLabel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/**
 * The ranking of one verdict. A place is moved by pressing and holding it and dragging it to its new position;
 * the "Position..." button below moves the selected place to a number. Tapping a place selects it.
 */
@Composable
fun RankingScreen(vm: AppViewModel) {
    val t = LocalTr.current
    val revision = vm.revision
    val verdict = vm.rankingVerdict
    val ids = remember(revision, verdict) { (vm.store.rankings[verdict] ?: emptyList<String>()).toList() }
    val selectedId = vm.rankingSelected[verdict]
    val listState = rememberLazyListState()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    // Drag state: which place is held and where the finger is (in the coordinates of the list)
    var draggingId by remember(verdict) { mutableStateOf<String?>(null) }
    var pointerY by remember(verdict) { mutableFloatStateOf(0f) }
    var grabOffset by remember(verdict) { mutableFloatStateOf(0f) }

    /** Swaps the held place with the place under its middle, once the list has been laid out for the last swap. */
    fun reorderWhileDragging() {
        val held = draggingId ?: return
        val visible = listState.layoutInfo.visibleItemsInfo
        val current = visible.firstOrNull { it.key == held } ?: return
        val middle = pointerY - grabOffset + current.size / 2f
        val target = visible.firstOrNull { it.key != held && middle >= it.offset && middle < it.offset + it.size } ?: return
        // The layout information may still show the order before the last swap: wait for the next layout then
        val order = vm.store.rankings.getValue(verdict)
        if (order.getOrNull(current.index) != held || order.getOrNull(target.index) != target.key) return
        vm.reorderRank(verdict, current.index, target.index)
    }

    fun endDrag() {
        if (draggingId != null) {
            draggingId = null
            vm.finishRankDrag()
        }
    }

    // Scrolls the list while a place is held near its top or bottom edge
    LaunchedEffect(draggingId) {
        if (draggingId == null) return@LaunchedEffect
        val edge = with(density) { 72.dp.toPx() }
        val maxStep = with(density) { 14.dp.toPx() }
        while (isActive && draggingId != null) {
            val info = listState.layoutInfo
            val held = info.visibleItemsInfo.firstOrNull { it.key == draggingId }
            if (held != null) {
                val top = pointerY - grabOffset
                val bottom = top + held.size
                val viewport = info.viewportEndOffset.toFloat()
                val step = when {
                    top < edge -> -maxStep * ((edge - top) / edge).coerceIn(0f, 1f)
                    bottom > viewport - edge -> maxStep * ((bottom - (viewport - edge)) / edge).coerceIn(0f, 1f)
                    else -> 0f
                }
                if (step != 0f) {
                    listState.scrollBy(step)
                    reorderWhileDragging()
                }
            }
            delay(16)
        }
    }

    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HintText(t("app.ranking_hint"))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (option in VERDICTS) {
                val color = verdictColor(option)
                FilterChip(
                    selected = option == verdict,
                    onClick = { vm.rankingVerdict = option },
                    modifier = Modifier.weight(1f),
                    label = {
                        Text(
                            verdictLabel(t, option) + " (" + (vm.store.rankings[option]?.size ?: 0) + ")",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        labelColor = color,
                        selectedLabelColor = color,
                        selectedContainerColor = color.copy(alpha = 0.2f),
                    ),
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                // Tap: select a place. (A tap never deselects: letting go after a long press counts as a tap too.)
                .pointerInput(verdict) {
                    detectTapGestures { offset ->
                        val tapped = listState.layoutInfo.visibleItemsInfo
                            .firstOrNull { offset.y >= it.offset && offset.y < it.offset + it.size }
                        val id = tapped?.key as? String
                        if (id != null) vm.selectRank(verdict, id)
                    }
                }
                // Press and hold, then drag: move a place
                .pointerInput(verdict) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { offset ->
                            val item = listState.layoutInfo.visibleItemsInfo
                                .firstOrNull { offset.y >= it.offset && offset.y < it.offset + it.size }
                            val id = item?.key as? String
                            if (item != null && id != null) {
                                draggingId = id
                                grabOffset = offset.y - item.offset
                                pointerY = offset.y
                                vm.selectRank(verdict, id)
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                        },
                        onDragEnd = { endDrag() },
                        onDragCancel = { endDrag() },
                        onDrag = { change, _ ->
                            if (draggingId != null) {
                                change.consume()
                                pointerY = change.position.y
                                reorderWhileDragging()
                            }
                        },
                    )
                },
            state = listState,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            itemsIndexed(ids, key = { _, id -> id }) { index, id ->
                val entry = vm.store.getEntry(id) ?: return@itemsIndexed
                val isDragging = id == draggingId
                val isSelected = id == selectedId
                val rowModifier = Modifier
                    .fillMaxWidth()
                    .zIndex(if (isDragging) 1f else 0f)
                    .graphicsLayer {
                        if (isDragging) {
                            val current = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == id }
                            if (current != null) translationY = (pointerY - grabOffset) - current.offset
                        }
                    }
                    .then(if (isDragging) Modifier.shadow(8.dp, MaterialTheme.shapes.medium) else Modifier)
                AppCard(
                    // The held place follows the finger by itself, the others slide to make room
                    modifier = if (isDragging) rowModifier else rowModifier.animateItem(),
                    container = if (isSelected || isDragging) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                ) {
                    Row(Modifier.padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("\u2261", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(10.dp))
                        Text("${index + 1}.", fontWeight = FontWeight.Bold, color = verdictColor(verdict), modifier = Modifier.width(34.dp))
                        FlagImage(vm, entry.country, 16.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "${entry.city} (${entry.country})",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        TextButton(onClick = { vm.openDetail(entry.id) }) { Text("\u203A", style = MaterialTheme.typography.titleLarge) }
                    }
                }
            }
        }

        // One button on its own row: its label can never wrap, whatever the screen width
        OutlinedButton(
            onClick = { vm.askRankPosition(verdict) },
            enabled = selectedId != null && ids.indexOf(selectedId) >= 0 && ids.size >= 2,
            modifier = Modifier.fillMaxWidth(),
        ) { ButtonLabel(t("ranking.position")) }
    }
}
