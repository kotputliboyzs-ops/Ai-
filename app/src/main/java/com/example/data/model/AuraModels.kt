package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AuraLanguage(val label: String, val speechLocale: String, val promptHint: String) {
    AUTO("Auto", "en-IN", "Mirror the user's language naturally (English, Hindi in Devanagari, or Hinglish in Roman script)."),
    ENGLISH("English", "en-IN", "Respond in clear, natural English."),
    HINDI("हिंदी", "hi-IN", "Respond primarily in natural Hindi using Devanagari script."),
    HINGLISH("Hinglish", "en-IN", "Respond in warm, natural Hinglish (Hindi mixed with English in Roman script).")
}

enum class AuraPersonality(val label: String, val subtitle: String, val instruction: String) {
    CLASSIC("Aura Classic", "Calm, poised & Siri-like", "Be poised, warm, crisp, and effortlessly intelligent like a flagship personal voice assistant."),
    FRIENDLY("Dost Mode", "Warm, upbeat & relatable", "Be friendly, encouraging, slightly conversational, and supportive like a smart best friend."),
    EXECUTIVE("Executive", "Strategic & structured", "Be analytical, structured, proactive, and optimized for busy professionals."),
    CONCISE("Minimal", "Ultra-short voice answers", "Give ultra-concise 1-2 sentence answers ideal for quick hands-free voice playback.")
}

enum class ThemeMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System")
}

enum class OrbState {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    ERROR
}

enum class AssistantMode {
    VOICE,
    CHAT
}

enum class MessageRole {
    USER,
    ASSISTANT,
    SYSTEM
}

enum class TaskKind(val label: String) {
    TASK("Task"),
    REMINDER("Reminder"),
    BIRTHDAY("Birthday")
}

enum class TaskPriority(val label: String) {
    LOW("Low"),
    MEDIUM("Medium"),
    HIGH("High")
}

enum class EntryType(val label: String) {
    EXPENSE("Expense"),
    INCOME("Income")
}

enum class DeviceType(val label: String) {
    LIGHT("Light"),
    AC("AC"),
    FAN("Fan"),
    PLUG("Smart Plug"),
    LOCK("Smart Lock"),
    THERMOSTAT("Thermostat")
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

inline fun <reified T : Enum<T>> safeEnum(raw: String?, default: T): T =
    enumValues<T>().firstOrNull { it.name == raw } ?: default

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Friend",
    val language: String = AuraLanguage.AUTO.name,
    val personality: String = AuraPersonality.CLASSIC.name,
    val themeMode: String = ThemeMode.DARK.name,
    val speechRate: Double = 1.0,
    val speechPitch: Double = 1.0,
    val voiceEnabled: Boolean = true,
    val vaultHash: String? = null,
    val vaultSalt: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = MessageRole.USER.name,
    val text: String = "",
    val language: String = AuraLanguage.AUTO.name,
    val actionSummary: String? = null,
    val hasAttachment: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TaskItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val notes: String? = null,
    val kind: String = TaskKind.TASK.name,
    val priority: String = TaskPriority.MEDIUM.name,
    val completed: Boolean = false,
    val dueAtMillis: Long? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class NoteItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val content: String = "",
    val category: String = "General",
    val locked: Boolean = false,
    val iv: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CalendarEvent(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val description: String? = null,
    val location: String? = null,
    val startMillis: Long = 0L,
    val endMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ExpenseEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val amount: Double = 0.0,
    val currency: String = "INR",
    val category: String = "General",
    val entryType: String = EntryType.EXPENSE.name,
    val occurredAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MemoryItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val memoryKey: String = "",
    val memoryValue: String = "",
    val category: String = "Preference",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class QuickContact(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val phone: String = "",
    val relationship: String = "Family",
    val emergency: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SmartDevice(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val room: String = "Living Room",
    val deviceType: String = DeviceType.LIGHT.name,
    val powerOn: Boolean = false,
    val level: Long = 75L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AutomationRoutine(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val triggerPhrase: String = "",
    val scheduleLabel: String = "Manual",
    val actions: List<String> = emptyList(),
    val enabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
