package com.example.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.OfflineCommandParser
import com.example.core.VaultCrypto
import com.example.data.model.AssistantMode
import com.example.data.model.AuraLanguage
import com.example.data.model.AuraPersonality
import com.example.data.model.AutomationRoutine
import com.example.data.model.CalendarEvent
import com.example.data.model.ChatMessage
import com.example.data.model.CurrencyQuote
import com.example.data.model.DeviceType
import com.example.data.model.EntryType
import com.example.data.model.ExpenseEntry
import com.example.data.model.MemoryItem
import com.example.data.model.MessageRole
import com.example.data.model.NoteItem
import com.example.data.model.OrbState
import com.example.data.model.PendingAction
import com.example.data.model.QuickContact
import com.example.data.model.SmartDevice
import com.example.data.model.TaskItem
import com.example.data.model.TaskKind
import com.example.data.model.TaskPriority
import com.example.data.model.ThemeMode
import com.example.data.model.UserProfile
import com.example.data.model.WeatherSnapshot
import com.example.data.model.safeEnum
import com.example.data.repository.AuraAiService
import com.example.data.repository.AuraFirestoreRepository
import com.example.data.repository.ExternalApisService
import com.example.system.DeviceController
import com.example.system.VoiceEngine
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.Locale

private const val TAG = "AuraViewModel"

class AuraViewModel(
    private val appContext: Context,
    private val displayNameFallback: String,
    private val repo: AuraFirestoreRepository,
    private val aiService: AuraAiService = AuraAiService(),
    private val apisService: ExternalApisService = ExternalApisService()
) : ViewModel() {

    val deviceController = DeviceController(appContext)

    val voiceEngine = VoiceEngine(
        context = appContext,
        onTranscriptReady = { spoken -> sendMessage(spoken) },
        onVoiceError = { err ->
            _statusBanner.value = err
            if (_orbState.value == OrbState.LISTENING) {
                _orbState.value = OrbState.IDLE
            }
        },
        onSpeakingChanged = { speaking ->
            if (speaking) {
                _orbState.value = OrbState.SPEAKING
            } else if (_orbState.value == OrbState.SPEAKING) {
                _orbState.value = OrbState.IDLE
            }
        }
    )

    private fun <T> safeFlow(flow: kotlinx.coroutines.flow.Flow<T>, default: T): StateFlow<T> =
        flow.catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            Log.e(TAG, "Stream error: ${(fsError ?: error).message}")
            _statusBanner.value = (fsError ?: error).localizedMessage ?: "Cloud sync error."
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), default)

    val profile: StateFlow<UserProfile?> = safeFlow(repo.observeProfile(), null)
    val messages: StateFlow<List<ChatMessage>> = safeFlow(repo.observeMessages(), emptyList())
    val tasks: StateFlow<List<TaskItem>> = safeFlow(repo.observeTasks(), emptyList())
    val notes: StateFlow<List<NoteItem>> = safeFlow(repo.observeNotes(), emptyList())
    val events: StateFlow<List<CalendarEvent>> = safeFlow(repo.observeEvents(), emptyList())
    val expenses: StateFlow<List<ExpenseEntry>> = safeFlow(repo.observeExpenses(), emptyList())
    val memories: StateFlow<List<MemoryItem>> = safeFlow(repo.observeMemories(), emptyList())
    val contacts: StateFlow<List<QuickContact>> = safeFlow(repo.observeContacts(), emptyList())
    val smartDevices: StateFlow<List<SmartDevice>> = safeFlow(repo.observeSmartDevices(), emptyList())
    val routines: StateFlow<List<AutomationRoutine>> = safeFlow(repo.observeRoutines(), emptyList())

    private val _assistantMode = MutableStateFlow(AssistantMode.VOICE)
    val assistantMode: StateFlow<AssistantMode> = _assistantMode.asStateFlow()

    private val _orbState = MutableStateFlow(OrbState.IDLE)
    val orbState: StateFlow<OrbState> = _orbState.asStateFlow()

    private val _streamingReply = MutableStateFlow("")
    val streamingReply: StateFlow<String> = _streamingReply.asStateFlow()

    private val _lastAssistantReply = MutableStateFlow("Hi! Ask me anything in English, हिंदी, or Hinglish.")
    val lastAssistantReply: StateFlow<String> = _lastAssistantReply.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _pendingConfirmation = MutableStateFlow<PendingAction?>(null)
    val pendingConfirmation: StateFlow<PendingAction?> = _pendingConfirmation.asStateFlow()

    private val _recentActionCard = MutableStateFlow<PendingAction?>(null)
    val recentActionCard: StateFlow<PendingAction?> = _recentActionCard.asStateFlow()

    private val _dailyBrief = MutableStateFlow<String?>(null)
    val dailyBrief: StateFlow<String?> = _dailyBrief.asStateFlow()

    private val _briefLoading = MutableStateFlow(false)
    val briefLoading: StateFlow<Boolean> = _briefLoading.asStateFlow()

    private val _weather = MutableStateFlow<WeatherSnapshot?>(null)
    val weather: StateFlow<WeatherSnapshot?> = _weather.asStateFlow()

    private val _weatherLoading = MutableStateFlow(false)
    val weatherLoading: StateFlow<Boolean> = _weatherLoading.asStateFlow()

    private val _currencyResult = MutableStateFlow<Pair<Double, CurrencyQuote>?>(null)
    val currencyResult: StateFlow<Pair<Double, CurrencyQuote>?> = _currencyResult.asStateFlow()

    private val _flashlightOn = MutableStateFlow(false)
    val flashlightOn: StateFlow<Boolean> = _flashlightOn.asStateFlow()

    private val _mediaVolume = MutableStateFlow(deviceController.getMediaVolumePercent())
    val mediaVolume: StateFlow<Int> = _mediaVolume.asStateFlow()

    private val _ringVolume = MutableStateFlow(deviceController.getRingVolumePercent())
    val ringVolume: StateFlow<Int> = _ringVolume.asStateFlow()

    private val _brightness = MutableStateFlow(deviceController.getBrightnessPercent())
    val brightness: StateFlow<Int> = _brightness.asStateFlow()

    // Attachment staging (Photo Picker or Document SAF)
    private val _attachedImage = MutableStateFlow<Bitmap?>(null)
    val attachedImage: StateFlow<Bitmap?> = _attachedImage.asStateFlow()

    private val _attachedFileLabel = MutableStateFlow<String?>(null)
    val attachedFileLabel: StateFlow<String?> = _attachedFileLabel.asStateFlow()
    private var attachedDocText: String? = null
    private var attachedPdfBytes: ByteArray? = null

    // Vault session passcode (kept strictly in memory while unlocked)
    private val _unlockedPasscode = MutableStateFlow<String?>(null)
    val unlockedPasscode: StateFlow<String?> = _unlockedPasscode.asStateFlow()

    private val _themeOverride = MutableStateFlow<ThemeMode?>(null)
    val effectiveTheme: StateFlow<ThemeMode?> = _themeOverride.asStateFlow()

    init {
        viewModelScope.launch {
            repo.ensureProfile(displayNameFallback)
        }
    }

    fun currentLanguage(): AuraLanguage = safeEnum(profile.value?.language, AuraLanguage.AUTO)
    fun currentPersonality(): AuraPersonality = safeEnum(profile.value?.personality, AuraPersonality.CLASSIC)
    fun currentTheme(): ThemeMode = _themeOverride.value ?: safeEnum(profile.value?.themeMode, ThemeMode.DARK)

    fun setAssistantMode(mode: AssistantMode) {
        _assistantMode.value = mode
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun clearActionCard() {
        _recentActionCard.value = null
    }

    fun dismissConfirmation() {
        _pendingConfirmation.value = null
    }

    fun onOrbTapped(hasMicPermission: Boolean, requestMicPermission: () -> Unit) {
        when (_orbState.value) {
            OrbState.SPEAKING -> {
                voiceEngine.stopSpeaking()
                _orbState.value = OrbState.IDLE
            }
            OrbState.LISTENING -> {
                voiceEngine.stopListening()
                _orbState.value = OrbState.IDLE
            }
            OrbState.THINKING -> {
                voiceEngine.stopSpeaking()
            }
            else -> {
                if (hasMicPermission) {
                    _orbState.value = OrbState.LISTENING
                    voiceEngine.startListening(currentLanguage())
                } else {
                    requestMicPermission()
                }
            }
        }
    }

    fun stopSpeaking() {
        voiceEngine.stopSpeaking()
        if (_orbState.value == OrbState.SPEAKING) _orbState.value = OrbState.IDLE
    }

    fun stageImageUri(uri: Uri) {
        viewModelScope.launch {
            val bmp = withContext(Dispatchers.IO) {
                try {
                    appContext.contentResolver.openInputStream(uri)?.use { stream ->
                        val decoded = BitmapFactory.decodeStream(stream) ?: return@withContext null
                        val maxDim = 1024
                        val ratio = minOf(maxDim.toFloat() / decoded.width, maxDim.toFloat() / decoded.height, 1f)
                        if (ratio < 1f) {
                            Bitmap.createScaledBitmap(
                                decoded,
                                (decoded.width * ratio).toInt().coerceAtLeast(1),
                                (decoded.height * ratio).toInt().coerceAtLeast(1),
                                true
                            )
                        } else decoded
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Image decode error: ${e.message}")
                    null
                }
            }
            if (bmp != null) {
                _attachedImage.value = bmp
                _attachedFileLabel.value = "Photo attached"
            } else {
                _statusBanner.value = "Could not load selected image."
            }
        }
    }

    fun stageDocumentUri(uri: Uri, displayName: String, mimeType: String?) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                try {
                    val bytes = appContext.contentResolver.openInputStream(uri)?.use { input ->
                        val out = ByteArrayOutputStream()
                        val buf = ByteArray(8192)
                        var total = 0
                        while (true) {
                            val r = input.read(buf)
                            if (r == -1) break
                            total += r
                            if (total > 12 * 1024 * 1024) break
                            out.write(buf, 0, r)
                        }
                        out.toByteArray()
                    } ?: return@withContext
                    if (mimeType == "application/pdf" || displayName.endsWith(".pdf", ignoreCase = true)) {
                        attachedPdfBytes = bytes
                        attachedDocText = null
                    } else {
                        attachedDocText = String(bytes, Charsets.UTF_8)
                        attachedPdfBytes = null
                    }
                    _attachedFileLabel.value = displayName
                } catch (e: Exception) {
                    _statusBanner.value = "Unable to read document: ${e.localizedMessage}"
                }
            }
        }
    }

    fun clearAttachment() {
        _attachedImage.value = null
        attachedDocText = null
        attachedPdfBytes = null
        _attachedFileLabel.value = null
    }

    fun sendMessage(rawPrompt: String) {
        val text = rawPrompt.trim()
        val hasImg = _attachedImage.value != null
        val hasDoc = attachedDocText != null || attachedPdfBytes != null
        if (text.isEmpty() && !hasImg && !hasDoc) return

        val effectivePrompt = text.ifEmpty {
            if (hasImg) "Analyze this image and describe the key details clearly."
            else "Summarize this document and list the main action items."
        }
        val lang = currentLanguage()
        val personality = currentPersonality()
        val imgSnap = _attachedImage.value
        val docTextSnap = attachedDocText
        val pdfBytesSnap = attachedPdfBytes
        clearAttachment()

        viewModelScope.launch {
            voiceEngine.stopSpeaking()
            repo.addMessage(MessageRole.USER, effectivePrompt, lang, hasAttachment = hasImg || hasDoc)

            // 1. Instant offline command handling when no media attached
            if (!hasImg && !hasDoc) {
                val offline = OfflineCommandParser.parse(effectivePrompt)
                if (offline != null) {
                    _lastAssistantReply.value = offline.reply
                    if (offline.action != null && offline.executeImmediately) {
                        executeActionInternal(offline.action)
                    }
                    repo.addMessage(
                        role = MessageRole.ASSISTANT,
                        text = offline.reply,
                        language = lang,
                        actionSummary = offline.action?.title
                    )
                    if (profile.value?.voiceEnabled != false) {
                        voiceEngine.speak(
                            offline.reply,
                            lang,
                            (profile.value?.speechRate ?: 1.0).toFloat(),
                            (profile.value?.speechPitch ?: 1.0).toFloat()
                        )
                    } else {
                        _orbState.value = OrbState.IDLE
                    }
                    return@launch
                }
            }

            // 2. Gemini AI Logic streaming + structured action check
            _orbState.value = OrbState.THINKING
            _streamingReply.value = ""

            val upcomingSummary = buildAgendaSummary()
            try {
                val reply = aiService.streamReply(
                    userPrompt = effectivePrompt,
                    history = messages.value,
                    displayName = profile.value?.displayName ?: displayNameFallback,
                    language = lang,
                    personality = personality,
                    memories = memories.value,
                    upcomingSummary = upcomingSummary,
                    attachedImage = imgSnap,
                    attachedDocText = docTextSnap,
                    attachedPdfBytes = pdfBytesSnap,
                    onChunk = { partial ->
                        _streamingReply.value = partial
                        if (_orbState.value == OrbState.THINKING) {
                            _orbState.value = OrbState.IDLE
                        }
                    }
                )
                _streamingReply.value = ""
                if (reply.isNotBlank()) {
                    _lastAssistantReply.value = reply
                    val detected = if (!hasImg && !hasDoc) aiService.detectAction(effectivePrompt) else null
                    if (detected != null) {
                        if (detected.sensitive) {
                            _pendingConfirmation.value = detected
                        } else {
                            _recentActionCard.value = detected
                        }
                    }
                    repo.addMessage(
                        role = MessageRole.ASSISTANT,
                        text = reply,
                        language = lang,
                        actionSummary = detected?.title
                    )
                    if (profile.value?.voiceEnabled != false) {
                        voiceEngine.speak(
                            reply,
                            lang,
                            (profile.value?.speechRate ?: 1.0).toFloat(),
                            (profile.value?.speechPitch ?: 1.0).toFloat()
                        )
                    } else {
                        _orbState.value = OrbState.IDLE
                    }
                } else {
                    _orbState.value = OrbState.ERROR
                    _statusBanner.value = "Aura returned an empty response. Please try again."
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI timed out", e)
                _streamingReply.value = ""
                _orbState.value = OrbState.ERROR
                _statusBanner.value = "Request timed out. Please check your connection and try again."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI generation failed", e)
                _streamingReply.value = ""
                _orbState.value = OrbState.ERROR
                _statusBanner.value = e.localizedMessage ?: "AI request failed. Please try again."
            }
        }
    }

    fun confirmAndExecuteAction(action: PendingAction) {
        _pendingConfirmation.value = null
        _recentActionCard.value = null
        viewModelScope.launch { executeActionInternal(action) }
    }

    private suspend fun executeActionInternal(action: PendingAction) {
        when (action) {
            is PendingAction.Call -> {
                deviceController.openDialer(action.phone)
                    .onFailure { _statusBanner.value = it.message }
            }
            is PendingAction.Sms -> {
                deviceController.draftSms(action.recipient, action.message)
                    .onFailure { _statusBanner.value = it.message }
            }
            is PendingAction.WhatsApp -> {
                deviceController.openWhatsAppDraft(action.phoneOrLabel, action.message)
                    .onFailure { _statusBanner.value = it.message }
            }
            is PendingAction.CreateTask -> {
                repo.addTask(action.taskTitle, null, action.kind, action.priority, action.dueAtMillis)
                    .onSuccess {
                        if (action.kind == TaskKind.REMINDER && action.dueAtMillis != null) {
                            deviceController.scheduleReminderNotification(
                                action.taskTitle,
                                "Reminder from Aura",
                                action.dueAtMillis
                            )
                        }
                        _statusBanner.value = "Saved ${action.kind.label.lowercase()}: ${action.taskTitle}"
                    }
                    .onFailure { _statusBanner.value = it.localizedMessage }
            }
            is PendingAction.CreateExpense -> {
                repo.addExpense(action.label, action.amount, action.currency, action.category, action.entryType)
                    .onSuccess { _statusBanner.value = "Logged ${action.currency} ${action.amount} for ${action.label}" }
                    .onFailure { _statusBanner.value = it.localizedMessage }
            }
            is PendingAction.CreateNote -> {
                repo.addNote(action.noteTitle, action.content, action.category, locked = false)
                    .onSuccess { _statusBanner.value = "Saved note: ${action.noteTitle}" }
                    .onFailure { _statusBanner.value = it.localizedMessage }
            }
            is PendingAction.SaveMemory -> {
                repo.addMemory(action.key, action.value, action.category)
                    .onSuccess { _statusBanner.value = "Aura remembered: ${action.key}" }
                    .onFailure { _statusBanner.value = it.localizedMessage }
            }
            is PendingAction.SetAlarm -> {
                deviceController.setAlarm(action.hour, action.minute, action.label)
                    .onFailure { _statusBanner.value = it.message }
            }
            is PendingAction.SetTimer -> {
                deviceController.setTimer(action.seconds, action.label)
                    .onFailure { _statusBanner.value = it.message }
            }
            is PendingAction.ToggleFlashlight -> {
                deviceController.setFlashlight(action.on)
                    .onSuccess { _flashlightOn.value = it }
                    .onFailure { _statusBanner.value = it.message }
            }
            is PendingAction.SetVolume -> {
                deviceController.setMediaVolumePercent(action.percent)
                    .onSuccess { _mediaVolume.value = it }
                    .onFailure { _statusBanner.value = it.message }
            }
            is PendingAction.OpenApp -> {
                deviceController.openAppByName(action.appName)
                    .onFailure { _statusBanner.value = it.message }
            }
            is PendingAction.OpenMaps -> {
                deviceController.openMaps(action.query, action.navigate)
                    .onFailure { _statusBanner.value = it.message }
            }
            is PendingAction.ControlSmartDevice -> {
                val match = smartDevices.value.firstOrNull {
                    it.name.contains(action.deviceName, ignoreCase = true) ||
                        it.room.contains(action.deviceName, ignoreCase = true)
                }
                if (match != null) {
                    repo.updateSmartDevice(match.id, action.powerOn, (action.level ?: match.level.toInt()).toLong())
                    _statusBanner.value = "${match.name} set to ${if (action.powerOn) "ON" else "OFF"} (Cloud Hub)."
                } else {
                    _statusBanner.value = "No smart device named \"${action.deviceName}\" yet. Add it in Controls."
                }
            }
            is PendingAction.SwitchTheme -> updateTheme(action.mode)
        }
    }

    // ---- Planner / Notes / Vault / Events / Expenses ----

    fun addTask(title: String, notes: String?, kind: TaskKind, priority: TaskPriority, dueAtMillis: Long?) {
        viewModelScope.launch {
            repo.addTask(title, notes, kind, priority, dueAtMillis)
                .onSuccess {
                    if (dueAtMillis != null && kind != TaskKind.TASK) {
                        deviceController.scheduleReminderNotification(title, notes ?: "Scheduled by Aura", dueAtMillis)
                    }
                    _statusBanner.value = "${kind.label} added"
                }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun toggleTask(item: TaskItem) {
        viewModelScope.launch { repo.toggleTaskCompleted(item.id, !item.completed) }
    }

    fun deleteItem(collection: String, id: String) {
        viewModelScope.launch { repo.deleteDoc(collection, id) }
    }

    fun addNote(title: String, content: String, category: String, lockInVault: Boolean) {
        viewModelScope.launch {
            if (lockInVault) {
                val passcode = _unlockedPasscode.value
                val salt = profile.value?.vaultSalt
                if (passcode.isNullOrEmpty() || salt.isNullOrEmpty()) {
                    _statusBanner.value = "Unlock your Private Vault first to add an encrypted note."
                    return@launch
                }
                val enc = withContext(Dispatchers.Default) { VaultCrypto.encrypt(content, passcode, salt) }
                repo.addNote(title, enc.ciphertextBase64, "Vault", locked = true, ivBase64 = enc.ivBase64)
                    .onSuccess { _statusBanner.value = "Encrypted note saved to vault." }
                    .onFailure { _statusBanner.value = it.localizedMessage }
            } else {
                repo.addNote(title, content, category, locked = false)
                    .onSuccess { _statusBanner.value = "Note saved." }
                    .onFailure { _statusBanner.value = it.localizedMessage }
            }
        }
    }

    fun setupVaultPasscode(passcode: String) {
        if (passcode.length < 4) {
            _statusBanner.value = "Passcode must be at least 4 characters."
            return
        }
        viewModelScope.launch {
            val verifier = withContext(Dispatchers.Default) { VaultCrypto.createVerifier(passcode) }
            repo.updateProfilePreferences(
                mapOf("vaultHash" to verifier.hashBase64, "vaultSalt" to verifier.saltBase64)
            ).onSuccess {
                _unlockedPasscode.value = passcode
                _statusBanner.value = "Private Vault created & unlocked."
            }.onFailure {
                _statusBanner.value = it.localizedMessage
            }
        }
    }

    fun unlockVault(passcode: String): Boolean {
        val hash = profile.value?.vaultHash ?: return false
        val salt = profile.value?.vaultSalt ?: return false
        val ok = VaultCrypto.verifyPasscode(passcode, hash, salt)
        if (ok) {
            _unlockedPasscode.value = passcode
            _statusBanner.value = "Vault unlocked."
        } else {
            _statusBanner.value = "Incorrect vault passcode."
        }
        return ok
    }

    fun lockVault() {
        _unlockedPasscode.value = null
    }

    fun decryptNoteContent(note: NoteItem): String? {
        if (!note.locked) return note.content
        val passcode = _unlockedPasscode.value ?: return null
        val salt = profile.value?.vaultSalt ?: return null
        val iv = note.iv ?: return null
        return VaultCrypto.decrypt(note.content, iv, passcode, salt).getOrNull()
    }

    fun addEvent(title: String, description: String?, location: String?, startMillis: Long, endMillis: Long, exportToSystem: Boolean) {
        viewModelScope.launch {
            repo.addEvent(title, description, location, startMillis, endMillis)
                .onSuccess {
                    if (exportToSystem) {
                        deviceController.exportCalendarEvent(title, description, location, startMillis, endMillis)
                    }
                    _statusBanner.value = "Event scheduled."
                }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun addExpense(title: String, amount: Double, currency: String, category: String, entryType: EntryType) {
        viewModelScope.launch {
            repo.addExpense(title, amount, currency, category, entryType)
                .onSuccess { _statusBanner.value = "${entryType.label} logged." }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    // ---- Memories / Contacts / Smart Home / Routines ----

    fun addMemory(key: String, value: String, category: String) {
        viewModelScope.launch {
            repo.addMemory(key, value, category)
                .onSuccess { _statusBanner.value = "Memory saved." }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun updateMemory(id: String, key: String, value: String, category: String) {
        viewModelScope.launch {
            repo.updateMemory(id, key, value, category)
                .onSuccess { _statusBanner.value = "Memory updated." }
        }
    }

    fun addContact(name: String, phone: String, relationship: String, emergency: Boolean) {
        viewModelScope.launch {
            repo.addContact(name, phone, relationship, emergency)
                .onSuccess { _statusBanner.value = "Contact saved." }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun addSmartDevice(name: String, room: String, type: DeviceType) {
        viewModelScope.launch {
            repo.addSmartDevice(name, room, type)
                .onSuccess { _statusBanner.value = "Added $name to Smart Hub." }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun toggleSmartDevice(device: SmartDevice) {
        viewModelScope.launch {
            repo.updateSmartDevice(device.id, !device.powerOn, device.level)
        }
    }

    fun updateSmartDeviceLevel(device: SmartDevice, level: Int) {
        viewModelScope.launch {
            repo.updateSmartDevice(device.id, device.powerOn, level.toLong())
        }
    }

    fun addRoutine(name: String, triggerPhrase: String, scheduleLabel: String, actions: List<String>) {
        viewModelScope.launch {
            repo.addRoutine(name, triggerPhrase, scheduleLabel, actions)
                .onSuccess { _statusBanner.value = "Routine created." }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun toggleRoutine(routine: AutomationRoutine) {
        viewModelScope.launch { repo.toggleRoutine(routine.id, !routine.enabled) }
    }

    fun runRoutine(routine: AutomationRoutine) {
        viewModelScope.launch {
            var summary = mutableListOf<String>()
            routine.actions.forEach { step ->
                when (step) {
                    "LIGHTS_ON" -> {
                        smartDevices.value.filter { it.deviceType == DeviceType.LIGHT.name }.forEach {
                            repo.updateSmartDevice(it.id, true, 90L)
                        }
                        summary.add("Lights on")
                    }
                    "LIGHTS_OFF" -> {
                        smartDevices.value.filter { it.deviceType == DeviceType.LIGHT.name }.forEach {
                            repo.updateSmartDevice(it.id, false, 0L)
                        }
                        summary.add("Lights off")
                    }
                    "VOLUME_70" -> {
                        setMediaVolume(70)
                        summary.add("Volume 70%")
                    }
                    "VOLUME_MUTE" -> {
                        setMediaVolume(0)
                        summary.add("Muted media")
                    }
                    "FLASHLIGHT_ON" -> {
                        toggleFlashlight(true)
                        summary.add("Flashlight on")
                    }
                    "FLASHLIGHT_OFF" -> {
                        toggleFlashlight(false)
                        summary.add("Flashlight off")
                    }
                    "DAILY_BRIEF" -> {
                        generateDailyBrief()
                        summary.add("Generated daily brief")
                    }
                }
            }
            _statusBanner.value = "Ran \"${routine.name}\": ${summary.joinToString(", ").ifEmpty { "Ready" }}"
        }
    }

    // ---- Hardware Controls ----

    fun toggleFlashlight(on: Boolean) {
        deviceController.setFlashlight(on)
            .onSuccess { _flashlightOn.value = it }
            .onFailure { _statusBanner.value = it.message }
    }

    fun setMediaVolume(percent: Int) {
        deviceController.setMediaVolumePercent(percent)
            .onSuccess { _mediaVolume.value = it }
            .onFailure { _statusBanner.value = it.message }
    }

    fun setRingVolume(percent: Int) {
        deviceController.setRingVolumePercent(percent)
            .onSuccess { _ringVolume.value = it }
            .onFailure { _statusBanner.value = it.message }
    }

    fun setBrightness(percent: Int) {
        deviceController.setBrightnessPercent(percent)
            .onSuccess { _brightness.value = it }
            .onFailure { _statusBanner.value = it.message }
    }

    // ---- Preferences ----

    fun updateLanguage(language: AuraLanguage) {
        viewModelScope.launch { repo.updateProfilePreferences(mapOf("language" to language.name)) }
    }

    fun updatePersonality(personality: AuraPersonality) {
        viewModelScope.launch { repo.updateProfilePreferences(mapOf("personality" to personality.name)) }
    }

    fun updateTheme(mode: ThemeMode) {
        _themeOverride.value = mode
        viewModelScope.launch { repo.updateProfilePreferences(mapOf("themeMode" to mode.name)) }
    }

    fun updateVoiceSettings(enabled: Boolean, rate: Float, pitch: Float) {
        viewModelScope.launch {
            repo.updateProfilePreferences(
                mapOf(
                    "voiceEnabled" to enabled,
                    "speechRate" to rate.toDouble().coerceIn(0.5, 2.0),
                    "speechPitch" to pitch.toDouble().coerceIn(0.5, 2.0)
                )
            )
        }
    }

    fun clearConversation() {
        viewModelScope.launch {
            repo.clearMessages()
                .onSuccess {
                    _lastAssistantReply.value = "Conversation cleared. Ready whenever you are."
                    _statusBanner.value = "Chat history deleted."
                }
        }
    }

    // ---- Brief, Weather & Currency ----

    fun generateDailyBrief() {
        viewModelScope.launch {
            _briefLoading.value = true
            try {
                val pending = tasks.value.filter { !it.completed }
                val totalExp = expenses.value.filter { it.entryType == EntryType.EXPENSE.name }.sumOf { it.amount }
                val brief = aiService.generateDailyBrief(
                    displayName = profile.value?.displayName ?: displayNameFallback,
                    language = currentLanguage(),
                    tasksCount = pending.size,
                    upcomingTitles = pending.take(4).map { it.title },
                    expenseToday = totalExp
                )
                _dailyBrief.value = brief
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _statusBanner.value = e.localizedMessage ?: "Could not generate daily brief."
            } finally {
                _briefLoading.value = false
            }
        }
    }

    fun loadWeatherByCity(city: String) {
        if (city.isBlank()) return
        viewModelScope.launch {
            _weatherLoading.value = true
            apisService.fetchWeatherByCity(city)
                .onSuccess { _weather.value = it }
                .onFailure { _statusBanner.value = it.message ?: "Weather unavailable." }
            _weatherLoading.value = false
        }
    }

    fun loadWeatherFromLocation() {
        val loc = deviceController.getLastKnownCoarseLocation()
        if (loc == null) {
            _statusBanner.value = "No cached location yet. Search a city or enable location services."
            return
        }
        viewModelScope.launch {
            _weatherLoading.value = true
            apisService.fetchWeatherByCoords(loc.latitude, loc.longitude, "Near You")
                .onSuccess { _weather.value = it }
                .onFailure { _statusBanner.value = it.message ?: "Weather unavailable." }
            _weatherLoading.value = false
        }
    }

    fun convertCurrency(from: String, to: String, amountText: String) {
        val amount = amountText.toDoubleOrNull() ?: return
        viewModelScope.launch {
            apisService.convertCurrency(from, to, amount)
                .onSuccess { _currencyResult.value = it }
                .onFailure { _statusBanner.value = it.message ?: "Live currency rates unavailable offline." }
        }
    }

    private fun buildAgendaSummary(): String {
        val pendingTasks = tasks.value.filter { !it.completed }.take(5).map { it.title }
        val upcomingEvents = events.value.take(3).map { it.title }
        return buildString {
            append("Pending tasks: ")
            append(if (pendingTasks.isEmpty()) "none" else pendingTasks.joinToString(", "))
            append(". Upcoming events: ")
            append(if (upcomingEvents.isEmpty()) "none" else upcomingEvents.joinToString(", "))
        }
    }

    override fun onCleared() {
        voiceEngine.release()
        super.onCleared()
    }
}
