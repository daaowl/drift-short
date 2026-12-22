package com.localshorts.memories.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.localshorts.memories.Draft
import com.localshorts.memories.Kind
import com.localshorts.memories.Memory
import com.localshorts.memories.full
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditorScreen(
    draft: Draft,
    /** The saved version when editing, to tell whether anything changed. */
    original: Memory?,
    today: LocalDate,
    copying: Int,
    onChange: ((Memory) -> Memory) -> Unit,
    onDate: (LocalDate) -> Unit,
    onAddPhotos: () -> Unit,
    onSave: () -> Unit,
    onDiscard: () -> Unit,
) {
    val m = draft.memory
    var pickDate by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    val changed = if (original == null) !m.isEmpty || m.place.isNotBlank() || copying > 0 else m != original || copying > 0
    val close = { if (changed) confirmDiscard = true else onDiscard() }

    BackHandler(onBack = close)
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = close) { Icon(Icons.Default.Close, "Close", tint = C.Ink) }
            Text(if (draft.isNew) "New memory" else "Edit memory", style = MaterialTheme.typography.titleLarge, color = C.Ink, modifier = Modifier.weight(1f).padding(start = 4.dp))
            Button(onClick = onSave, enabled = !m.isEmpty && copying == 0) { Text("Save") }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item("add") {
                    Column(
                        Modifier.size(116.dp).clip(RoundedCornerShape(14.dp)).background(C.Raised).clickable(onClick = onAddPhotos),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (copying > 0) {
                            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
                            Text("Adding $copying", style = MaterialTheme.typography.labelMedium, color = C.Ink, modifier = Modifier.padding(top = 8.dp))
                        } else {
                            Icon(Icons.Default.Add, null, tint = C.Rose)
                            Text("Add photos", style = MaterialTheme.typography.labelMedium, color = C.Ink, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
                items(m.photos, key = { it }) { p ->
                    Box(Modifier.size(116.dp).clip(RoundedCornerShape(14.dp)).background(C.Card)) {
                        Photo(p, "Photo ${m.photos.indexOf(p) + 1}", Modifier.fillMaxSize())
                        IconButton(onClick = { onChange { it.copy(photos = it.photos - p) } }, modifier = Modifier.align(Alignment.TopEnd)) {
                            Icon(Icons.Default.Close, "Remove photo", tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.onPhoto().padding(5.dp).size(16.dp))
                        }
                    }
                }
            }
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DateRow("When", m.date.full()) { pickDate = true }
                Field(m.title, "Title, like “First coffee”", singleLine = true) { v -> onChange { it.copy(title = v) } }
                Field(m.place, "Where", singleLine = true) { v -> onChange { it.copy(place = v) } }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Kind.entries.forEach { k -> Chip(k.label, m.kind == k) { onChange { it.copy(kind = k) } } }
                }
                Field(m.note, "What happened? What did they say? What do you never want to forget?", singleLine = false) { v -> onChange { it.copy(note = v) } }
            }
        }
    }

    if (pickDate) DateDialog(m.date, today, onPick = { onDate(it); pickDate = false }, onDismiss = { pickDate = false })
    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(if (draft.isNew) "Discard this memory?" else "Discard your changes?") },
            confirmButton = { TextButton(onClick = { confirmDiscard = false; onDiscard() }) { Text("Discard") } },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Keep writing") } },
        )
    }
}

@Composable
fun Field(value: String, placeholder: String, singleLine: Boolean, onChange: (String) -> Unit) {
    TextField(
        value = value,
        onValueChange = onChange,
        placeholder = { Text(placeholder) },
        singleLine = singleLine,
        shape = RoundedCornerShape(14.dp),
        colors = fieldColors(),
        textStyle = MaterialTheme.typography.bodyLarge,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = Modifier.fillMaxWidth().then(if (singleLine) Modifier else Modifier.heightIn(min = 180.dp)),
    )
}

@Composable
fun DateRow(label: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.Card).clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = C.Mute, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.titleSmall, color = C.Ink)
    }
}

/** The picker works in UTC midnights, so convert in UTC both ways or the day can slip by one. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateDialog(date: LocalDate, today: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    fun LocalDate.millis() = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val state = rememberDatePickerState(
        initialSelectedDateMillis = date.millis(),
        yearRange = 1950..today.year,
        selectableDates = remember(today) {
            object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= today.millis()
                override fun isSelectableYear(year: Int) = year <= today.year
            }
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = state.selectedDateMillis != null,
                onClick = { state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) } },
            ) { Text("Set date") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) { DatePicker(state) }
}
