package com.localshorts.memories.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.localshorts.memories.Draft
import com.localshorts.memories.MemoriesViewModel
import com.localshorts.memories.Memory
import java.time.LocalDate

private sealed interface Screen {
    data object Loading : Screen
    data object Home : Screen
    data object Settings : Screen
    data class Detail(val memory: Memory) : Screen
    data class Editor(val draft: Draft) : Screen
}

@Composable
fun MemoriesRoot(vm: MemoriesViewModel, onUnlock: () -> Unit, onToggleLock: (Boolean) -> Unit) {
    // Registered above the lock, so a result still arrives when the app locked while the picker was open
    val pickPhotos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(30)) { vm.addPhotos(it) }
    val saveBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri: Uri? -> uri?.let(vm::backUpTo) }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? -> uri?.let(vm::restoreFrom) }
    val timeline = rememberLazyListState()
    val grid = rememberLazyGridState()
    var showPhotos by rememberSaveable { mutableStateOf(false) }

    MemoriesTheme(vm.photoDir) {
        Box(Modifier.fillMaxSize().background(C.Night)) {
            if (vm.locked) {
                LockScreen(onUnlock)
                return@Box
            }
            val library = vm.library
            val draft = vm.draft
            val open = library?.memories?.find { it.id == vm.openId }
            val screen = when {
                library == null -> Screen.Loading
                draft != null -> Screen.Editor(draft)
                open != null -> Screen.Detail(open)
                vm.inSettings -> Screen.Settings
                else -> Screen.Home
            }
            AnimatedContent(
                targetState = screen,
                contentKey = { it::class },
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                label = "screen",
            ) { s ->
                when (s) {
                    Screen.Loading -> Box(Modifier.fillMaxSize())
                    Screen.Home -> {
                        BackHandler(enabled = vm.filter.isActive || showPhotos) {
                            if (vm.filter.isActive) vm.filter = com.localshorts.memories.Filter() else showPhotos = false
                        }
                        HomeScreen(
                            library = library ?: return@AnimatedContent,
                            today = vm.today,
                            filter = vm.filter,
                            onFilter = { vm.filter = it },
                            showPhotos = showPhotos,
                            onShowPhotos = { showPhotos = it },
                            timeline = timeline,
                            grid = grid,
                            onOpen = { vm.openId = it.id },
                            onNew = vm::startNew,
                            onSettings = { vm.inSettings = true },
                        )
                    }
                    Screen.Settings -> {
                        BackHandler(enabled = vm.busy == null) { vm.inSettings = false }
                        SettingsScreen(
                            profile = library?.profile ?: return@AnimatedContent,
                            today = vm.today,
                            lockEnabled = vm.lockEnabled,
                            busy = vm.busy,
                            onProfile = vm::setProfile,
                            onLock = onToggleLock,
                            onBackUp = { saveBackup.launch("Memories ${LocalDate.now()}.zip") },
                            onRestore = { openBackup.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) },
                            onBack = { vm.inSettings = false },
                        )
                    }
                    is Screen.Detail -> DetailScreen(
                        memory = s.memory,
                        onBack = { vm.openId = null },
                        onLove = { vm.toggleLoved(s.memory) },
                        onEdit = { vm.edit(s.memory) },
                        onDelete = { vm.delete(s.memory) },
                    )
                    is Screen.Editor -> EditorScreen(
                        draft = s.draft,
                        original = library?.memories?.find { it.id == s.draft.memory.id },
                        today = vm.today,
                        copying = vm.copying,
                        onChange = vm::update,
                        onDate = vm::setDate,
                        onAddPhotos = { pickPhotos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        onSave = vm::saveDraft,
                        onDiscard = vm::discardDraft,
                    )
                }
            }
        }
    }
}

@Composable
fun LockScreen(onUnlock: () -> Unit) {
    LaunchedEffect(Unit) { onUnlock() }
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Default.Lock, contentDescription = null, tint = C.Rose, modifier = Modifier.size(36.dp))
        Spacer(Modifier.height(16.dp))
        Text("Memories is locked", style = MaterialTheme.typography.headlineSmall, color = C.Ink)
        Spacer(Modifier.height(24.dp))
        Button(onClick = onUnlock) { Text("Unlock") }
    }
}
