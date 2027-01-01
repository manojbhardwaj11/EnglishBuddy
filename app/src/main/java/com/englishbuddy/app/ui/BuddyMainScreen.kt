package com.englishbuddy.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.englishbuddy.app.data.local.BuddyGender
import com.englishbuddy.app.data.local.BuddyPreferences
import com.englishbuddy.app.data.local.ChatMessageEntity
import com.englishbuddy.app.data.local.LearnerProfileMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BuddyMainScreen(
    uiState: BuddyUiState,
    preferences: BuddyPreferences,
    chatMessages: List<ChatMessageEntity>,
    partialTranscript: String,
    audioLevelRms: Float,
    isOverlayListening: Boolean,
    onMicToggle: () -> Unit,
    onSendListeningNow: () -> Unit,
    onCancelListening: () -> Unit,
    onQuickSwitchGender: () -> Unit,
    onToggleCorrectionMode: (Boolean) -> Unit,
    onSelectTopic: (String) -> Unit,
    onTakeStudyPhoto: () -> Unit,
    onPickStudyGallery: () -> Unit,
    onSuggestedReplySelected: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onDismissBanner: () -> Unit
) {
    val listState = rememberLazyListState()

    LaunchedEffect(chatMessages.size) {
        if (chatMessages.isNotEmpty()) {
            listState.animateScrollToItem(chatMessages.size - 1)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                title = {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = preferences.activeBuddyName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                color = if (preferences.profileMode == LearnerProfileMode.KIDS)
                                    Color(0xFFE8F5E9) else Color(0xFFE3F2FD),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = if (preferences.profileMode == LearnerProfileMode.KIDS) "Kids" else "Adult",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (preferences.profileMode == LearnerProfileMode.KIDS)
                                        Color(0xFF2E7D32) else Color(0xFF1565C0),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { onOpenSettings() }
                        ) {
                            Icon(
                                imageVector = Icons.Default.LocationOn,
                                contentDescription = "City",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                text = uiState.detectedCity,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                actions = {
                    AssistChip(
                        onClick = onQuickSwitchGender,
                        label = {
                            Text(
                                text = if (preferences.buddyGender == BuddyGender.FEMALE) "F" else "M",
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.RecordVoiceOver,
                                contentDescription = "Switch Voice",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    )
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Profile & Settings"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 14.dp, vertical = 6.dp)
        ) {
            SpeakingAvatarHeaderCard(
                buddyName = preferences.activeBuddyName,
                userName = preferences.userName,
                gender = preferences.buddyGender,
                loopState = uiState.loopState,
                correctionEnabled = preferences.englishCorrectionMode,
                onToggleCorrectionMode = onToggleCorrectionMode
            )

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                uiState.practiceTopics.forEach { topic ->
                    AssistChip(
                        onClick = { onSelectTopic(topic) },
                        label = { Text(topic, maxLines = 1, style = MaterialTheme.typography.labelSmall) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.TrendingUp,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    )
                }
            }

            AnimatedVisibility(visible = uiState.statusBanner != null || preferences.geminiApiKey.isBlank()) {
                val bannerText = uiState.statusBanner
                    ?: "Tap Settings (top-right) to add your free Gemini API Key and your Name!"
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF3E0)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clickable {
                            if (preferences.geminiApiKey.isBlank()) onOpenSettings() else onDismissBanner()
                        }
                ) {
                    Text(
                        text = bannerText,
                        color = Color(0xFFE65100),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            uiState.latestCoaching?.let { coaching ->
                GrammarCoachingCard(coaching = coaching)
                Spacer(modifier = Modifier.height(6.dp))
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (chatMessages.isEmpty()) {
                    item {
                        EmptyConversationWelcome(
                            buddyName = preferences.activeBuddyName,
                            userName = preferences.userName
                        )
                    }
                }
                items(chatMessages, key = { it.id }) { msg ->
                    ChatBubbleItem(
                        message = msg,
                        buddyName = preferences.activeBuddyName
                    )
                }
            }

            SuggestedRepliesPanel(
                suggestions = uiState.suggestedReplies,
                onSelectSuggestion = onSuggestedReplySelected
            )

            Spacer(modifier = Modifier.height(6.dp))

            BottomInteractionBar(
                loopState = uiState.loopState,
                handsFreeActive = uiState.handsFreeSessionActive,
                onTakeStudyPhoto = onTakeStudyPhoto,
                onPickStudyGallery = onPickStudyGallery,
                onMicToggle = onMicToggle
            )
        }
    }

    if (isOverlayListening) {
        ModalBottomSheet(
            onDismissRequest = onCancelListening,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            ListeningOverlayContent(
                partialTranscript = partialTranscript,
                audioLevelRms = audioLevelRms,
                onSendNow = onSendListeningNow,
                onCancel = onCancelListening
            )
        }
    }
}

@Composable
private fun SpeakingAvatarHeaderCard(
    buddyName: String,
    userName: String,
    gender: BuddyGender,
    loopState: VoiceLoopState,
    correctionEnabled: Boolean,
    onToggleCorrectionMode: (Boolean) -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "avatar_anim")
    val mouthOpen by infiniteTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(210),
            repeatMode = RepeatMode.Reverse
        ),
        label = "mouth"
    )
    val haloScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.14f,
        animationSpec = infiniteRepeatable(
            animation = tween(680),
            repeatMode = RepeatMode.Reverse
        ),
        label = "halo"
    )

    val isSpeaking = loopState == VoiceLoopState.SPEAKING
    val isThinking = loopState == VoiceLoopState.THINKING

    val avatarGradient = if (gender == BuddyGender.FEMALE) {
        listOf(Color(0xFF1E6B52), Color(0xFF39A984))
    } else {
        listOf(Color(0xFF1D4ED8), Color(0xFF3B82F6))
    }

    val statusText = when (loopState) {
        VoiceLoopState.SPEAKING -> "Speaking to you..."
        VoiceLoopState.THINKING -> "Thinking..."
        VoiceLoopState.GREETING -> "Greeting you..."
        VoiceLoopState.LISTENING -> "Listening naturally..."
        VoiceLoopState.IDLE -> if (userName.isNotBlank()) "Hi $userName! Ready to chat" else "Ready to chat"
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(contentAlignment = Alignment.Center) {
                    if (isSpeaking || isThinking) {
                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .scale(haloScale)
                                .clip(CircleShape)
                                .background(avatarGradient.last().copy(alpha = 0.22f))
                        )
                    }
                    Canvas(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(avatarGradient))
                    ) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        drawCircle(Color.White, radius = 4.dp.toPx(), center = Offset(cx - 9.dp.toPx(), cy - 6.dp.toPx()))
                        drawCircle(Color.White, radius = 4.dp.toPx(), center = Offset(cx + 9.dp.toPx(), cy - 6.dp.toPx()))
                        val mouthHeight = if (isSpeaking) (4.dp.toPx() + 8.dp.toPx() * mouthOpen) else 3.5.dp.toPx()
                        val mouthWidth = if (isSpeaking) 14.dp.toPx() else 16.dp.toPx()
                        drawRoundRect(
                            color = Color.White,
                            topLeft = Offset(cx - mouthWidth / 2f, cy + 5.dp.toPx()),
                            size = Size(mouthWidth, mouthHeight),
                            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(buddyName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(statusText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "Grammar Fix",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Switch(
                    checked = correctionEnabled,
                    onCheckedChange = onToggleCorrectionMode
                )
            }
        }
    }
}

@Composable
private fun ListeningOverlayContent(
    partialTranscript: String,
    audioLevelRms: Float,
    onSendNow: () -> Unit,
    onCancel: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "waves")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(420),
            repeatMode = RepeatMode.Reverse
        ),
        label = "wave_phase"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Listening naturally...",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(14.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.height(54.dp)
        ) {
            listOf(0.55f, 0.9f, 1.0f, 0.85f, 0.6f).forEachIndexed { idx, factor ->
                val amp = ((audioLevelRms / 10f).coerceIn(0.2f, 1.0f)) * factor * if (idx % 2 == 0) phase else (1.2f - phase * 0.4f)
                val barHeight = (14f + 36f * amp).coerceIn(12f, 52f)
                Box(
                    modifier = Modifier
                        .width(8.dp)
                        .height(barHeight.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = if (partialTranscript.isNotBlank()) "\"$partialTranscript\"" else "Speak naturally — I won't cut you off!",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(18.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onCancel) { Text("Cancel") }
            Button(onClick = onSendNow) { Text("Send Now") }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun BottomInteractionBar(
    loopState: VoiceLoopState,
    handsFreeActive: Boolean,
    onTakeStudyPhoto: () -> Unit,
    onPickStudyGallery: () -> Unit,
    onMicToggle: () -> Unit
) {
    val fabColor = when (loopState) {
        VoiceLoopState.IDLE -> MaterialTheme.colorScheme.primary
        VoiceLoopState.GREETING -> Color(0xFF00796B)
        VoiceLoopState.LISTENING -> Color(0xFFD32F2F)
        VoiceLoopState.THINKING -> Color(0xFF7B1FA2)
        VoiceLoopState.SPEAKING -> Color(0xFF00796B)
    }

    Surface(
        tonalElevation = 4.dp,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = onTakeStudyPhoto,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = "Study Camera", modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Scan", style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = onPickStudyGallery,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = "Gallery", modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Photo", style = MaterialTheme.typography.labelMedium)
                }
            }

            FloatingActionButton(
                onClick = onMicToggle,
                shape = CircleShape,
                containerColor = fabColor,
                contentColor = Color.White,
                modifier = Modifier.size(56.dp)
            ) {
                Icon(
                    imageVector = if (handsFreeActive || loopState != VoiceLoopState.IDLE)
                        Icons.Default.Stop else Icons.Default.Mic,
                    contentDescription = "Voice Mic"
                )
            }
        }
    }
}

@Composable
private fun GrammarCoachingCard(coaching: CoachingFeedback) {
    val isPerfect = coaching.correctedText == null
    val bgColor = if (isPerfect) Color(0xFFE8F5E9) else Color(0xFFFFF8E1)
    val accentColor = if (isPerfect) Color(0xFF2E7D32) else Color(0xFFF57F17)

    Card(
        colors = CardDefaults.cardColors(containerColor = bgColor),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (isPerfect) Icons.Default.CheckCircle else Icons.Default.Lightbulb,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isPerfect) "Natural English!" else "English Correction",
                    style = MaterialTheme.typography.labelLarge,
                    color = accentColor,
                    fontWeight = FontWeight.Bold
                )
            }
            if (isPerfect) {
                Text(
                    text = "\"${coaching.originalText}\" sounded clear and natural.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF1B5E20)
                )
            } else {
                Text(
                    text = "Better: \"${coaching.correctedText}\"",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF3E2723)
                )
                coaching.reasoning?.let { why ->
                    Text(text = "Why: $why", style = MaterialTheme.typography.bodySmall, color = Color(0xFF5D4037))
                }
            }
        }
    }
}

@Composable
private fun SuggestedRepliesPanel(
    suggestions: List<String>,
    onSelectSuggestion: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        suggestions.take(3).forEach { reply ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                modifier = Modifier.clickable { onSelectSuggestion(reply) }
            ) {
                Text(
                    text = "💬 $reply",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                )
            }
        }
    }
}

@Composable
private fun ChatBubbleItem(message: ChatMessageEntity, buddyName: String) {
    val alignment = if (message.isUser) Alignment.End else Alignment.Start
    val bubbleColor = if (message.isUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    val textColor = if (message.isUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant

    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = alignment) {
        Text(
            text = if (message.isUser) "You" else buddyName,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
        )
        Surface(
            color = bubbleColor,
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (message.isUser) 16.dp else 4.dp,
                bottomEnd = if (message.isUser) 4.dp else 16.dp
            ),
            modifier = Modifier.fillMaxWidth(0.88f)
        ) {
            Column(modifier = Modifier.padding(11.dp)) {
                Text(text = message.text, color = textColor, fontSize = 14.5.sp)
                if (message.isUser && !message.grammarCorrection.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "✓ ${message.grammarCorrection}",
                        style = MaterialTheme.typography.bodySmall,
                        color = textColor.copy(alpha = 0.9f),
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyConversationWelcome(buddyName: String, userName: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = if (userName.isNotBlank()) "Hey $userName! I'm $buddyName." else "Hey! I'm $buddyName, your AI Buddy.",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Tap the Mic to talk hands-free, pick a Trending Topic above, or tap Scan/Photo to snap a math problem or English passage for step-by-step help.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
