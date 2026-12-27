package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AuraLanguage
import com.example.data.model.AuraPersonality
import com.example.data.model.ThemeMode
import com.example.data.model.safeEnum
import com.example.system.AuraNotificationListenerService
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.GlassCard
import com.example.ui.components.HonestNoticeBanner
import com.example.ui.components.SectionHeader
import com.example.ui.theme.EmeraldOk
import com.example.viewmodel.AuraViewModel

@Composable
fun MemorySettingsScreen(
    viewModel: AuraViewModel,
    userEmail: String?,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val notifications by AuraNotificationListenerService.notifications.collectAsStateWithLifecycle()
    val themeOverride by viewModel.effectiveTheme.collectAsStateWithLifecycle()

    val currentLang = safeEnum(profile?.language, AuraLanguage.AUTO)
    val currentPersona = safeEnum(profile?.personality, AuraPersonality.CLASSIC)
    val currentTheme = themeOverride ?: safeEnum(profile?.themeMode, ThemeMode.DARK)
    val voiceEnabled = profile?.voiceEnabled ?: true
    var rate by remember(profile?.speechRate) { mutableFloatStateOf((profile?.speechRate ?: 1.0).toFloat()) }
    var pitch by remember(profile?.speechPitch) { mutableFloatStateOf((profile?.speechPitch ?: 1.0).toFloat()) }
    var showAddMemory by remember { mutableStateOf(false) }

    val micGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    val locGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    val notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    } else true
    val listenerEnabled = viewModel.deviceController.isNotificationListenerEnabled()

    val reqNotifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val reqMicLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 6.dp, bottom = 28.dp)
    ) {
        item {
            SectionHeader(
                title = "Memory & Privacy",
                subtitle = userEmail ?: "Personalize Aura and control permissions"
            )
        }

        // Theme, Personality & Voice
        item {
            GlassCard {
                Text("Appearance & Personality", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = currentTheme == mode,
                            onClick = { viewModel.updateTheme(mode) },
                            label = { Text(mode.label) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AuraPersonality.entries.forEach { p ->
                        FilterChip(
                            selected = currentPersona == p,
                            onClick = { viewModel.updatePersonality(p) },
                            label = { Text(p.label) }
                        )
                    }
                }
                Text(currentPersona.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                Spacer(modifier = Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Spoken Voice Replies (TTS)", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = voiceEnabled, onCheckedChange = { viewModel.updateVoiceSettings(it, rate, pitch) })
                }
                Text("Speech Rate: ${String.format("%.1fx", rate)}", style = MaterialTheme.typography.bodySmall)
                Slider(
                    value = rate,
                    onValueChange = { rate = it },
                    onValueChangeFinished = { viewModel.updateVoiceSettings(voiceEnabled, rate, pitch) },
                    valueRange = 0.6f..1.8f
                )
                Text("Voice Pitch: ${String.format("%.1fx", pitch)}", style = MaterialTheme.typography.bodySmall)
                Slider(
                    value = pitch,
                    onValueChange = { pitch = it },
                    onValueChangeFinished = { viewModel.updateVoiceSettings(voiceEnabled, rate, pitch) },
                    valueRange = 0.6f..1.5f
                )
                OutlinedButton(
                    onClick = {
                        viewModel.voiceEngine.speak(
                            if (currentLang == AuraLanguage.HINDI) "नमस्ते, मैं ऑरा हूँ। आपकी मदद के लिए तैयार।" else "Hi, I'm Aura. Ready to help whenever you need me.",
                            currentLang,
                            rate,
                            pitch
                        )
                    }
                ) {
                    Icon(Icons.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Test Voice")
                }
            }
        }

        // User-Approved AI Memory
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Aura Memory (${memories.size})", style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = { showAddMemory = true }, modifier = Modifier.testTag("add_memory_button")) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("Add")
                }
            }
        }

        if (memories.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Outlined.Psychology,
                    title = "No saved memories",
                    subtitle = "Tell Aura \"Remember my favorite coffee is iced americano\" or add preferences here."
                )
            }
        } else {
            items(memories, key = { it.id }) { mem ->
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(mem.memoryKey, style = MaterialTheme.typography.titleSmall)
                            Text(mem.memoryValue, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(mem.category, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(onClick = { viewModel.deleteItem("memories", mem.id) }) {
                            Icon(Icons.Outlined.Delete, contentDescription = "Delete memory", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        // Privacy & Permissions
        item {
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Permissions & Privacy", style = MaterialTheme.typography.titleSmall)
                }
                Spacer(modifier = Modifier.height(8.dp))
                PermissionStatusRow("Microphone (Voice)", micGranted) {
                    reqMicLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
                PermissionStatusRow("Notifications (Reminders)", notifGranted) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        reqNotifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
                PermissionStatusRow("Approx. Location (Weather)", locGranted, null)
                PermissionStatusRow("Notification Reader", listenerEnabled) {
                    viewModel.deviceController.openNotificationListenerSettings()
                }
                if (!listenerEnabled) {
                    Spacer(modifier = Modifier.height(6.dp))
                    HonestNoticeBanner("Notification access is optional and off by default. Aura never reads notifications unless you explicitly enable it in Android Settings.")
                } else if (notifications.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Recent Notifications (${notifications.size})", style = MaterialTheme.typography.labelLarge)
                        TextButton(onClick = { AuraNotificationListenerService.clear() }) { Text("Clear") }
                    }
                    notifications.take(5).forEach { n ->
                        Row(modifier = Modifier.padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Outlined.Notifications, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.secondary)
                            Text("${n.appName}: ${n.title} — ${n.text}", style = MaterialTheme.typography.bodySmall, maxLines = 2)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                HonestNoticeBanner("Offline ready: time, date, math, flashlight, volume, alarms, timers, and app launches work without internet.")
            }
        }

        item {
            OutlinedButton(
                onClick = onSignOut,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("sign_out_button")
            ) {
                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Sign Out")
            }
        }
    }

    if (showAddMemory) {
        var key by remember { mutableStateOf("") }
        var value by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("Preference") }

        AlertDialog(
            onDismissRequest = { showAddMemory = false },
            title = { Text("Add Aura Memory") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = key, onValueChange = { key = it }, label = { Text("Topic (e.g. Coffee)") }, singleLine = true)
                    OutlinedTextField(value = value, onValueChange = { value = it }, label = { Text("What should Aura remember?") })
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.addMemory(key, value, category)
                    showAddMemory = false
                }, enabled = key.isNotBlank() && value.isNotBlank()) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddMemory = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun PermissionStatusRow(
    label: String,
    granted: Boolean,
    onAction: (() -> Unit)?
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        if (granted) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = "Granted", tint = EmeraldOk, modifier = Modifier.size(18.dp))
                Text("Active", style = MaterialTheme.typography.labelSmall, color = EmeraldOk)
            }
        } else if (onAction != null) {
            TextButton(onClick = onAction) { Text("Enable") }
        } else {
            Text("Not granted", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
