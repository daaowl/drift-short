package com.localshorts.memories.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.localshorts.memories.Memory
import com.localshorts.memories.full
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DetailScreen(memory: Memory, onBack: () -> Unit, onLove: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    val pager = rememberPagerState { memory.photos.size }
    val scope = rememberCoroutineScope()
    var fullScreen by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val hasPhotos = memory.photos.isNotEmpty()

    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding()) {
        Box {
            if (hasPhotos) {
                HorizontalPager(pager, Modifier.fillMaxWidth().aspectRatio(4f / 5f).background(C.Card)) { i ->
                    Photo(
                        memory.photos[i],
                        "Photo ${i + 1} of ${memory.photos.size}",
                        Modifier.fillMaxSize().clickable(onClickLabel = "View full screen") { fullScreen = true },
                    )
                }
                DateStamp(memory.date, Modifier.align(Alignment.BottomEnd).padding(20.dp), height = 20.dp)
                if (memory.photos.size > 1) {
                    Text(
                        "${pager.currentPage + 1} / ${memory.photos.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        modifier = Modifier.align(Alignment.BottomStart).padding(16.dp).onPhoto().padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
            }
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp)) {
                BarButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", hasPhotos, onBack)
                Spacer(Modifier.weight(1f))
                BarButton(
                    if (memory.loved) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    if (memory.loved) "Remove from loved" else "Love this memory",
                    hasPhotos, onLove, tint = if (memory.loved) C.Rose else Color.White,
                )
                BarButton(Icons.Default.Edit, "Edit", hasPhotos, onEdit)
                BarButton(Icons.Default.Delete, "Delete", hasPhotos, { confirmDelete = true })
            }
        }
        Column(Modifier.padding(horizontal = 20.dp, vertical = 22.dp)) {
            Text(memory.heading, style = MaterialTheme.typography.headlineLarge, color = C.Ink, modifier = Modifier.semantics { heading() })
            Spacer(Modifier.height(6.dp))
            Text(memory.date.full(), style = MaterialTheme.typography.titleSmall, color = C.Mute)
            val about = listOf(memory.kind.label.takeIf { memory.title.isNotBlank() }.orEmpty(), memory.place).filter { it.isNotBlank() }
            if (about.isNotEmpty()) Text(about.joinToString(" · "), style = MaterialTheme.typography.titleSmall, color = C.Mute)
            if (memory.note.isNotBlank()) {
                Spacer(Modifier.height(18.dp))
                SelectionContainer { Text(memory.note, style = MaterialTheme.typography.bodyLarge, color = C.Ink) }
            }
        }
    }

    if (fullScreen && hasPhotos) {
        PhotoViewer(memory.photos, pager.currentPage) { page ->
            fullScreen = false
            scope.launch { pager.scrollToPage(page) }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this memory?") },
            text = { Text(if (hasPhotos) "The note and its photos are removed from this app for good. Your gallery isn't touched." else "The note is removed for good.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Keep") } },
        )
    }
}

@Composable
private fun BarButton(icon: ImageVector, label: String, onPhoto: Boolean, onClick: () -> Unit, tint: Color = Color.White) {
    IconButton(onClick = onClick, modifier = Modifier.padding(horizontal = 3.dp).then(if (onPhoto) Modifier.onPhoto() else Modifier)) {
        Icon(icon, label, tint = tint)
    }
}

/** Swipe between photos; pinch or double-tap to zoom. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PhotoViewer(photos: List<String>, start: Int, onClose: (Int) -> Unit) {
    val pager = rememberPagerState(initialPage = start) { photos.size }
    var zoomed by remember { mutableStateOf(false) }
    BackHandler { onClose(pager.currentPage) }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(pager, Modifier.fillMaxSize(), userScrollEnabled = !zoomed) { i ->
            ZoomablePhoto(photos[i], "Photo ${i + 1} of ${photos.size}", active = pager.settledPage == i) { zoomed = it }
        }
        IconButton(onClick = { onClose(pager.currentPage) }, modifier = Modifier.statusBarsPadding().padding(8.dp).onPhoto()) {
            Icon(Icons.Default.Close, "Close", tint = Color.White)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ZoomablePhoto(name: String, description: String, active: Boolean, onZoomed: (Boolean) -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    fun set(newScale: Float, newOffset: Offset) {
        scale = newScale.coerceIn(1f, 5f)
        val maxX = size.width * (scale - 1) / 2
        val maxY = size.height * (scale - 1) / 2
        offset = Offset(newOffset.x.coerceIn(-maxX, maxX), newOffset.y.coerceIn(-maxY, maxY))
        onZoomed(scale > 1.01f)
    }
    LaunchedEffect(active) { if (!active) { scale = 1f; offset = Offset.Zero } }
    val state = rememberTransformableState { zoom, pan, _ -> set(scale * zoom, offset + pan) }
    Box(
        Modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { size = it }
            .pointerInput(Unit) { detectTapGestures(onDoubleTap = { if (scale > 1.01f) set(1f, Offset.Zero) else set(2.5f, Offset.Zero) }) }
            .transformable(state, canPan = { scale > 1.01f }),
    ) {
        Photo(
            name, description,
            Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y },
            ContentScale.Fit,
        )
    }
}
