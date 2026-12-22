package com.localshorts.memories.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.localshorts.memories.Filter
import com.localshorts.memories.Kind
import com.localshorts.memories.Library
import com.localshorts.memories.Memory
import com.localshorts.memories.Profile
import com.localshorts.memories.anniversaryLine
import com.localshorts.memories.daysTogether
import com.localshorts.memories.full
import com.localshorts.memories.month
import com.localshorts.memories.onThisDay
import com.localshorts.memories.yearsAgo
import java.time.LocalDate

@Composable
fun HomeScreen(
    library: Library,
    today: LocalDate,
    filter: Filter,
    onFilter: (Filter) -> Unit,
    showPhotos: Boolean,
    onShowPhotos: (Boolean) -> Unit,
    timeline: LazyListState,
    grid: LazyGridState,
    onOpen: (Memory) -> Unit,
    onNew: () -> Unit,
    onSettings: () -> Unit,
) {
    val shown = remember(library, filter) { filter.apply(library.memories) }
    val months = remember(shown) { shown.groupBy { it.date.month() } }
    var searching by rememberSaveable { mutableStateOf(filter.query.isNotEmpty()) }
    val padding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 140.dp)

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    library.profile.name.ifBlank { null }?.let { "Me & $it" } ?: "Memories",
                    style = MaterialTheme.typography.headlineMedium,
                    color = C.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                if (library.memories.isNotEmpty()) {
                    IconButton(onClick = {
                        searching = !searching
                        if (!searching) onFilter(Filter())
                    }) {
                        Icon(if (searching) Icons.Default.Close else Icons.Default.Search, if (searching) "Close search" else "Search", tint = C.Ink)
                    }
                }
                IconButton(onClick = onSettings) { Icon(Icons.Default.Settings, "Settings", tint = C.Ink) }
            }
            if (searching) SearchBar(library, filter, onFilter)

            when {
                library.memories.isEmpty() -> Column(Modifier.padding(16.dp)) {
                    Together(library.profile, today, onSettings)
                    Empty("Nothing here yet", "Add your first date, a trip, or just a photo you like of the two of you.") {
                        Button(onClick = onNew) { Text("Add a memory") }
                    }
                }
                shown.isEmpty() -> Empty("No matches", "Try a place, a month, or a word from the note.") {
                    TextButton(onClick = { onFilter(Filter()) }) { Text("Clear search") }
                }
                showPhotos -> PhotoGrid(months, grid, padding, onOpen)
                else -> LazyColumn(state = timeline, contentPadding = padding, verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxSize()) {
                    if (!filter.isActive) {
                        item("together") { Together(library.profile, today, onSettings) }
                        items(onThisDay(library.memories, today), key = { "today-${it.id}" }) { m -> OnThisDay(m, today) { onOpen(m) } }
                    }
                    months.forEach { (month, list) ->
                        item(month) { MonthHeader(month) }
                        items(list, key = { it.id }) { m -> MemoryCard(m) { onOpen(m) } }
                    }
                }
            }
        }

        if (library.memories.isNotEmpty()) {
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, C.Night)))
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, top = 28.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(Modifier.clip(CircleShape).background(C.Raised).padding(4.dp)) {
                    Tab("Timeline", !showPhotos) { onShowPhotos(false) }
                    Tab("Photos", showPhotos) { onShowPhotos(true) }
                }
                FloatingActionButton(onClick = onNew, containerColor = C.Rose, contentColor = C.OnRose, shape = CircleShape) {
                    Icon(Icons.Default.Add, "Add a memory")
                }
            }
        }
    }
}

@Composable
private fun Tab(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(CircleShape)
            .background(if (selected) C.Ink else Color.Transparent)
            .selectable(selected, role = Role.Tab, onClick = onClick)
            .height(48.dp)
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) C.Night else C.Ink) }
}

@Composable
private fun SearchBar(library: Library, filter: Filter, onFilter: (Filter) -> Unit) {
    TextField(
        value = filter.query,
        onValueChange = { onFilter(filter.copy(query = it)) },
        placeholder = { Text("Place, month, or a word") },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors = fieldColors(),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    )
    val kinds = remember(library) { Kind.entries.filter { k -> library.memories.any { it.kind == k } } }
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip("Loved", filter.lovedOnly) { onFilter(filter.copy(lovedOnly = !filter.lovedOnly)) }
        kinds.forEach { k -> Chip(k.label, filter.kind == k) { onFilter(filter.copy(kind = if (filter.kind == k) null else k)) } }
    }
}

@Composable
fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        border = null,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = C.Card, labelColor = C.Ink,
            selectedContainerColor = C.Rose, selectedLabelColor = C.OnRose,
        ),
    )
}

@Composable
fun fieldColors() = TextFieldDefaults.colors(
    focusedContainerColor = C.Card, unfocusedContainerColor = C.Card,
    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
    focusedPlaceholderColor = C.Mute, unfocusedPlaceholderColor = C.Mute,
)

/** The day counter, or a way to turn it on. */
@Composable
private fun Together(profile: Profile, today: LocalDate, onSettings: () -> Unit) {
    val since = profile.since
    if (since == null) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(C.Card).clickable(onClick = onSettings).padding(18.dp),
        ) {
            Text("Count your days together", style = MaterialTheme.typography.titleMedium, color = C.Ink)
            Text("Set the date you started", style = MaterialTheme.typography.bodyMedium, color = C.Rose)
        }
        return
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.Bottom) {
        Text("%,d".format(daysTogether(since, today)), style = MaterialTheme.typography.displaySmall, color = C.Rose)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.padding(bottom = 3.dp)) {
            Text("days together", style = MaterialTheme.typography.titleSmall, color = C.Ink)
            Text(anniversaryLine(since, today), style = MaterialTheme.typography.bodySmall, color = C.Mute)
        }
    }
}

@Composable
private fun OnThisDay(m: Memory, today: LocalDate, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(C.Raised).clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        m.photos.firstOrNull()?.let {
            Photo(it, null, Modifier.size(64.dp).clip(RoundedCornerShape(10.dp)))
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(yearsAgo(m.date, today), style = MaterialTheme.typography.labelMedium, color = C.Stamp)
            Text(m.heading, style = MaterialTheme.typography.titleMedium, color = C.Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun MonthHeader(month: String) {
    Text(
        month,
        style = MaterialTheme.typography.titleLarge,
        color = C.Ink,
        modifier = Modifier.padding(start = 4.dp, top = 14.dp).semantics { heading() },
    )
}

@Composable
private fun MemoryCard(m: Memory, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(C.Card).clickable(onClick = onClick)) {
        if (m.photos.isNotEmpty()) {
            Box {
                Photos(m.photos)
                DateStamp(m.date, Modifier.align(Alignment.BottomEnd).padding(14.dp))
            }
        }
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(m.heading, style = MaterialTheme.typography.titleMedium, color = C.Ink, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (m.loved) Icon(Icons.Default.Favorite, "Loved", tint = C.Rose, modifier = Modifier.padding(start = 8.dp).size(18.dp))
            }
            Text(
                listOf(m.date.full(), m.place).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = C.Mute,
            )
            if (m.note.isNotBlank()) {
                Text(
                    m.note,
                    style = MaterialTheme.typography.bodyMedium,
                    color = C.Ink,
                    maxLines = if (m.photos.isEmpty()) 5 else 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

/** One photo big, or the first beside a column of the next two. */
@Composable
private fun Photos(photos: List<String>) {
    if (photos.size == 1) {
        Photo(photos[0], null, Modifier.fillMaxWidth().aspectRatio(4f / 3f))
        return
    }
    Row(Modifier.fillMaxWidth().aspectRatio(4f / 3f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Photo(photos[0], null, Modifier.weight(2f).fillMaxSize())
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            photos.drop(1).take(2).forEachIndexed { i, p ->
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    Photo(p, null, Modifier.fillMaxSize())
                    if (i == 0 && photos.size > 3) {
                        Text(
                            "+${photos.size - 3}",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).onPhoto().padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PhotoGrid(months: Map<String, List<Memory>>, state: LazyGridState, padding: PaddingValues, onOpen: (Memory) -> Unit) {
    val withPhotos = remember(months) {
        months.mapValues { (_, list) -> list.flatMap { m -> m.photos.map { m to it } } }.filterValues { it.isNotEmpty() }
    }
    if (withPhotos.isEmpty()) {
        Empty("No photos yet", "Photos you add to a memory show up here.") {}
        return
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(108.dp),
        state = state,
        contentPadding = padding,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        withPhotos.forEach { (month, list) ->
            item(month, span = { GridItemSpan(maxLineSpan) }) { Box(Modifier.padding(bottom = 8.dp)) { MonthHeader(month) } }
            items(list, key = { it.second }) { (m, photo) ->
                Photo(
                    photo,
                    "${m.heading}, ${m.date.full()}",
                    Modifier.aspectRatio(1f).clip(RoundedCornerShape(8.dp)).background(C.Card).clickable { onOpen(m) },
                )
            }
        }
    }
}

@Composable
private fun Empty(title: String, body: String, action: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 72.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.headlineSmall, color = C.Ink)
        Spacer(Modifier.height(8.dp))
        Text(body, style = MaterialTheme.typography.bodyLarge, color = C.Mute, textAlign = TextAlign.Center)
        Spacer(Modifier.height(20.dp))
        action()
    }
}
