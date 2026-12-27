package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Cake
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.CalendarEvent
import com.example.data.model.EntryType
import com.example.data.model.ExpenseEntry
import com.example.data.model.NoteItem
import com.example.data.model.TaskItem
import com.example.data.model.TaskKind
import com.example.data.model.TaskPriority
import com.example.data.model.safeEnum
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.GlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.EmeraldOk
import com.example.viewmodel.AuraViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val LIFE_TABS = listOf("Today", "Tasks", "Notes & Vault", "Calendar", "Expenses")

@Composable
fun LifePlannerScreen(viewModel: AuraViewModel) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showAddDialog by remember { mutableStateOf(false) }

    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val events by viewModel.events.collectAsStateWithLifecycle()
    val expenses by viewModel.expenses.collectAsStateWithLifecycle()
    val brief by viewModel.dailyBrief.collectAsStateWithLifecycle()
    val briefLoading by viewModel.briefLoading.collectAsStateWithLifecycle()
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val unlockedPasscode by viewModel.unlockedPasscode.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background.copy(alpha = 0f),
        floatingActionButton = {
            if (selectedTab in 1..4) {
                FloatingActionButton(
                    onClick = { showAddDialog = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("life_add_fab")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add item")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(6.dp))
            SectionHeader(
                title = "Personal Life",
                subtitle = "Reminders, notes, encrypted vault, schedule & expenses"
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LIFE_TABS.forEachIndexed { idx, label ->
                    FilterChip(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        label = { Text(label) },
                        modifier = Modifier.testTag("life_tab_$idx")
                    )
                }
            }

            when (selectedTab) {
                0 -> TodayBriefSection(
                    tasks = tasks,
                    events = events,
                    expenses = expenses,
                    brief = brief,
                    briefLoading = briefLoading,
                    onGenerateBrief = { viewModel.generateDailyBrief() },
                    onNavigateTab = { selectedTab = it }
                )
                1 -> TasksSection(
                    tasks = tasks,
                    onToggle = { viewModel.toggleTask(it) },
                    onDelete = { viewModel.deleteItem("tasks", it.id) }
                )
                2 -> NotesAndVaultSection(
                    notes = notes,
                    hasVaultConfigured = !profile?.vaultHash.isNullOrBlank(),
                    isUnlocked = !unlockedPasscode.isNullOrBlank(),
                    onSetupVault = { viewModel.setupVaultPasscode(it) },
                    onUnlockVault = { viewModel.unlockVault(it) },
                    onLockVault = { viewModel.lockVault() },
                    decrypt = { viewModel.decryptNoteContent(it) },
                    onDelete = { viewModel.deleteItem("notes", it.id) }
                )
                3 -> EventsSection(
                    events = events,
                    onExport = { ev ->
                        viewModel.deviceController.exportCalendarEvent(
                            ev.title, ev.description, ev.location, ev.startMillis, ev.endMillis
                        )
                    },
                    onDelete = { viewModel.deleteItem("events", it.id) }
                )
                4 -> ExpensesSection(
                    expenses = expenses,
                    onDelete = { viewModel.deleteItem("expenses", it.id) }
                )
            }
        }
    }

    if (showAddDialog) {
        when (selectedTab) {
            1 -> AddTaskDialog(
                onDismiss = { showAddDialog = false },
                onSave = { title, notesText, kind, prio, due ->
                    viewModel.addTask(title, notesText, kind, prio, due)
                    showAddDialog = false
                }
            )
            2 -> AddNoteDialog(
                vaultUnlocked = !unlockedPasscode.isNullOrBlank(),
                onDismiss = { showAddDialog = false },
                onSave = { title, content, cat, lock ->
                    viewModel.addNote(title, content, cat, lock)
                    showAddDialog = false
                }
            )
            3 -> AddEventDialog(
                onDismiss = { showAddDialog = false },
                onSave = { title, desc, loc, start, end, export ->
                    viewModel.addEvent(title, desc, loc, start, end, export)
                    showAddDialog = false
                }
            )
            4 -> AddExpenseDialog(
                onDismiss = { showAddDialog = false },
                onSave = { title, amt, curr, cat, type ->
                    viewModel.addExpense(title, amt, curr, cat, type)
                    showAddDialog = false
                }
            )
        }
    }
}

@Composable
private fun TodayBriefSection(
    tasks: List<TaskItem>,
    events: List<CalendarEvent>,
    expenses: List<ExpenseEntry>,
    brief: String?,
    briefLoading: Boolean,
    onGenerateBrief: () -> Unit,
    onNavigateTab: (Int) -> Unit
) {
    val pendingTasks = tasks.filter { !it.completed }
    val birthdays = tasks.filter { it.kind == TaskKind.BIRTHDAY.name }
    val totalExpense = expenses.filter { it.entryType == EntryType.EXPENSE.name }.sumOf { it.amount }
    val totalIncome = expenses.filter { it.entryType == EntryType.INCOME.name }.sumOf { it.amount }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("AI Daily Brief", style = MaterialTheme.typography.titleMedium)
                    }
                    TextButton(
                        onClick = onGenerateBrief,
                        enabled = !briefLoading,
                        modifier = Modifier.testTag("generate_brief_button")
                    ) {
                        if (briefLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Text(if (brief == null) "Generate" else "Refresh")
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = brief ?: "Tap Generate to let Aura summarize your pending reminders, schedule, and spending in your preferred language.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("Pending", "${pendingTasks.size}", Modifier.weight(1f)) { onNavigateTab(1) }
                StatCard("Events", "${events.size}", Modifier.weight(1f)) { onNavigateTab(3) }
                StatCard("Spent", "₹${totalExpense.toInt()}", Modifier.weight(1f)) { onNavigateTab(4) }
            }
        }

        if (birthdays.isNotEmpty()) {
            item {
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.Cake, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                        Text("Birthdays & Dates", style = MaterialTheme.typography.titleSmall)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    birthdays.forEach { b ->
                        Text("• ${b.title}", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        item {
            GlassCard(onClick = { onNavigateTab(4) }) {
                Text("Cashflow Snapshot", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Income: ₹${String.format(Locale.getDefault(), "%.0f", totalIncome)}", color = EmeraldOk, style = MaterialTheme.typography.bodyMedium)
                    Text("Expense: ₹${String.format(Locale.getDefault(), "%.0f", totalExpense)}", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    GlassCard(modifier = modifier, onClick = onClick) {
        Text(value, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun TasksSection(
    tasks: List<TaskItem>,
    onToggle: (TaskItem) -> Unit,
    onDelete: (TaskItem) -> Unit
) {
    if (tasks.isEmpty()) {
        EmptyStatePanel(
            icon = Icons.Outlined.TaskAlt,
            title = "No tasks or reminders yet",
            subtitle = "Tap + to add tasks, reminders, or birthdays — or just tell Aura by voice."
        )
        return
    }
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 88.dp)
    ) {
        items(tasks, key = { it.id }) { item ->
            val kind = safeEnum(item.kind, TaskKind.TASK)
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconButton(onClick = { onToggle(item) }) {
                        Icon(
                            imageVector = if (item.completed) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = "Toggle completion",
                            tint = if (item.completed) EmeraldOk else MaterialTheme.colorScheme.primary
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = when (kind) {
                                    TaskKind.REMINDER -> Icons.Outlined.NotificationsActive
                                    TaskKind.BIRTHDAY -> Icons.Outlined.Cake
                                    else -> Icons.Outlined.CheckCircle
                                },
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = buildString {
                                    append("${kind.label} • ${item.priority}")
                                    item.dueAtMillis?.let {
                                        append(" • ")
                                        append(SimpleDateFormat("d MMM, hh:mm a", Locale.getDefault()).format(Date(it)))
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (!item.notes.isNullOrBlank()) {
                            Text(item.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    IconButton(onClick = { onDelete(item) }) {
                        Icon(Icons.Outlined.Delete, contentDescription = "Delete task", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun NotesAndVaultSection(
    notes: List<NoteItem>,
    hasVaultConfigured: Boolean,
    isUnlocked: Boolean,
    onSetupVault: (String) -> Unit,
    onUnlockVault: (String) -> Unit,
    onLockVault: () -> Unit,
    decrypt: (NoteItem) -> String?,
    onDelete: (NoteItem) -> Unit
) {
    var passcodeInput by remember { mutableStateOf("") }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 88.dp)
    ) {
        item {
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            imageVector = if (isUnlocked) Icons.Outlined.LockOpen else Icons.Outlined.Lock,
                            contentDescription = null,
                            tint = if (isUnlocked) EmeraldOk else MaterialTheme.colorScheme.secondary
                        )
                        Text("Encrypted Private Vault", style = MaterialTheme.typography.titleSmall)
                    }
                    if (isUnlocked) {
                        TextButton(onClick = onLockVault) { Text("Lock") }
                    }
                }
                if (!isUnlocked) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (hasVaultConfigured) {
                            "Enter your passcode to decrypt private notes."
                        } else {
                            "Create a passcode (4+ chars). Private notes are encrypted with AES-256-GCM before syncing."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = passcodeInput,
                            onValueChange = { passcodeInput = it },
                            label = { Text("Passcode") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.weight(1f).testTag("vault_passcode_input")
                        )
                        Button(
                            onClick = {
                                if (hasVaultConfigured) onUnlockVault(passcodeInput) else onSetupVault(passcodeInput)
                                passcodeInput = ""
                            },
                            modifier = Modifier.testTag("vault_action_button")
                        ) {
                            Text(if (hasVaultConfigured) "Unlock" else "Create")
                        }
                    }
                } else {
                    Text(
                        text = "Vault unlocked for this session. Tap + to add encrypted notes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmeraldOk
                    )
                }
            }
        }

        if (notes.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Outlined.Description,
                    title = "No notes saved",
                    subtitle = "Save quick ideas or store sensitive secrets in your AES-256 encrypted vault."
                )
            }
        } else {
            items(notes, key = { it.id }) { note ->
                val displayBody = if (note.locked) {
                    decrypt(note) ?: "🔒 Encrypted content — unlock vault to view."
                } else note.content
                GlassCard {
                    Row(verticalAlignment = Alignment.Top) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (note.locked) {
                                    Icon(Icons.Outlined.Lock, contentDescription = "Encrypted", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.secondary)
                                }
                                Text(note.title, style = MaterialTheme.typography.titleSmall)
                            }
                            Text(displayBody, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(note.category, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(onClick = { onDelete(note) }) {
                            Icon(Icons.Outlined.Delete, contentDescription = "Delete note", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EventsSection(
    events: List<CalendarEvent>,
    onExport: (CalendarEvent) -> Unit,
    onDelete: (CalendarEvent) -> Unit
) {
    if (events.isEmpty()) {
        EmptyStatePanel(
            icon = Icons.Outlined.CalendarMonth,
            title = "No calendar events",
            subtitle = "Add meetings or schedules and optionally export them to your device calendar."
        )
        return
    }
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 88.dp)
    ) {
        items(events, key = { it.id }) { ev ->
            val fmt = SimpleDateFormat("EEE, d MMM • hh:mm a", Locale.getDefault())
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(ev.title, style = MaterialTheme.typography.titleSmall)
                        Text(fmt.format(Date(ev.startMillis)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        if (!ev.location.isNullOrBlank()) {
                            Text(ev.location, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    IconButton(onClick = { onExport(ev) }) {
                        Icon(Icons.Rounded.OpenInNew, contentDescription = "Export to Calendar")
                    }
                    IconButton(onClick = { onDelete(ev) }) {
                        Icon(Icons.Outlined.Delete, contentDescription = "Delete event", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpensesSection(
    expenses: List<ExpenseEntry>,
    onDelete: (ExpenseEntry) -> Unit
) {
    val totalOut = expenses.filter { it.entryType == EntryType.EXPENSE.name }.sumOf { it.amount }
    val totalIn = expenses.filter { it.entryType == EntryType.INCOME.name }.sumOf { it.amount }
    val byCategory = expenses.filter { it.entryType == EntryType.EXPENSE.name }
        .groupBy { it.category }
        .mapValues { (_, list) -> list.sumOf { it.amount } }
        .entries.sortedByDescending { it.value }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 88.dp)
    ) {
        item {
            GlassCard {
                Text("Expense Summary", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("Spent", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("₹${String.format(Locale.getDefault(), "%.2f", totalOut)}", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.error)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Income", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("₹${String.format(Locale.getDefault(), "%.2f", totalIn)}", style = MaterialTheme.typography.titleLarge, color = EmeraldOk)
                    }
                }
                if (byCategory.isNotEmpty() && totalOut > 0.0) {
                    Spacer(modifier = Modifier.height(12.dp))
                    byCategory.take(4).forEach { (cat, amt) ->
                        val frac = (amt / totalOut).toFloat().coerceIn(0.05f, 1f)
                        Column(modifier = Modifier.padding(vertical = 3.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(cat, style = MaterialTheme.typography.bodySmall)
                                Text("₹${amt.toInt()}", style = MaterialTheme.typography.labelSmall)
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(frac)
                                        .height(7.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (expenses.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Outlined.AccountBalanceWallet,
                    title = "No expenses logged",
                    subtitle = "Tap + or say \"Add expense 300 rupees for lunch\" to track your spending."
                )
            }
        } else {
            items(expenses, key = { it.id }) { exp ->
                val isIncome = exp.entryType == EntryType.INCOME.name
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(exp.title, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${exp.category} • ${SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(exp.occurredAtMillis))}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "${if (isIncome) "+" else "-"}${exp.currency} ${String.format(Locale.getDefault(), "%.0f", exp.amount)}",
                            style = MaterialTheme.typography.titleSmall,
                            color = if (isIncome) EmeraldOk else MaterialTheme.colorScheme.error
                        )
                        IconButton(onClick = { onDelete(exp) }) {
                            Icon(Icons.Outlined.Delete, contentDescription = "Delete entry", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddTaskDialog(
    onDismiss: () -> Unit,
    onSave: (String, String?, TaskKind, TaskPriority, Long?) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf(TaskKind.TASK) }
    var priority by remember { mutableStateOf(TaskPriority.MEDIUM) }
    var remindInHour by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New ${kind.label}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true)
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes (optional)") })
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TaskKind.entries.forEach { k ->
                        FilterChip(selected = kind == k, onClick = { kind = k }, label = { Text(k.label) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TaskPriority.entries.forEach { p ->
                        FilterChip(selected = priority == p, onClick = { priority = p }, label = { Text(p.label) })
                    }
                }
                if (kind == TaskKind.REMINDER) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Notify in 1 hour", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = remindInHour, onCheckedChange = { remindInHour = it })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val due = if (kind == TaskKind.REMINDER && remindInHour) System.currentTimeMillis() + 3_600_000L else null
                    onSave(title, notes.ifBlank { null }, kind, priority, due)
                },
                enabled = title.isNotBlank()
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun AddNoteDialog(
    vaultUnlocked: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, String, Boolean) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("General") }
    var lockInVault by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Note") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true)
                OutlinedTextField(value = content, onValueChange = { content = it }, label = { Text("Content") }, minLines = 3)
                OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category") }, singleLine = true)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text(if (vaultUnlocked) "Encrypt in Vault (AES-256)" else "Unlock vault first to encrypt", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = lockInVault, onCheckedChange = { lockInVault = it }, enabled = vaultUnlocked)
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(title, content, category, lockInVault) }, enabled = title.isNotBlank()) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun AddEventDialog(
    onDismiss: () -> Unit,
    onSave: (String, String?, String?, Long, Long, Boolean) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var hoursAhead by remember { mutableStateOf("2") }
    var exportToCal by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Schedule Event") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Event title") }, singleLine = true)
                OutlinedTextField(value = location, onValueChange = { location = it }, label = { Text("Location (optional)") }, singleLine = true)
                OutlinedTextField(
                    value = hoursAhead,
                    onValueChange = { hoursAhead = it.filter(Char::isDigit) },
                    label = { Text("Starts in (hours)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Open in Calendar app too", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = exportToCal, onCheckedChange = { exportToCal = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val hrs = hoursAhead.toLongOrNull()?.coerceAtLeast(1L) ?: 2L
                    val start = System.currentTimeMillis() + hrs * 3_600_000L
                    onSave(title, null, location.ifBlank { null }, start, start + 3_600_000L, exportToCal)
                },
                enabled = title.isNotBlank()
            ) { Text("Schedule") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun AddExpenseDialog(
    onDismiss: () -> Unit,
    onSave: (String, Double, String, String, EntryType) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Food") }
    var entryType by remember { mutableStateOf(EntryType.EXPENSE) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Log ${entryType.label}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EntryType.entries.forEach { t ->
                        FilterChip(selected = entryType == t, onClick = { entryType = t }, label = { Text(t.label) })
                    }
                }
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Description") }, singleLine = true)
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount (INR)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category") }, singleLine = true)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountText.toDoubleOrNull() ?: return@Button
                    onSave(title, amt, "INR", category, entryType)
                },
                enabled = title.isNotBlank() && (amountText.toDoubleOrNull() ?: -1.0) >= 0.0
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
