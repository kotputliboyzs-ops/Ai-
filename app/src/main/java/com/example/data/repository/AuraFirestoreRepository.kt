package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.model.AuraLanguage
import com.example.data.model.AuraPersonality
import com.example.data.model.AutomationRoutine
import com.example.data.model.CalendarEvent
import com.example.data.model.ChatMessage
import com.example.data.model.DeviceType
import com.example.data.model.EntryType
import com.example.data.model.ExpenseEntry
import com.example.data.model.MemoryItem
import com.example.data.model.MessageRole
import com.example.data.model.NoteItem
import com.example.data.model.QuickContact
import com.example.data.model.SmartDevice
import com.example.data.model.TaskItem
import com.example.data.model.TaskKind
import com.example.data.model.TaskPriority
import com.example.data.model.ThemeMode
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class AuraFirestoreRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google before accessing Aura data.")

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    private inline fun <reified T : Any> observeSubcollection(
        collectionName: String,
        orderField: String = "createdAt",
        direction: Query.Direction = Query.Direction.DESCENDING,
        limit: Long = 100L
    ): Flow<List<T>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/$collectionName"
        emitAll(
            userDoc(uid).collection(collectionName)
                .orderBy(orderField, direction)
                .limit(limit)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(T::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    // ---- User Profile ----

    fun observeProfile(): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        val path = "users/$uid"
        emitAll(
            userDoc(uid).snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureProfile(displayName: String): Result<Unit> {
        var path = "users/unknown"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid)
            path = ref.path
            val snap = ref.get().await()
            if (!snap.exists()) {
                val safeName = displayName.trim().ifBlank { "Friend" }.take(80)
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "language" to AuraLanguage.AUTO.name,
                    "personality" to AuraPersonality.CLASSIC.name,
                    "themeMode" to ThemeMode.DARK.name,
                    "speechRate" to 1.0,
                    "speechPitch" to 1.0,
                    "voiceEnabled" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProfilePreferences(updates: Map<String, Any>): Result<Unit> {
        var path = "users/unknown"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid)
            path = ref.path
            val allowed = setOf(
                "displayName", "language", "personality", "themeMode",
                "speechRate", "speechPitch", "voiceEnabled", "vaultHash", "vaultSalt"
            )
            val safeUpdates = updates.filterKeys { it in allowed }.toMutableMap()
            safeUpdates["updatedAt"] = FieldValue.serverTimestamp()
            ref.update(safeUpdates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // ---- Messages ----

    fun observeMessages(): Flow<List<ChatMessage>> =
        observeSubcollection("messages", "createdAt", Query.Direction.ASCENDING, 150L)

    suspend fun addMessage(
        role: MessageRole,
        text: String,
        language: AuraLanguage,
        actionSummary: String? = null,
        hasAttachment: Boolean = false
    ): Result<String> {
        var path = "users/unknown/messages"
        return try {
            val uid = requireUserId()
            val docRef = userDoc(uid).collection("messages").document()
            path = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "role" to role.name,
                "text" to text.trim().ifBlank { "(empty)" }.take(16000),
                "language" to language.name,
                "actionSummary" to actionSummary?.take(500),
                "hasAttachment" to hasAttachment,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun clearMessages(): Result<Unit> {
        var path = "users/unknown/messages"
        return try {
            val uid = requireUserId()
            path = "users/$uid/messages"
            val snap = userDoc(uid).collection("messages").get().await()
            if (!snap.isEmpty) {
                snap.documents.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // ---- Tasks / Reminders / Birthdays ----

    fun observeTasks(): Flow<List<TaskItem>> = observeSubcollection("tasks")

    suspend fun addTask(
        title: String,
        notes: String?,
        kind: TaskKind,
        priority: TaskPriority,
        dueAtMillis: Long?
    ): Result<Unit> {
        var path = "users/unknown/tasks"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(200)
            require(cleanTitle.isNotEmpty()) { "Title cannot be empty" }
            val ref = userDoc(uid).collection("tasks").document()
            path = ref.path
            val payload = mapOf(
                "userId" to uid,
                "title" to cleanTitle,
                "notes" to notes?.trim()?.takeIf { it.isNotEmpty() }?.take(1000),
                "kind" to kind.name,
                "priority" to priority.name,
                "completed" to false,
                "dueAtMillis" to dueAtMillis?.takeIf { it >= 0L },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleTaskCompleted(taskId: String, completed: Boolean): Result<Unit> =
        updateDoc("tasks", taskId, mapOf("completed" to completed))

    suspend fun deleteDoc(collectionName: String, docId: String): Result<Unit> {
        var path = "users/unknown/$collectionName/$docId"
        return try {
            val uid = requireUserId()
            require(docId.isNotBlank())
            val ref = userDoc(uid).collection(collectionName).document(docId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private suspend fun updateDoc(collectionName: String, docId: String, fields: Map<String, Any>): Result<Unit> {
        var path = "users/unknown/$collectionName/$docId"
        return try {
            val uid = requireUserId()
            require(docId.isNotBlank())
            val ref = userDoc(uid).collection(collectionName).document(docId)
            path = ref.path
            val payload = fields.toMutableMap().apply { put("updatedAt", FieldValue.serverTimestamp()) }
            ref.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // ---- Notes & Encrypted Vault ----

    fun observeNotes(): Flow<List<NoteItem>> = observeSubcollection("notes")

    suspend fun addNote(
        title: String,
        content: String,
        category: String,
        locked: Boolean,
        ivBase64: String? = null
    ): Result<Unit> {
        var path = "users/unknown/notes"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(200)
            require(cleanTitle.isNotEmpty()) { "Note title cannot be empty" }
            val ref = userDoc(uid).collection("notes").document()
            path = ref.path
            val payload = mapOf(
                "userId" to uid,
                "title" to cleanTitle,
                "content" to content.take(20000),
                "category" to category.trim().ifBlank { "General" }.take(50),
                "locked" to locked,
                "iv" to ivBase64?.take(200),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // ---- Calendar Events ----

    fun observeEvents(): Flow<List<CalendarEvent>> =
        observeSubcollection("events", "startMillis", Query.Direction.ASCENDING, 100L)

    suspend fun addEvent(
        title: String,
        description: String?,
        location: String?,
        startMillis: Long,
        endMillis: Long
    ): Result<Unit> {
        var path = "users/unknown/events"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(200)
            require(cleanTitle.isNotEmpty())
            val safeStart = startMillis.coerceAtLeast(0L)
            val safeEnd = endMillis.coerceAtLeast(safeStart)
            val ref = userDoc(uid).collection("events").document()
            path = ref.path
            val payload = mapOf(
                "userId" to uid,
                "title" to cleanTitle,
                "description" to description?.trim()?.takeIf { it.isNotEmpty() }?.take(1000),
                "location" to location?.trim()?.takeIf { it.isNotEmpty() }?.take(200),
                "startMillis" to safeStart,
                "endMillis" to safeEnd,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // ---- Expenses ----

    fun observeExpenses(): Flow<List<ExpenseEntry>> =
        observeSubcollection("expenses", "occurredAtMillis", Query.Direction.DESCENDING, 150L)

    suspend fun addExpense(
        title: String,
        amount: Double,
        currency: String,
        category: String,
        entryType: EntryType,
        occurredAtMillis: Long = System.currentTimeMillis()
    ): Result<Unit> {
        var path = "users/unknown/expenses"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(160)
            require(cleanTitle.isNotEmpty() && amount >= 0.0 && amount <= 100_000_000.0)
            val ref = userDoc(uid).collection("expenses").document()
            path = ref.path
            val payload = mapOf(
                "userId" to uid,
                "title" to cleanTitle,
                "amount" to amount,
                "currency" to currency.trim().ifBlank { "INR" }.take(10),
                "category" to category.trim().ifBlank { "General" }.take(60),
                "entryType" to entryType.name,
                "occurredAtMillis" to occurredAtMillis.coerceAtLeast(0L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // ---- AI Memories ----

    fun observeMemories(): Flow<List<MemoryItem>> = observeSubcollection("memories")

    suspend fun addMemory(key: String, value: String, category: String): Result<Unit> {
        var path = "users/unknown/memories"
        return try {
            val uid = requireUserId()
            val cleanKey = key.trim().take(80)
            val cleanVal = value.trim().take(500)
            require(cleanKey.isNotEmpty() && cleanVal.isNotEmpty())
            val ref = userDoc(uid).collection("memories").document()
            path = ref.path
            val payload = mapOf(
                "userId" to uid,
                "memoryKey" to cleanKey,
                "memoryValue" to cleanVal,
                "category" to category.trim().ifBlank { "Preference" }.take(60),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMemory(memoryId: String, key: String, value: String, category: String): Result<Unit> =
        updateDoc(
            "memories",
            memoryId,
            mapOf(
                "memoryKey" to key.trim().take(80),
                "memoryValue" to value.trim().take(500),
                "category" to category.trim().ifBlank { "Preference" }.take(60)
            )
        )

    // ---- Quick & Emergency Contacts ----

    fun observeContacts(): Flow<List<QuickContact>> = observeSubcollection("contacts")

    suspend fun addContact(
        name: String,
        phone: String,
        relationship: String,
        emergency: Boolean
    ): Result<Unit> {
        var path = "users/unknown/contacts"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(100)
            val cleanPhone = phone.trim().take(30)
            require(cleanName.isNotEmpty() && cleanPhone.length >= 3)
            val ref = userDoc(uid).collection("contacts").document()
            path = ref.path
            val payload = mapOf(
                "userId" to uid,
                "name" to cleanName,
                "phone" to cleanPhone,
                "relationship" to relationship.trim().ifBlank { "Contact" }.take(60),
                "emergency" to emergency,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // ---- Smart Home Devices ----

    fun observeSmartDevices(): Flow<List<SmartDevice>> = observeSubcollection("smartDevices")

    suspend fun addSmartDevice(
        name: String,
        room: String,
        deviceType: DeviceType,
        powerOn: Boolean = false,
        level: Long = 75L
    ): Result<Unit> {
        var path = "users/unknown/smartDevices"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(100)
            require(cleanName.isNotEmpty())
            val ref = userDoc(uid).collection("smartDevices").document()
            path = ref.path
            val payload = mapOf(
                "userId" to uid,
                "name" to cleanName,
                "room" to room.trim().ifBlank { "Living Room" }.take(60),
                "deviceType" to deviceType.name,
                "powerOn" to powerOn,
                "level" to level.coerceIn(0L, 100L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateSmartDevice(deviceId: String, powerOn: Boolean, level: Long): Result<Unit> =
        updateDoc("smartDevices", deviceId, mapOf("powerOn" to powerOn, "level" to level.coerceIn(0L, 100L)))

    // ---- Automation Routines ----

    fun observeRoutines(): Flow<List<AutomationRoutine>> = observeSubcollection("routines")

    suspend fun addRoutine(
        name: String,
        triggerPhrase: String,
        scheduleLabel: String,
        actions: List<String>
    ): Result<Unit> {
        var path = "users/unknown/routines"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(100)
            val cleanTrigger = triggerPhrase.trim().take(120)
            require(cleanName.isNotEmpty() && cleanTrigger.isNotEmpty())
            val ref = userDoc(uid).collection("routines").document()
            path = ref.path
            val payload = mapOf(
                "userId" to uid,
                "name" to cleanName,
                "triggerPhrase" to cleanTrigger,
                "scheduleLabel" to scheduleLabel.trim().ifBlank { "Manual" }.take(80),
                "actions" to actions.take(12),
                "enabled" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleRoutine(routineId: String, enabled: Boolean): Result<Unit> =
        updateDoc("routines", routineId, mapOf("enabled" to enabled))
}
