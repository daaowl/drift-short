package com.localshorts.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localshorts.app.data.VideoCollection

/**
 * Bottom sheet for putting one video into named collections: tap a row to add or remove it,
 * or type a name to make a new collection with this video already in it.
 */
@Composable
fun CollectionSheet(
    videoId: String,
    collections: List<VideoCollection>,
    accent: Color,
    navBottom: Dp,
    onToggle: (collectionId: String) -> Unit,
    onCreate: (name: String) -> Unit,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = 420f)) }
    var creating by remember { mutableStateOf(collections.isEmpty()) }
    var name by remember { mutableStateOf("") }

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = appear.value.coerceIn(0f, 1f) }
                .background(Color(0x8C000000))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose),
        )
        val shape = RoundedCornerShape(30.dp)
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .imePadding()
                .padding(start = 10.dp, end = 10.dp, bottom = navBottom + 10.dp)
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .graphicsLayer {
                    val p = appear.value
                    alpha = p.coerceIn(0f, 1f)
                    translationY = (1f - p) * 140.dp.toPx()
                    transformOrigin = TransformOrigin(0.5f, 1f)
                }
                .shadow(30.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
                .clip(shape)
                .background(Color(0xF2141518))
                .border(0.6.dp, Hc.Hairline, shape)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .padding(top = 10.dp, bottom = 12.dp),
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).width(36.dp).height(4.dp).clip(CircleShape).background(Color(0x33FFFFFF)))
            Text(
                "Add to collection",
                style = LocalLook.current.headline.copy(fontSize = 26.sp, color = Hc.Ink),
                modifier = Modifier.padding(start = 22.dp, top = 14.dp, bottom = 8.dp),
            )
            LazyColumn(Modifier.weight(1f, fill = false)) {
                items(collections, key = { it.id }) { c ->
                    val on = videoId in c.ids
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onToggle(c.id) }
                            .padding(horizontal = 22.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .then(if (on) Modifier.background(accent) else Modifier.border(1.5.dp, Hc.Mute, RoundedCornerShape(7.dp))),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (on) Icon(Icons.Default.Check, contentDescription = null, tint = onAccent(accent), modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(14.dp))
                        Text(c.name, color = Hc.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text("${c.ids.size}", color = Hc.Mute, fontSize = 13.sp)
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            if (creating) {
                NameField(
                    value = name,
                    placeholder = "New collection name",
                    accent = accent,
                    onChange = { name = it },
                    onDone = {
                        if (name.isNotBlank()) {
                            onCreate(name.trim())
                            name = ""
                            creating = false
                        }
                    },
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            } else {
                Row(
                    Modifier
                        .padding(horizontal = 16.dp)
                        .fillMaxWidth()
                        .height(46.dp)
                        .clip(RoundedCornerShape(23.dp))
                        .background(Color(0x14FFFFFF))
                        .clickable { creating = true }
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("New collection", color = Hc.Ink, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/** Rounded text field with a confirm button, used for naming collections. */
@Composable
fun NameField(
    value: String,
    placeholder: String,
    accent: Color,
    onChange: (String) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    confirmLabel: String = "Create",
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Row(
        modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(RoundedCornerShape(25.dp))
            .background(Color(0x1AFFFFFF))
            .padding(start = 18.dp, end = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(placeholder, color = Hc.Faint, fontSize = 15.sp)
            BasicTextField(
                value = value,
                onValueChange = { onChange(it.take(40)) },
                singleLine = true,
                textStyle = TextStyle(color = Hc.Ink, fontSize = 15.sp, fontFamily = LocalLook.current.body, fontWeight = FontWeight.Medium),
                cursorBrush = SolidColor(accent),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onDone() }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        }
        Box(
            Modifier
                .height(40.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(if (value.isBlank()) Color(0x1FFFFFFF) else accent)
                .clickable(enabled = value.isNotBlank(), onClick = onDone)
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(confirmLabel, color = if (value.isBlank()) Hc.Mute else onAccent(accent), fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** Small centred card for renaming or deleting a collection. */
@Composable
fun CollectionEditDialog(
    collection: VideoCollection,
    accent: Color,
    onRename: (String) -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)
    var name by remember { mutableStateOf(collection.name) }
    var confirmDelete by remember { mutableStateOf(false) }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0x99000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose)
            .imePadding(),
        contentAlignment = Alignment.Center,
    ) {
        val shape = RoundedCornerShape(26.dp)
        Column(
            Modifier
                .padding(horizontal = 22.dp)
                .fillMaxWidth()
                .clip(shape)
                .background(Color(0xF2141518))
                .border(0.6.dp, Hc.Hairline, shape)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Edit collection", style = LocalLook.current.headline.copy(fontSize = 24.sp, color = Hc.Ink))
            NameField(name, "Collection name", accent, { name = it }, onDone = { if (name.isNotBlank()) onRename(name.trim()) }, confirmLabel = "Save")
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .clip(RoundedCornerShape(23.dp))
                    .background(if (confirmDelete) Color(0xFFE5484D) else Color(0x14FFFFFF))
                    .clickable { if (confirmDelete) onDelete() else confirmDelete = true },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (confirmDelete) "Tap again to delete (videos stay)" else "Delete collection",
                    color = if (confirmDelete) Color.White else Color(0xFFFF7A7E),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}
