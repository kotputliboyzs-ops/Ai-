package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.Brightness6
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Chat
import androidx.compose.material.icons.outlined.CurrencyExchange
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FlashlightOff
import androidx.compose.material.icons.outlined.FlashlightOn
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Emergency
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.OfflineCommandParser
import com.example.data.model.AutomationRoutine
import com.example.data.model.DeviceType
import com.example.data.model.PendingAction
import com.example.data.model.QuickContact
import com.example.data.model.SmartDevice
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.GlassCard
import com.example.ui.components.HonestNoticeBanner
import com.example.ui.components.SectionHeader
import com.example.ui.theme.CoralError
import com.example.ui.theme.EmeraldOk
import com.example.viewmodel.AuraViewModel
import java.util.Locale

private val CONTROL_TABS = listOf("Device", "Comms & SOS", "Smart Home", "Routines", "Tools")

@Composable
fun ControlsHubScreen(viewModel: AuraViewModel) {
    var selectedTab by remember { mutableIntStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(6.dp))
        SectionHeader(
            title = "Controls & Tools",
            subtitle = "Phone settings, emergency contacts, smart home, routines & utilities"
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CONTROL_TABS.forEachIndexed { idx, label ->
                FilterChip(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    label = { Text(label) },
                    modifier = Modifier.testTag("controls_tab_$idx")
                )
            }
        }

        when (selectedTab) {
            0 -> DeviceControlsTab(viewModel)
            1 -> CommsAndSosTab(viewModel)
            2 -> SmartHomeTab(viewModel)
            3 -> RoutinesTab(viewModel)
            4 -> ToolsTab(viewModel)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeviceControlsTab(viewModel: AuraViewModel) {
    val flashlightOn by viewModel.flashlightOn.collectAsStateWithLifecycle()
    val mediaVol by viewModel.mediaVolume.collectAsStateWithLifecycle()
    val ringVol by viewModel.ringVolume.collectAsStateWithLifecycle()
    val brightness by viewModel.brightness.collectAsStateWithLifecycle()
    val canWriteBrightness = viewModel.deviceController.canWriteBrightness()
    val flashSupported = viewModel.deviceController.isFlashlightSupported()

    var alarmHour by remember { mutableStateOf("7") }
    var alarmMin by remember { mutableStateOf("0") }
    var timerMins by remember { mutableStateOf("5") }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        item {
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(
                            imageVector = if (flashlightOn) Icons.Outlined.FlashlightOn else Icons.Outlined.FlashlightOff,
                            contentDescription = null,
                            tint = if (flashlightOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Column {
                            Text("Flashlight / Torch", style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (flashSupported) (if (flashlightOn) "On" else "Off") else "No flash hardware detected",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = flashlightOn,
                        enabled = flashSupported,
                        onCheckedChange = { viewModel.toggleFlashlight(it) },
                        modifier = Modifier.testTag("flashlight_switch")
                    )
                }
            }
        }

        item {
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.VolumeUp, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Volume Controls", style = MaterialTheme.typography.titleSmall)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text("Media Volume: $mediaVol%", style = MaterialTheme.typography.bodySmall)
                Slider(
                    value = mediaVol.toFloat(),
                    onValueChange = { viewModel.setMediaVolume(it.toInt()) },
                    valueRange = 0f..100f
                )
                Text("Ringer Volume: $ringVol%", style = MaterialTheme.typography.bodySmall)
                Slider(
                    value = ringVol.toFloat(),
                    onValueChange = { viewModel.setRingVolume(it.toInt()) },
                    valueRange = 0f..100f
                )
            }
        }

        item {
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.Brightness6, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Screen Brightness", style = MaterialTheme.typography.titleSmall)
                }
                if (canWriteBrightness) {
                    Text("$brightness%", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = brightness.toFloat(),
                        onValueChange = { viewModel.setBrightness(it.toInt()) },
                        valueRange = 5f..100f
                    )
                } else {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "Android requires explicit \"Modify system settings\" access before Aura can adjust brightness.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(onClick = { viewModel.deviceController.openWriteSettingsPermission() }) {
                        Text("Grant Brightness Access")
                    }
                }
            }
        }

        item {
            HonestNoticeBanner("Android 10+ restricts apps from silently toggling Wi-Fi or Bluetooth in the background. Use these quick links to open system panels.")
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { viewModel.deviceController.openWifiPanel() },
                    modifier = Modifier.weight(1f).testTag("open_wifi_panel_button")
                ) {
                    Icon(Icons.Outlined.Wifi, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Wi-Fi Panel")
                }
                OutlinedButton(
                    onClick = { viewModel.deviceController.openBluetoothSettings() },
                    modifier = Modifier.weight(1f).testTag("open_bt_settings_button")
                ) {
                    Icon(Icons.Outlined.Bluetooth, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Bluetooth")
                }
            }
        }

        item {
            GlassCard {
                Text("Quick Alarm & Timer", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = alarmHour,
                        onValueChange = { alarmHour = it.filter(Char::isDigit).take(2) },
                        label = { Text("Hr") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = alarmMin,
                        onValueChange = { alarmMin = it.filter(Char::isDigit).take(2) },
                        label = { Text("Min") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = {
                        viewModel.deviceController.setAlarm(
                            alarmHour.toIntOrNull() ?: 7,
                            alarmMin.toIntOrNull() ?: 0,
                            "Aura Alarm"
                        )
                    }) {
                        Icon(Icons.Outlined.Alarm, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Alarm")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = timerMins,
                        onValueChange = { timerMins = it.filter(Char::isDigit).take(3) },
                        label = { Text("Minutes") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = {
                        val secs = (timerMins.toIntOrNull()?.coerceAtLeast(1) ?: 5) * 60
                        viewModel.deviceController.setTimer(secs, "Aura Timer")
                    }) {
                        Icon(Icons.Outlined.Timer, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Start")
                    }
                }
            }
        }

        item {
            GlassCard {
                Text("Launch Apps", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("Camera", "WhatsApp", "Maps", "Calendar", "Calculator", "Clock", "Phone", "Messages", "Browser", "Settings").forEach { app ->
                        OutlinedButton(onClick = { viewModel.confirmAndExecuteAction(PendingAction.OpenApp(app)) }) {
                            Text(app)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommsAndSosTab(viewModel: AuraViewModel) {
    val contacts by viewModel.contacts.collectAsStateWithLifecycle()
    var showAdd by remember { mutableStateOf(false) }
    var draftPhone by remember { mutableStateOf("") }
    var draftMsg by remember { mutableStateOf("") }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        item {
            GlassCard {
                Text("Quick Call / Message Draft", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Aura always opens your native app and asks confirmation before sending.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = draftPhone,
                    onValueChange = { draftPhone = it },
                    label = { Text("Phone number") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = draftMsg,
                    onValueChange = { draftMsg = it },
                    label = { Text("Message text") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { viewModel.confirmAndExecuteAction(PendingAction.Call(draftPhone.ifBlank { "Dialer" }, draftPhone)) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Call")
                    }
                    OutlinedButton(
                        onClick = { viewModel.confirmAndExecuteAction(PendingAction.Sms(draftPhone, draftMsg)) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.Sms, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("SMS")
                    }
                    Button(
                        onClick = { viewModel.confirmAndExecuteAction(PendingAction.WhatsApp(draftPhone, draftMsg)) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("WA")
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Emergency & Quick Contacts", style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = { showAdd = true }, modifier = Modifier.testTag("add_contact_button")) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("Add")
                }
            }
        }

        if (contacts.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Rounded.Emergency,
                    title = "No saved contacts",
                    subtitle = "Add family or emergency contacts for one-tap dialer and WhatsApp shortcuts."
                )
            }
        } else {
            items(contacts, key = { it.id }) { c ->
                ContactRowCard(
                    contact = c,
                    onCall = { viewModel.confirmAndExecuteAction(PendingAction.Call(c.name, c.phone)) },
                    onWhatsApp = { viewModel.confirmAndExecuteAction(PendingAction.WhatsApp(c.phone, "Hi ${c.name}, ")) },
                    onDelete = { viewModel.deleteItem("contacts", c.id) }
                )
            }
        }
    }

    if (showAdd) {
        var name by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var relation by remember { mutableStateOf("Family") }
        var isSos by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("Add Quick Contact") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("Phone number") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true
                    )
                    OutlinedTextField(value = relation, onValueChange = { relation = it }, label = { Text("Relationship") }, singleLine = true)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Emergency SOS contact")
                        Switch(checked = isSos, onCheckedChange = { isSos = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addContact(name, phone, relation, isSos)
                        showAdd = false
                    },
                    enabled = name.isNotBlank() && phone.length >= 3
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun ContactRowCard(
    contact: QuickContact,
    onCall: () -> Unit,
    onWhatsApp: () -> Unit,
    onDelete: () -> Unit
) {
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (contact.emergency) {
                        Icon(Icons.Rounded.Emergency, contentDescription = "SOS", tint = CoralError, modifier = Modifier.size(16.dp))
                    }
                    Text(contact.name, style = MaterialTheme.typography.titleSmall)
                }
                Text("${contact.relationship} • ${contact.phone}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onCall) { Icon(Icons.Outlined.Call, contentDescription = "Dial contact", tint = EmeraldOk) }
            IconButton(onClick = onWhatsApp) { Icon(Icons.Outlined.Chat, contentDescription = "WhatsApp contact", tint = MaterialTheme.colorScheme.primary) }
            IconButton(onClick = onDelete) { Icon(Icons.Outlined.Delete, contentDescription = "Delete contact", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

@Composable
private fun SmartHomeTab(viewModel: AuraViewModel) {
    val devices by viewModel.smartDevices.collectAsStateWithLifecycle()
    var showAdd by remember { mutableStateOf(false) }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        item {
            HonestNoticeBanner("Smart home states sync with your cloud hub. Connect Matter, Google Home, or vendor OAuth APIs to control physical appliances.")
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Synced Devices", style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = { showAdd = true }, modifier = Modifier.testTag("add_device_button")) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("Add Device")
                }
            }
        }
        if (devices.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Outlined.Home,
                    title = "No smart devices added",
                    subtitle = "Add lights, AC, fans, or smart plugs to manage scenes and voice routines."
                )
            }
        } else {
            items(devices, key = { it.id }) { dev ->
                SmartDeviceCard(
                    device = dev,
                    onToggle = { viewModel.toggleSmartDevice(dev) },
                    onLevelChange = { viewModel.updateSmartDeviceLevel(dev, it) },
                    onDelete = { viewModel.deleteItem("smartDevices", dev.id) }
                )
            }
        }
    }

    if (showAdd) {
        var name by remember { mutableStateOf("") }
        var room by remember { mutableStateOf("Living Room") }
        var type by remember { mutableStateOf(DeviceType.LIGHT) }

        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("Add Smart Device") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Device name") }, singleLine = true)
                    OutlinedTextField(value = room, onValueChange = { room = it }, label = { Text("Room") }, singleLine = true)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DeviceType.entries.forEach { t ->
                            FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t.label) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.addSmartDevice(name, room, type)
                    showAdd = false
                }, enabled = name.isNotBlank()) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun SmartDeviceCard(
    device: SmartDevice,
    onToggle: () -> Unit,
    onLevelChange: (Int) -> Unit,
    onDelete: () -> Unit
) {
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.weight(1f)) {
                Text(device.name, style = MaterialTheme.typography.titleSmall)
                Text("${device.room} • ${device.deviceType}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = device.powerOn, onCheckedChange = { onToggle() })
            IconButton(onClick = onDelete) { Icon(Icons.Outlined.Delete, contentDescription = "Delete device", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        if (device.powerOn) {
            Text("Level: ${device.level}%", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            Slider(
                value = device.level.toFloat(),
                onValueChange = { onLevelChange(it.toInt()) },
                valueRange = 0f..100f
            )
        }
    }
}

@Composable
private fun RoutinesTab(viewModel: AuraViewModel) {
    val routines by viewModel.routines.collectAsStateWithLifecycle()
    var showAdd by remember { mutableStateOf(false) }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Voice Automations", style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = { showAdd = true }, modifier = Modifier.testTag("add_routine_button")) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("New Routine")
                }
            }
        }
        item {
            GlassCard {
                Text("Quick Preset Routines", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            viewModel.runRoutine(
                                AutomationRoutine(name = "Morning Boost", actions = listOf("DAILY_BRIEF", "LIGHTS_ON", "VOLUME_70"))
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Morning") }
                    OutlinedButton(
                        onClick = {
                            viewModel.runRoutine(
                                AutomationRoutine(name = "Night Quiet", actions = listOf("LIGHTS_OFF", "VOLUME_MUTE", "FLASHLIGHT_OFF"))
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Night Mode") }
                }
            }
        }
        items(routines, key = { it.id }) { r ->
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(r.name, style = MaterialTheme.typography.titleSmall)
                        Text("\"${r.triggerPhrase}\" • ${r.scheduleLabel}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Steps: ${r.actions.joinToString(", ")}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = { viewModel.runRoutine(r) }) {
                        Icon(Icons.Outlined.PlayArrow, contentDescription = "Run routine", tint = EmeraldOk)
                    }
                    IconButton(onClick = { viewModel.deleteItem("routines", r.id) }) {
                        Icon(Icons.Outlined.Delete, contentDescription = "Delete routine", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }

    if (showAdd) {
        var name by remember { mutableStateOf("") }
        var phrase by remember { mutableStateOf("") }
        var schedule by remember { mutableStateOf("Manual") }
        val selectedSteps = remember { mutableStateListOf("DAILY_BRIEF") }
        val allSteps = listOf("DAILY_BRIEF", "LIGHTS_ON", "LIGHTS_OFF", "VOLUME_70", "VOLUME_MUTE", "FLASHLIGHT_ON", "FLASHLIGHT_OFF")

        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("Create Automation") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Routine name") }, singleLine = true)
                    OutlinedTextField(value = phrase, onValueChange = { phrase = it }, label = { Text("Voice trigger phrase") }, singleLine = true)
                    OutlinedTextField(value = schedule, onValueChange = { schedule = it }, label = { Text("Schedule label") }, singleLine = true)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        allSteps.forEach { step ->
                            val picked = step in selectedSteps
                            FilterChip(
                                selected = picked,
                                onClick = { if (picked) selectedSteps.remove(step) else selectedSteps.add(step) },
                                label = { Text(step.replace('_', ' ')) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addRoutine(name, phrase, schedule, selectedSteps.toList())
                        showAdd = false
                    },
                    enabled = name.isNotBlank() && phrase.isNotBlank() && selectedSteps.isNotEmpty()
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun ToolsTab(viewModel: AuraViewModel) {
    val context = LocalContext.current
    val weather by viewModel.weather.collectAsStateWithLifecycle()
    val weatherLoading by viewModel.weatherLoading.collectAsStateWithLifecycle()
    val currencyRes by viewModel.currencyResult.collectAsStateWithLifecycle()

    var calcInput by remember { mutableStateOf("") }
    var calcResult by remember { mutableStateOf("Result appears here") }
    var cityInput by remember { mutableStateOf("Jaipur") }
    var mapsQuery by remember { mutableStateOf("") }
    var fxAmount by remember { mutableStateOf("100") }
    var fxFrom by remember { mutableStateOf("USD") }
    var fxTo by remember { mutableStateOf("INR") }

    val locPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.loadWeatherFromLocation()
    }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        // Weather
        item {
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.WbSunny, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Live Weather (Open-Meteo)", style = MaterialTheme.typography.titleSmall)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = cityInput, onValueChange = { cityInput = it }, label = { Text("City") }, singleLine = true, modifier = Modifier.weight(1f))
                    Button(onClick = { viewModel.loadWeatherByCity(cityInput) }, enabled = !weatherLoading) {
                        if (weatherLoading) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        else Text("Check")
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedButton(onClick = {
                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                    if (granted) viewModel.loadWeatherFromLocation()
                    else locPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                }) {
                    Icon(Icons.Outlined.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Use Approximate Location")
                }
                weather?.let { w ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("${w.city}: ${w.temperatureC}°C • ${w.condition}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                    Text("Feels like ${w.feelsLikeC}°C • Humidity ${w.humidityPercent}% • Wind ${w.windKmh} km/h", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        // Maps & Navigation
        item {
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                    Text("Navigation & Nearby Places", style = MaterialTheme.typography.titleSmall)
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(value = mapsQuery, onValueChange = { mapsQuery = it }, label = { Text("Place, address, or \"coffee near me\"") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { viewModel.deviceController.openMaps(mapsQuery.ifBlank { "nearby services" }, false) }, modifier = Modifier.weight(1f)) {
                        Text("Search Maps")
                    }
                    Button(onClick = { viewModel.deviceController.openMaps(mapsQuery.ifBlank { "nearest hospital" }, true) }, modifier = Modifier.weight(1f)) {
                        Text("Directions")
                    }
                }
            }
        }

        // Offline Calculator
        item {
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.Calculate, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Offline Calculator", style = MaterialTheme.typography.titleSmall)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = calcInput,
                        onValueChange = { calcInput = it },
                        label = { Text("e.g. (240 + 60) * 1.18") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = {
                        val res = OfflineCommandParser.evaluateExpression(calcInput)
                        calcResult = if (res != null && res.isFinite()) {
                            "= " + String.format(Locale.getDefault(), "%.4f", res).trimEnd('0').trimEnd('.')
                        } else "Invalid expression"
                    }) { Text("=") }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(calcResult, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            }
        }

        // Live Currency Converter
        item {
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.CurrencyExchange, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                    Text("Currency Converter (Live ECB Rates)", style = MaterialTheme.typography.titleSmall)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = fxAmount,
                        onValueChange = { fxAmount = it },
                        label = { Text("Amount") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1.3f)
                    )
                    OutlinedTextField(value = fxFrom, onValueChange = { fxFrom = it.uppercase().take(3) }, label = { Text("From") }, singleLine = true, modifier = Modifier.weight(0.9f))
                    OutlinedTextField(value = fxTo, onValueChange = { fxTo = it.uppercase().take(3) }, label = { Text("To") }, singleLine = true, modifier = Modifier.weight(0.9f))
                }
                Spacer(modifier = Modifier.height(8.dp))
                Button(onClick = { viewModel.convertCurrency(fxFrom, fxTo, fxAmount) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Convert")
                }
                currencyRes?.let { (converted, quote) ->
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "$fxAmount ${quote.base} = ${String.format(Locale.getDefault(), "%.2f", converted)} ${quote.target} (Rate ${String.format(Locale.getDefault(), "%.4f", quote.rate)} • ${quote.date})",
                        style = MaterialTheme.typography.bodyMedium,
                        color = EmeraldOk
                    )
                }
            }
        }
    }
}
