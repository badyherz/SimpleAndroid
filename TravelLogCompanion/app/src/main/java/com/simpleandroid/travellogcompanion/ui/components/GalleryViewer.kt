package com.simpleandroid.travellogcompanion.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.simpleandroid.travellogcompanion.images.PhotoImage
import com.simpleandroid.travellogcompanion.ui.LocalTr
import com.simpleandroid.travellogcompanion.ui.theme.AppTheme
import kotlinx.coroutines.launch
import java.io.File

private const val ZOOM_MAX = 6f
private const val DOUBLE_TAP_ZOOM = 2.5f

/** The pictures of an entry: swipe through them, tap one to open it large. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GalleryPager(files: List<File>, onOpen: (Int) -> Unit, modifier: Modifier = Modifier) {
    val t = LocalTr.current
    if (files.isEmpty()) {
        Box(
            modifier
                .fillMaxWidth()
                .aspectRatio(460f / 330f)
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Text(t("gallery.no_images"), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
        return
    }
    val pager = rememberPagerState(pageCount = { files.size })
    val scope = rememberCoroutineScope()
    Column(modifier) {
        HorizontalPager(
            state = pager,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(460f / 330f)
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) { page ->
            Box(Modifier.fillMaxSize().clickable { onOpen(page) }, contentAlignment = Alignment.Center) {
                PhotoImage(
                    file = files[page],
                    maxSide = 1000,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                    placeholder = { Text("?", color = MaterialTheme.colorScheme.onSurfaceVariant) },
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "${pager.currentPage + 1} / ${files.size}",
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (files.size > 1) {
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                itemsIndexed(files) { index, file ->
                    val selected = index == pager.currentPage
                    Box(
                        Modifier
                            .size(width = 64.dp, height = 48.dp)
                            .clip(MaterialTheme.shapes.extraSmall)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { scope.launch { pager.animateScrollToPage(index) } },
                    ) {
                        PhotoImage(file = file, maxSide = 160, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        if (selected) {
                            Box(Modifier.fillMaxSize().border(2.dp, AppTheme.colors.hint, MaterialTheme.shapes.extraSmall))
                        }
                    }
                }
            }
        }
    }
}

/** The full-screen viewer: swipe between pictures, pinch or double-tap to zoom, drag a zoomed picture to move it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GalleryDialog(files: List<File>, startIndex: Int, onSave: (File) -> Unit, onClose: () -> Unit) {
    val t = LocalTr.current
    val pager = rememberPagerState(initialPage = startIndex.coerceIn(0, (files.size - 1).coerceAtLeast(0)), pageCount = { files.size })
    var zoomed by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = Color.Black) {
            Box(Modifier.fillMaxSize()) {
                HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), userScrollEnabled = !zoomed) { page ->
                    ZoomableImage(files[page], onZoomChanged = { zoomed = it })
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "${pager.currentPage + 1} / ${files.size}",
                        modifier = Modifier.weight(1f).padding(start = 8.dp),
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    OutlinedButton(onClick = { onSave(files[pager.currentPage]) }) { Text(t("gallery.save_image")) }
                    IconButton(onClick = onClose) {
                        Icon(Icons.Filled.Close, contentDescription = t("app.close"), tint = Color.White)
                    }
                }
                Text(
                    t("app.gallery_hint"),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(12.dp),
                    color = Color.White.copy(alpha = 0.7f),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun ZoomableImage(file: File, onZoomChanged: (Boolean) -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }

    fun clamped(value: Offset, forScale: Float): Offset {
        val maxX = size.width * (forScale - 1f) / 2f
        val maxY = size.height * (forScale - 1f) / 2f
        return Offset(value.x.coerceIn(-maxX, maxX), value.y.coerceIn(-maxY, maxY))
    }

    LaunchedEffect(scale) { onZoomChanged(scale > 1.01f) }

    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { size = it }
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = {
                    if (scale > 1.01f) {
                        scale = 1f
                        offset = Offset.Zero
                    } else {
                        scale = DOUBLE_TAP_ZOOM
                    }
                })
            }
            .pointerInput(Unit) {
                // One finger only moves a picture that is zoomed in, so that swiping still changes the picture
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val cancelled = event.changes.any { it.isConsumed }
                        if (!cancelled) {
                            val multiTouch = event.changes.size > 1
                            if (multiTouch || scale > 1.01f) {
                                val newScale = (scale * event.calculateZoom()).coerceIn(1f, ZOOM_MAX)
                                val newOffset = if (newScale <= 1.01f) Offset.Zero else clamped(offset + event.calculatePan(), newScale)
                                scale = newScale
                                offset = newOffset
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        }
                    } while (!cancelled && event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        PhotoImage(
            file = file,
            maxSide = 2600,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y),
            contentScale = ContentScale.Fit,
            placeholder = { Text("?", color = Color.White) },
        )
    }
}
