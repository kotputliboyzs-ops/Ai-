package com.example.data.repository

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.AuraLanguage
import com.example.data.model.AuraPersonality
import com.example.data.model.ChatMessage
import com.example.data.model.EntryType
import com.example.data.model.MemoryItem
import com.example.data.model.MessageRole
import com.example.data.model.PendingAction
import com.example.data.model.TaskKind
import com.example.data.model.TaskPriority
import com.example.data.model.safeEnum
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAG = "AuraAiService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

data class ParsedAssistantResult(
    val reply: String,
    val suggestedAction: PendingAction? = null
)

class AuraAiService {

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase(Locale.ROOT)
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back to $FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model transient error; falling back to $FALLBACK_MODEL", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private fun buildSystemPrompt(
        displayName: String,
        language: AuraLanguage,
        personality: AuraPersonality,
        memories: List<MemoryItem>,
        upcomingSummary: String
    ): Content {
        val now = SimpleDateFormat("EEEE, d MMMM yyyy HH:mm", Locale.getDefault()).format(Date())
        val memoryBlock = if (memories.isEmpty()) {
            "No saved personal memories yet."
        } else {
            memories.take(20).joinToString("\n") { "- ${it.memoryKey}: ${it.memoryValue}" }
        }
        return content("system") {
            text(
                """
                You are Aura, a next-generation personal AI voice assistant inspired by Apple Siri.
                User's name: $displayName
                Current local date/time: $now
                Language preference: ${language.promptHint}
                Personality style: ${personality.instruction}
                
                Personal memories the user approved:
                $memoryBlock
                
                Current agenda snapshot:
                $upcomingSummary
                
                Guidelines:
                - You can naturally understand English, Hindi (Devanagari), and Hinglish (Roman Hindi+English).
                - Keep voice-friendly responses crisp, clear, and avoid excessive markdown symbols when replying casually.
                - Be honest: never claim to access live private data you don't have, never pretend a physical smart-home device toggled unless the app action runs, and never claim real-time web browsing beyond your built-in knowledge.
                - When drafting emails, applications, translations, or summaries, make them polished and immediately usable.
                """.trimIndent()
            )
        }
    }

    private fun chatModel(modelName: String, level: ThinkingLevel, systemPrompt: Content): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = systemPrompt,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig { thinkingLevel = level }
            }
        )

    // Structured action classifier (ultra-fast on gemini-3.5-flash-lite)
    private val actionSchema = Schema.obj(
        properties = mapOf(
            "actionType" to Schema.enumeration(
                listOf(
                    "NONE", "CREATE_TASK", "CREATE_REMINDER", "CREATE_BIRTHDAY",
                    "LOG_EXPENSE", "LOG_INCOME", "CREATE_NOTE", "SAVE_MEMORY",
                    "CALL", "SMS", "WHATSAPP", "SET_ALARM", "SET_TIMER",
                    "FLASHLIGHT_ON", "FLASHLIGHT_OFF", "OPEN_MAPS", "OPEN_APP", "SMART_DEVICE"
                ),
                description = "The best matching assistant action if the user explicitly asks to execute an action, otherwise NONE."
            ),
            "title" to Schema.string(description = "Primary title, contact name, app name, device name, or memory key", nullable = true),
            "detail" to Schema.string(description = "Message body, note content, memory value, or map query", nullable = true),
            "amount" to Schema.double(description = "Numeric amount for expense/income, or volume percent, or timer seconds", nullable = true),
            "category" to Schema.string(description = "Expense/note/memory category", nullable = true),
            "currency" to Schema.string(description = "Currency code like INR or USD", nullable = true),
            "hour" to Schema.integer(description = "Alarm hour 0..23", nullable = true),
            "minute" to Schema.integer(description = "Alarm minute 0..59", nullable = true),
            "powerOn" to Schema.boolean(description = "Power state for smart device", nullable = true)
        ),
        optionalProperties = listOf("title", "detail", "amount", "category", "currency", "hour", "minute", "powerOn")
    )

    private val actionClassifierModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = actionSchema
                maxOutputTokens = 1024
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            }
        )
    }

    suspend fun streamReply(
        userPrompt: String,
        history: List<ChatMessage>,
        displayName: String,
        language: AuraLanguage,
        personality: AuraPersonality,
        memories: List<MemoryItem>,
        upcomingSummary: String,
        attachedImage: Bitmap? = null,
        attachedDocText: String? = null,
        attachedPdfBytes: ByteArray? = null,
        onChunk: (String) -> Unit
    ): String {
        val systemPrompt = buildSystemPrompt(displayName, language, personality, memories, upcomingSummary)
        val primary = chatModel(PRIMARY_MODEL, ThinkingLevel.LOW, systemPrompt)
        val fallback = chatModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, systemPrompt)

        val sdkHistory = history.takeLast(14).map { msg ->
            val role = if (msg.role == MessageRole.ASSISTANT.name) "model" else "user"
            content(role) { text(msg.text) }
        }

        val combinedPrompt = content("user") {
            if (attachedImage != null) {
                image(attachedImage)
            }
            if (attachedPdfBytes != null) {
                inlineData(attachedPdfBytes, "application/pdf")
            }
            if (!attachedDocText.isNullOrBlank()) {
                text("Attached document content:\n${attachedDocText.take(24_000)}\n\n")
            }
            text(userPrompt)
        }

        return runWithFallback(primary, fallback) { model ->
            val buffer = StringBuilder()
            if (attachedImage == null && attachedPdfBytes == null && attachedDocText.isNullOrBlank()) {
                val chat = model.startChat(history = sdkHistory)
                chat.sendMessageStream(userPrompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        onChunk(buffer.toString())
                    }
                }
            } else {
                model.generateContentStream(combinedPrompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        onChunk(buffer.toString())
                    }
                }
            }
            buffer.toString()
        }
    }

    /**
     * Classifies whether the user's natural language utterance (EN/HI/Hinglish) requests a device
     * or personal-assistant action, returning a PendingAction ready for execution or user confirmation.
     */
    suspend fun detectAction(userPrompt: String): PendingAction? {
        return try {
            val buffer = StringBuilder()
            withTimeout(12_000L) {
                actionClassifierModel.generateContentStream(
                    "Classify if this user command requests an explicit personal assistant action. Return NONE for general questions.\nCommand: $userPrompt"
                ).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
            }
            val raw = buffer.toString()
            if (raw.isBlank()) return null
            val json = JSONObject(raw)
            val type = json.optString("actionType", "NONE")
            val title = json.optString("title", "").trim()
            val detail = json.optString("detail", "").trim()
            val amount = json.optDouble("amount", Double.NaN)
            val category = json.optString("category", "General").ifBlank { "General" }
            val currency = json.optString("currency", "INR").ifBlank { "INR" }

            when (type) {
                "CREATE_TASK" -> if (title.isNotEmpty()) PendingAction.CreateTask(title, TaskKind.TASK, TaskPriority.MEDIUM, null) else null
                "CREATE_REMINDER" -> if (title.isNotEmpty()) PendingAction.CreateTask(title, TaskKind.REMINDER, TaskPriority.HIGH, System.currentTimeMillis() + 3_600_000L) else null
                "CREATE_BIRTHDAY" -> if (title.isNotEmpty()) PendingAction.CreateTask(title, TaskKind.BIRTHDAY, TaskPriority.HIGH, null) else null
                "LOG_EXPENSE" -> if (title.isNotEmpty() && !amount.isNaN() && amount > 0) PendingAction.CreateExpense(title, amount, currency, category, EntryType.EXPENSE) else null
                "LOG_INCOME" -> if (title.isNotEmpty() && !amount.isNaN() && amount > 0) PendingAction.CreateExpense(title, amount, currency, category, EntryType.INCOME) else null
                "CREATE_NOTE" -> if (title.isNotEmpty() || detail.isNotEmpty()) PendingAction.CreateNote(title.ifEmpty { "Quick Note" }, detail.ifEmpty { title }, category) else null
                "SAVE_MEMORY" -> if (title.isNotEmpty() && detail.isNotEmpty()) PendingAction.SaveMemory(title, detail, category) else null
                "CALL" -> if (title.isNotEmpty()) PendingAction.Call(title, detail.ifEmpty { title }) else null
                "SMS" -> if (title.isNotEmpty()) PendingAction.Sms(title, detail) else null
                "WHATSAPP" -> if (title.isNotEmpty()) PendingAction.WhatsApp(title, detail) else null
                "SET_ALARM" -> {
                    val h = json.optInt("hour", -1)
                    val m = json.optInt("minute", 0)
                    if (h in 0..23 && m in 0..59) PendingAction.SetAlarm(h, m, title.ifEmpty { "Aura Alarm" }) else null
                }
                "SET_TIMER" -> {
                    val secs = if (!amount.isNaN() && amount > 0) amount.toInt() else 60
                    PendingAction.SetTimer(secs, title.ifEmpty { "Aura Timer" })
                }
                "FLASHLIGHT_ON" -> PendingAction.ToggleFlashlight(true)
                "FLASHLIGHT_OFF" -> PendingAction.ToggleFlashlight(false)
                "OPEN_MAPS" -> if (detail.isNotEmpty() || title.isNotEmpty()) PendingAction.OpenMaps(detail.ifEmpty { title }, true) else null
                "OPEN_APP" -> if (title.isNotEmpty()) PendingAction.OpenApp(title) else null
                "SMART_DEVICE" -> if (title.isNotEmpty()) PendingAction.ControlSmartDevice(title, json.optBoolean("powerOn", true), null) else null
                else -> null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Action classification skipped: ${e.message}")
            null
        }
    }

    suspend fun generateDailyBrief(
        displayName: String,
        language: AuraLanguage,
        tasksCount: Int,
        upcomingTitles: List<String>,
        expenseToday: Double
    ): String {
        val systemPrompt = content("system") {
            text("You are Aura. Write a crisp, motivating 3-sentence daily briefing. ${language.promptHint}")
        }
        val primary = chatModel(PRIMARY_MODEL, ThinkingLevel.LOW, systemPrompt)
        val fallback = chatModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, systemPrompt)
        val prompt = "Create a short daily brief for $displayName. Pending tasks/reminders: $tasksCount. Top items: ${upcomingTitles.joinToString(", ").ifEmpty { "clear schedule" }}. Recent logged expenses total: INR ${expenseToday.toInt()}."
        return runWithFallback(primary, fallback) { model ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { buf.append(it.text.orEmpty()) }
            buf.toString().ifBlank { "Your schedule is clear today. Ready whenever you need me!" }
        }
    }
}
