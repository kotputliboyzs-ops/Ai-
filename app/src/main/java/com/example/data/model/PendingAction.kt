package com.example.data.model

sealed class PendingAction(
    val title: String,
    val description: String,
    val sensitive: Boolean
) {
    data class Call(val name: String, val phone: String) : PendingAction(
        title = "Open Dialer for $name",
        description = "Launch phone dialer with $phone. You confirm the call inside the Phone app.",
        sensitive = true
    )

    data class Sms(val recipient: String, val message: String) : PendingAction(
        title = "Draft SMS to $recipient",
        description = message,
        sensitive = true
    )

    data class WhatsApp(val phoneOrLabel: String, val message: String) : PendingAction(
        title = "Open WhatsApp Draft",
        description = "To $phoneOrLabel: \"$message\"",
        sensitive = true
    )

    data class CreateTask(
        val taskTitle: String,
        val kind: TaskKind,
        val priority: TaskPriority,
        val dueAtMillis: Long?
    ) : PendingAction(
        title = "Add ${kind.label}",
        description = taskTitle,
        sensitive = false
    )

    data class CreateExpense(
        val label: String,
        val amount: Double,
        val currency: String,
        val category: String,
        val entryType: EntryType
    ) : PendingAction(
        title = "Log ${entryType.label}",
        description = "$label — $currency $amount ($category)",
        sensitive = false
    )

    data class CreateNote(
        val noteTitle: String,
        val content: String,
        val category: String
    ) : PendingAction(
        title = "Save Note",
        description = noteTitle,
        sensitive = false
    )

    data class SaveMemory(
        val key: String,
        val value: String,
        val category: String
    ) : PendingAction(
        title = "Remember Preference",
        description = "$key: $value",
        sensitive = true
    )

    data class SetAlarm(val hour: Int, val minute: Int, val label: String) : PendingAction(
        title = "Set Alarm",
        description = String.format("%02d:%02d — %s", hour, minute, label),
        sensitive = false
    )

    data class SetTimer(val seconds: Int, val label: String) : PendingAction(
        title = "Start Timer",
        description = "$label (${seconds}s)",
        sensitive = false
    )

    data class ToggleFlashlight(val on: Boolean) : PendingAction(
        title = if (on) "Turn Flashlight On" else "Turn Flashlight Off",
        description = "Toggle device rear torch",
        sensitive = false
    )

    data class SetVolume(val percent: Int) : PendingAction(
        title = "Set Media Volume",
        description = "$percent%",
        sensitive = false
    )

    data class OpenApp(val appName: String) : PendingAction(
        title = "Open $appName",
        description = "Launch $appName via Android intent",
        sensitive = false
    )

    data class OpenMaps(val query: String, val navigate: Boolean) : PendingAction(
        title = if (navigate) "Navigate in Maps" else "Search Maps",
        description = query,
        sensitive = false
    )

    data class ControlSmartDevice(val deviceName: String, val powerOn: Boolean, val level: Int?) : PendingAction(
        title = "${if (powerOn) "Turn On" else "Turn Off"} $deviceName",
        description = if (level != null) "Set level to $level%" else "Update smart home hub state",
        sensitive = false
    )

    data class SwitchTheme(val mode: ThemeMode) : PendingAction(
        title = "Switch Theme",
        description = "Change appearance to ${mode.label}",
        sensitive = false
    )
}

data class WeatherSnapshot(
    val city: String,
    val temperatureC: Double,
    val feelsLikeC: Double,
    val humidityPercent: Int,
    val windKmh: Double,
    val condition: String,
    val isLive: Boolean = true
)

data class CurrencyQuote(
    val base: String,
    val target: String,
    val rate: Double,
    val date: String,
    val isLive: Boolean = true
)

data class CapturedNotification(
    val id: String,
    val appName: String,
    val title: String,
    val text: String,
    val timestampMillis: Long
)
