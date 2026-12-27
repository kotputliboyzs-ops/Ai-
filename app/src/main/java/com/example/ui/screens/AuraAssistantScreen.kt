package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.OfflineCommandParser
import com.example.data.model.AssistantMode
import com.example.data.model.AuraLanguage
import com.example.data.model.ChatMessage
import com.example.data.model.MessageRole
import com.example.data.model.OrbState
import com.example.data.model.PendingAction
import com.example.data.model.ThemeMode
import com.example.data.model.safeEnum
import com.example.ui.components.AuraOrb
import com.example.ui.components.GlassCard
import com.example.viewmodel.AuraViewModel

@Composable
fun AuraAssistantScreen(viewModel: AuraViewModel) {
    val context = LocalContext.current
    val mode by viewModel.assistantMode.collectAsStateWithLifecycle()
    val orbState by viewModel.orbState.collectAsStateWithLifecycle()
    val amplitude by viewModel.voiceEngine.amplitude.collectAsStateWithLifecycle()
    val partialText by viewModel.voiceEngine.partialText.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val streamingReply by viewModel.streamingReply.collectAsStateWithLifecycle()
    val lastReply by viewModel.lastAssistantReply.collectAsStateWithLifecycle()
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val attachedImg by viewModel.attachedImage.collectAsStateWithLifecycle()
    val attachedLabel by viewModel.attachedFileLabel.collectAsStateWithLifecycle()
    val recentAction by viewModel.recentActionCard.collectAsStateWithLifecycle()
    val themeOverride by viewModel.effectiveTheme.collectAsStateWithLifecycle()

    val currentLang = safeEnum(profile?.language, AuraLanguage.AUTO)
    val effectiveTheme = themeOverride ?: safeEnum(profile?.themeMode, ThemeMode.DARK)
    val displayName = profile?.displayName ?: "Friend"

    var inputText by remember { mutableStateOf("") }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.onOrbTapped(hasMicPermission = true, requestMicPermission = {})
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.stageImageUri(uri)
            viewModel.setAssistantMode(AssistantMode.CHAT)
        }
    }

    val docPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            var name = "Document"
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) name = cursor.getString(idx) ?: "Document"
                }
            }
            val mime = context.contentResolver.getType(uri)
            viewModel.stageDocumentUri(uri, name, mime)
            viewModel.setAssistantMode(AssistantMode.CHAT)
        }
    }

    val handleOrbTap: () -> Unit = {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        viewModel.onOrbTapped(
            hasMicPermission = granted,
            requestMicPermission = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        // Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = OfflineCommandParser.greetingForTime(displayName, currentLang.name),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Aura • ${currentLang.label} • ${safeEnum(profile?.personality, com.example.data.model.AuraPersonality.CLASSIC).label}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row {
                IconButton(
                    onClick = {
                        val next = if (effectiveTheme == ThemeMode.DARK) ThemeMode.LIGHT else ThemeMode.DARK
                        viewModel.updateTheme(next)
                    },
                    modifier = Modifier.testTag("toggle_theme_button")
                ) {
                    Icon(
                        imageVector = if (effectiveTheme == ThemeMode.DARK) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                        contentDescription = "Toggle theme",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (mode == AssistantMode.CHAT && messages.isNotEmpty()) {
                    IconButton(
                        onClick = { viewModel.clearConversation() },
                        modifier = Modifier.testTag("clear_chat_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = "Clear conversation",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Mode Switcher (Voice / Chat)
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
        ) {
            AssistantMode.entries.forEachIndexed { idx, item ->
                SegmentedButton(
                    selected = mode == item,
                    onClick = { viewModel.setAssistantMode(item) },
                    shape = SegmentedButtonDefaults.itemShape(idx, AssistantMode.entries.size),
                    modifier = Modifier.testTag("mode_${item.name.lowercase()}")
                ) {
                    Text(if (item == AssistantMode.VOICE) "Voice Mode" else "Chat Mode")
                }
            }
        }

        // Language Pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AuraLanguage.entries.forEach { lang ->
                FilterChip(
                    selected = currentLang == lang,
                    onClick = { viewModel.updateLanguage(lang) },
                    label = { Text(lang.label) },
                    modifier = Modifier.testTag("lang_chip_${lang.name.lowercase()}")
                )
            }
        }

        // Suggested non-sensitive action card
        AnimatedVisibility(visible = recentAction != null) {
            recentAction?.let { action ->
                ActionSuggestionCard(
                    action = action,
                    onExecute = { viewModel.confirmAndExecuteAction(action) },
                    onDismiss = { viewModel.clearActionCard() }
                )
            }
        }

        if (mode == AssistantMode.VOICE) {
            VoiceModeStage(
                modifier = Modifier.weight(1f),
                orbState = orbState,
                amplitude = amplitude,
                partialText = partialText,
                streamingReply = streamingReply,
                lastReply = lastReply,
                onOrbTap = handleOrbTap,
                onStopSpeaking = { viewModel.stopSpeaking() },
                onQuickPrompt = { viewModel.sendMessage(it) }
            )
        } else {
            ChatModeStage(
                modifier = Modifier.weight(1f),
                messages = messages,
                streamingReply = streamingReply,
                orbState = orbState,
                onQuickPrompt = { viewModel.sendMessage(it) },
                onSpeakText = { text ->
                    viewModel.voiceEngine.speak(
                        text,
                        currentLang,
                        (profile?.speechRate ?: 1.0).toFloat(),
                        (profile?.speechPitch ?: 1.0).toFloat()
                    )
                }
            )
        }

        // Attachment Preview Strip
        AnimatedVisibility(visible = attachedLabel != null) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (attachedImg != null) {
                        Image(
                            bitmap = attachedImg!!.asImageBitmap(),
                            contentDescription = "Attached image preview",
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                    } else {
                        Icon(Icons.Outlined.Description, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                    }
                    Text(
                        text = attachedLabel.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                        maxLines = 1
                    )
                    IconButton(onClick = { viewModel.clearAttachment() }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Remove attachment")
                    }
                }
            }
        }

        // Composer Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(
                onClick = {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                modifier = Modifier.testTag("attach_image_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Image,
                    contentDescription = "Attach photo for AI vision",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = {
                    docPickerLauncher.launch(arrayOf("text/plain", "text/csv", "text/markdown", "application/pdf", "application/json"))
                },
                modifier = Modifier.testTag("attach_doc_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Description,
                    contentDescription = "Attach document for AI summary",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = { Text("Ask Aura anything…", maxLines = 1) },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = {
                    if (inputText.isNotBlank() || attachedLabel != null) {
                        viewModel.sendMessage(inputText)
                        inputText = ""
                    }
                }),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("assistant_text_input")
            )

            FilledIconButton(
                onClick = {
                    if (inputText.isNotBlank() || attachedLabel != null) {
                        viewModel.sendMessage(inputText)
                        inputText = ""
                    } else {
                        handleOrbTap()
                    }
                },
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("send_or_mic_button")
            ) {
                Icon(
                    imageVector = when {
                        inputText.isNotBlank() || attachedLabel != null -> Icons.AutoMirrored.Rounded.Send
                        orbState == OrbState.SPEAKING -> Icons.Rounded.Stop
                        else -> Icons.Rounded.Mic
                    },
                    contentDescription = "Send or speak"
                )
            }
        }
    }
}

@Composable
private fun VoiceModeStage(
    modifier: Modifier,
    orbState: OrbState,
    amplitude: Float,
    partialText: String,
    streamingReply: String,
    lastReply: String,
    onOrbTap: () -> Unit,
    onStopSpeaking: () -> Unit,
    onQuickPrompt: (String) -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Spacer(modifier = Modifier.height(6.dp))
        AuraOrb(
            state = orbState,
            amplitude = amplitude,
            size = 216.dp,
            onClick = onOrbTap,
            contentDescriptionText = "Tap to speak to Aura or interrupt"
        )
        Text(
            text = when (orbState) {
                OrbState.IDLE -> "Tap the orb to talk"
                OrbState.LISTENING -> "Listening…"
                OrbState.THINKING -> "Thinking…"
                OrbState.SPEAKING -> "Speaking • Tap orb to stop"
                OrbState.ERROR -> "Couldn't complete • Tap to retry"
            },
            style = MaterialTheme.typography.titleSmall,
            color = when (orbState) {
                OrbState.LISTENING, OrbState.SPEAKING -> MaterialTheme.colorScheme.primary
                OrbState.ERROR -> MaterialTheme.colorScheme.error
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
        )

        if (orbState == OrbState.SPEAKING) {
            Spacer(modifier = Modifier.height(8.dp))
            TextButton(
                onClick = onStopSpeaking,
                modifier = Modifier.testTag("stop_speaking_button")
            ) {
                Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Interrupt speaking")
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (orbState == OrbState.LISTENING && partialText.isNotBlank()) {
            GlassCard(modifier = Modifier.padding(vertical = 4.dp)) {
                Text(
                    text = "\"$partialText\"",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        GlassCard {
            Text(
                text = streamingReply.ifBlank { lastReply },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        val prompts = listOf(
            "Kal subah 7 baje gym reminder laga do",
            "Draft a sick leave email to my manager",
            "Flashlight on",
            "Translate to Hindi: Have a wonderful day"
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            prompts.forEach { prompt ->
                SuggestionChip(
                    onClick = { onQuickPrompt(prompt) },
                    label = { Text(prompt, maxLines = 1) }
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
    }
}

@Composable
private fun ChatModeStage(
    modifier: Modifier,
    messages: List<ChatMessage>,
    streamingReply: String,
    orbState: OrbState,
    onQuickPrompt: (String) -> Unit,
    onSpeakText: (String) -> Unit
) {
    val listState = rememberLazyListState()
    LaunchedEffect(messages.size, streamingReply) {
        val total = messages.size + if (streamingReply.isNotBlank()) 1 else 0
        if (total > 0) listState.animateScrollToItem(total - 1)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // AI Studio Quick Actions
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "Summarize" to "Summarize the following text in 3 crisp bullet points:\n",
                "Translate HI" to "Translate this to natural Hindi:\n",
                "Write Email" to "Write a polished professional email about:\n",
                "Explain Simply" to "Explain quantum computing like I'm 12 years old"
            ).forEach { (label, prompt) ->
                SuggestionChip(
                    onClick = { onQuickPrompt(prompt) },
                    icon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(label) }
                )
            }
        }

        if (messages.isEmpty() && streamingReply.isBlank()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AuraOrb(state = orbState, size = 110.dp)
                    Text(
                        text = "Start a conversation with Aura",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Attach a photo for vision Q&A, pick a PDF/text file to summarize, or chat in English, Hindi, or Hinglish.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp)
                    )
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(messages, key = { it.id.ifEmpty { it.hashCode().toString() } }) { msg ->
                    ChatBubble(
                        message = msg,
                        onSpeak = { onSpeakText(msg.text) }
                    )
                }
                if (streamingReply.isNotBlank() || orbState == OrbState.THINKING) {
                    item(key = "streaming_bubble") {
                        ChatBubble(
                            message = ChatMessage(
                                role = MessageRole.ASSISTANT.name,
                                text = streamingReply.ifBlank { "Thinking…" }
                            ),
                            onSpeak = {}
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(message: ChatMessage, onSpeak: () -> Unit) {
    val isUser = message.role == MessageRole.USER.name
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 20.dp,
                topEnd = 20.dp,
                bottomStart = if (isUser) 20.dp else 6.dp,
                bottomEnd = if (isUser) 6.dp else 20.dp
            ),
            color = if (isUser) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
            border = BorderStroke(
                1.dp,
                if (isUser) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
            ),
            modifier = Modifier.widthIn(max = 310.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isUser) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                )
                if (!message.actionSummary.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = message.actionSummary,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                if (!isUser && message.text != "Thinking…") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(onClick = onSpeak)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VolumeUp,
                                contentDescription = "Speak reply",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionSuggestionCard(
    action: PendingAction,
    onExecute: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(modifier = Modifier.weight(1f)) {
                Text(action.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(action.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = onDismiss) { Text("Skip") }
            Button(onClick = onExecute) { Text("Run") }
        }
    }
}
