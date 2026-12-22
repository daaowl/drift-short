package com.localshorts.memories.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.localshorts.memories.Profile
import com.localshorts.memories.full
import java.time.LocalDate

@Composable
fun SettingsScreen(
    profile: Profile,
    today: LocalDate,
    lockEnabled: Boolean,
    busy: String?,
    onProfile: ((Profile) -> Profile) -> Unit,
    onLock: (Boolean) -> Unit,
    onBackUp: () -> Unit,
    onRestore: () -> Unit,
    onBack: () -> Unit,
) {
    var pickDate by remember { mutableStateOf(false) }
    // Typed locally and saved in the background: echoing each letter through the disk would make the cursor jump
    var name by rememberSaveable { mutableStateOf(profile.name) }
    // A restored backup can fill in a name that was blank
    LaunchedEffect(busy) { if (busy == null && name.isBlank()) name = profile.name }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, enabled = busy == null) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = C.Ink) }
            Text("Settings", style = MaterialTheme.typography.titleLarge, color = C.Ink, modifier = Modifier.padding(start = 4.dp))
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Label("You two")
            Field(name, "Their name", singleLine = true) { typed ->
                name = typed
                onProfile { it.copy(name = typed.trim()) }
            }
            DateRow("Together since", profile.since?.full() ?: "Set date") { pickDate = true }

            Label("Privacy")
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.Card)
                    .toggleable(lockEnabled, role = Role.Switch, onValueChange = onLock).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("App lock", style = MaterialTheme.typography.titleSmall, color = C.Ink)
                    Text("Ask for your fingerprint, face, or screen lock", style = MaterialTheme.typography.bodySmall, color = C.Mute)
                }
                Switch(checked = lockEnabled, onCheckedChange = null)
            }

            Label("Backup")
            if (busy != null) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 3.dp)
                    Text(busy, style = MaterialTheme.typography.titleSmall, color = C.Ink, modifier = Modifier.padding(start = 14.dp))
                }
            } else {
                Action("Save a backup", "One zip with every memory and photo. It isn't encrypted, so keep it somewhere private.", onBackUp)
                Action("Restore a backup", "Adds what's in the zip to what's already here", onRestore)
            }
            Text(
                "Everything stays on this phone. Uninstalling the app or losing the phone erases it unless you have a backup.",
                style = MaterialTheme.typography.bodySmall, color = C.Mute, modifier = Modifier.padding(4.dp),
            )
        }
    }
    if (pickDate) {
        DateDialog(profile.since ?: today, today, onPick = { date -> onProfile { it.copy(since = date) }; pickDate = false }, onDismiss = { pickDate = false })
    }
}

@Composable
private fun Label(text: String) =
    Text(text, style = MaterialTheme.typography.titleMedium, color = C.Ink, modifier = Modifier.padding(start = 4.dp, top = 12.dp))

@Composable
private fun Action(title: String, body: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.Card).clickable(onClick = onClick).padding(16.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = C.Ink)
        Text(body, style = MaterialTheme.typography.bodySmall, color = C.Mute)
    }
}
