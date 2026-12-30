package com.tingjian.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.tingjian.app.data.CaptionDisplayMode
import com.tingjian.app.data.ChatMessage
import com.tingjian.app.data.LivePartialUtterance
import com.tingjian.app.engine.EngineState
import com.tingjian.app.ui.MainViewModel
import com.tingjian.app.ui.theme.TingJianColors
import com.tingjian.app.util.WeChatHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ConversationScreen(
    viewModel: MainViewModel,
    isTablet: Boolean,
    onRequestMicAndStart: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val allMessages by viewModel.conversationStore.messages.collectAsState()
    val rawPartial by viewModel.conversationStore.partial.collectAsState()
    val isListening by viewModel.isListening.collectAsState()
    val amplitude by viewModel.amplitude.collectAsState()
    val engineState by viewModel.speechEngine.engineState.collectAsState()
    val fontSizeSp by viewModel.prefs.fontSizeSp.collectAsState()
    val displayMode by viewModel.prefs.displayMode.collectAsState()
    val highContrastDark by viewModel.prefs.highContrastDark.collectAsState()
    val autoSpeaker by viewModel.prefs.autoSpeakerDistinction.collectAsState()
    val onlyShowOthers by viewModel.prefs.onlyShowOthers.collectAsState()
    val manualIsSelf by viewModel.manualSpeakerIsSelf.collectAsState()
    val hasMomVoiceprint by viewModel.prefs.hasMomVoiceprint.collectAsState()
    val audioBoost by viewModel.prefs.audioBoostEnabled.collectAsState()
    val listenError by viewModel.listenError.collectAsState()

    // Apply "只看对方" filter if enabled (great when Pad sits next to Mom's iPhone on a WeChat video call)
    val messages = remember(allMessages, onlyShowOthers) {
        if (onlyShowOthers) allMessages.filterNot { it.isSelf } else allMessages
    }
    val partial = remember(rawPartial, onlyShowOthers) {
        if (onlyShowOthers && rawPartial?.speaker?.isSelf == true) null else rawPartial
    }

    val listState = rememberLazyListState()
    var selectedMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var fullScreenText by remember { mutableStateOf<String?>(null) }
    var confirmClear by remember { mutableStateOf(false) }

    LaunchedEffect(messages.size, partial?.text, displayMode) {
        val total = messages.size + (if (partial != null) 1 else 0)
        if (total > 0) {
            listState.animateScrollToItem(total - 1)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Ultra-clear, 1-tap Top Bar designed for effortless font & mode changes on Pad & Phone
        CaptionTopBar(
            isTablet = isTablet,
            isListening = isListening,
            displayMode = displayMode,
            fontSizeSp = fontSizeSp,
            highContrastDark = highContrastDark,
            hasMomVoiceprint = hasMomVoiceprint,
            onlyShowOthers = onlyShowOthers,
            hasMessages = allMessages.isNotEmpty(),
            onToggleDisplayMode = {
                val next = if (displayMode == CaptionDisplayMode.BUBBLES) {
                    CaptionDisplayMode.SUBTITLES
                } else {
                    CaptionDisplayMode.BUBBLES
                }
                viewModel.setDisplayMode(next)
            },
            onToggleOnlyOthers = { viewModel.toggleOnlyShowOthers() },
            onDecreaseFont = { viewModel.prefs.decreaseFontSize() },
            onIncreaseFont = { viewModel.prefs.increaseFontSize() },
            onToggleTheme = { viewModel.toggleHighContrastDark() },
            onRequestClear = { confirmClear = true },
            onOpenSettings = onOpenSettings
        )

        if (!listenError.isNullOrBlank()) {
            Surface(
                color = TingJianColors.DangerRed,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = listenError!!,
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                )
            }
        }

        // Main Full-Screen Caption Canvas (~80%+ of screen!)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (messages.isEmpty() && partial == null) {
                EmptyPadCaptionGuide(
                    isListening = isListening,
                    engineState = engineState,
                    hasMomVoiceprint = hasMomVoiceprint,
                    audioBoost = audioBoost,
                    displayMode = displayMode,
                    fontSizeSp = fontSizeSp,
                    isTablet = isTablet,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else if (displayMode == CaptionDisplayMode.SUBTITLES) {
                // Full-width Giant Cinema / Teleprompter Subtitle View (best beside iPhone WeChat video or TV!)
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        horizontal = if (isTablet) 28.dp else 12.dp,
                        vertical = 14.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(messages, key = { it.id }) { msg ->
                        CinemaSubtitleRow(
                            message = msg,
                            fontSizeSp = fontSizeSp,
                            dark = highContrastDark,
                            onClick = { selectedMessage = msg }
                        )
                    }

                    partial?.let { live ->
                        item(key = "live_partial_sub") {
                            CinemaLiveSubtitleRow(
                                partial = live,
                                fontSizeSp = fontSizeSp,
                                dark = highContrastDark
                            )
                        }
                    }
                }
            } else {
                // Color-coded Left/Right Conversation Bubbles View (best for family chats & clear self vs others separation)
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        horizontal = if (isTablet) 32.dp else 14.dp,
                        vertical = 16.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(messages, key = { it.id }) { msg ->
                        ChatBubbleItem(
                            message = msg,
                            fontSizeSp = fontSizeSp,
                            dark = highContrastDark,
                            isTablet = isTablet,
                            onClick = { selectedMessage = msg }
                        )
                    }

                    partial?.let { live ->
                        item(key = "live_partial_bubble") {
                            LivePartialBubble(
                                partial = live,
                                fontSizeSp = fontSizeSp,
                                dark = highContrastDark,
                                isTablet = isTablet
                            )
                        }
                    }
                }
            }
        }

        // Bottom Dock: ONE GIANT IMPOSSIBLE-TO-MISS BUTTON (+ compact speaker toggle when in manual mode)
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 10.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = if (isTablet) 28.dp else 14.dp,
                        vertical = if (isTablet) 14.dp else 10.dp
                    ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!autoSpeaker) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SpeakerTogglePill(
                            label = "现在是：对方说话",
                            selected = !manualIsSelf,
                            activeColor = TingJianColors.PrimaryGreen,
                            onClick = { viewModel.setManualSpeaker(isSelf = false) },
                            modifier = Modifier.weight(1f)
                        )
                        SpeakerTogglePill(
                            label = "现在是：我自己说话",
                            selected = manualIsSelf,
                            activeColor = TingJianColors.SelfBlue,
                            onClick = { viewModel.setManualSpeaker(isSelf = true) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // ONE GIANT PRIMARY START / PAUSE BUTTON
                    val buttonColor by animateColorAsState(
                        targetValue = when {
                            engineState is EngineState.Loading -> Color(0xFF64748B)
                            isListening -> TingJianColors.DangerRed
                            else -> TingJianColors.PrimaryGreenBright
                        },
                        label = "listenBtnColor"
                    )

                    Button(
                        onClick = {
                            if (isListening) {
                                viewModel.stopListening()
                            } else {
                                onRequestMicAndStart()
                            }
                        },
                        enabled = engineState !is EngineState.Loading,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = buttonColor,
                            contentColor = Color.White,
                            disabledContainerColor = Color(0xFF64748B),
                            disabledContentColor = Color.White
                        ),
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(if (isTablet) 78.dp else 72.dp)
                    ) {
                        if (engineState is EngineState.Loading) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = "正在准备离线语音识别…",
                                fontSize = if (isTablet) 25.sp else 21.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        } else if (isListening) {
                            Icon(
                                imageVector = Icons.Rounded.Stop,
                                contentDescription = "暂停",
                                modifier = Modifier.size(38.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "正在听说话 · 点一下暂停",
                                fontSize = if (isTablet) 26.sp else 22.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Spacer(Modifier.width(14.dp))
                            SoundLevelBars(amplitude = amplitude)
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Mic,
                                contentDescription = "开始听",
                                modifier = Modifier.size(38.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "点一下 · 开始听说话",
                                fontSize = if (isTablet) 28.sp else 24.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }

                    // Compact Auto/Manual speaker mode button on the side (tablet)
                    if (isTablet) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (autoSpeaker) {
                                TingJianColors.PrimaryGreen.copy(alpha = 0.14f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            border = BorderStroke(
                                2.dp,
                                if (autoSpeaker) TingJianColors.PrimaryGreen else Color.Transparent
                            ),
                            modifier = Modifier
                                .height(78.dp)
                                .clickable { viewModel.toggleAutoSpeaker(!autoSpeaker) }
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = if (autoSpeaker) Icons.Rounded.AutoAwesome else Icons.Rounded.TouchApp,
                                    contentDescription = null,
                                    tint = if (autoSpeaker) TingJianColors.PrimaryGreen else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(26.dp)
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = if (autoSpeaker) "自动分人" else "手动分人",
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (autoSpeaker) TingJianColors.PrimaryGreen else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Message Action Dialog (tap any bubble or subtitle line)
    selectedMessage?.let { msg ->
        MessageActionDialog(
            message = msg,
            onDismiss = { selectedMessage = null },
            onFullScreen = {
                fullScreenText = msg.text
                selectedMessage = null
            },
            onMarkAsSelf = {
                viewModel.markMessageAsSelfAndLearn(msg)
                selectedMessage = null
            },
            onMarkAsOther = {
                viewModel.markMessageAsOther(msg)
                selectedMessage = null
            },
            onRenameSpeaker = { newName, rememberVoice ->
                viewModel.renameAndRememberSpeaker(msg, newName, rememberVoice)
                selectedMessage = null
            },
            onCopy = {
                WeChatHelper.copyToClipboard(context, msg.text)
                selectedMessage = null
            }
        )
    }

    fullScreenText?.let { text ->
        FullScreenBoardDialog(
            text = text,
            onDismiss = { fullScreenText = null }
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("要清空屏幕上的对话吗？", fontSize = 24.sp, fontWeight = FontWeight.Bold) },
            text = { Text("清空后可以像新写字板一样重新开始记录。", fontSize = 19.sp) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearConversation()
                        confirmClear = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TingJianColors.DangerRed)
                ) {
                    Text("确定清空", fontSize = 19.sp, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { confirmClear = false }) {
                    Text("先留着", fontSize = 19.sp)
                }
            }
        )
    }
}

@Composable
private fun CaptionTopBar(
    isTablet: Boolean,
    isListening: Boolean,
    displayMode: CaptionDisplayMode,
    fontSizeSp: Int,
    highContrastDark: Boolean,
    hasMomVoiceprint: Boolean,
    onlyShowOthers: Boolean,
    hasMessages: Boolean,
    onToggleDisplayMode: () -> Unit,
    onToggleOnlyOthers: () -> Unit,
    onDecreaseFont: () -> Unit,
    onIncreaseFont: () -> Unit,
    onToggleTheme: () -> Unit,
    onRequestClear: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 4.dp
    ) {
        Column {
            if (isTablet) {
                // Single crisp wide header bar for Pad (landscape or portrait)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // App title + live status dot
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isListening) TingJianColors.PrimaryGreenBright else Color(0xFF94A3B8)
                                )
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "听见",
                            fontSize = 26.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    // 1-tap View Mode toggle (气泡 vs 大字幕)
                    TopActionChip(
                        icon = if (displayMode == CaptionDisplayMode.BUBBLES) Icons.Rounded.Subtitles else Icons.Rounded.Forum,
                        label = if (displayMode == CaptionDisplayMode.BUBBLES) "切大字幕" else "切对话气泡",
                        highlighted = displayMode == CaptionDisplayMode.SUBTITLES,
                        highlightColor = TingJianColors.WarmOrange,
                        onClick = onToggleDisplayMode
                    )

                    // 1-tap "只看对方" filter when Mom's voice is enrolled
                    if (hasMomVoiceprint) {
                        TopActionChip(
                            icon = Icons.Rounded.Person,
                            label = if (onlyShowOthers) "只看对方 ✓" else "看所有人",
                            highlighted = onlyShowOthers,
                            highlightColor = TingJianColors.SelfBlue,
                            onClick = onToggleOnlyOthers
                        )
                    }

                    Spacer(Modifier.weight(1f))

                    // Giant Instant Font Size Controls
                    FontStepChip(
                        label = "字小 A-",
                        enabled = fontSizeSp > 22,
                        highlighted = false,
                        onClick = onDecreaseFont
                    )
                    Text(
                        text = "${fontSizeSp}号",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FontStepChip(
                        label = "字大 A+",
                        enabled = fontSizeSp < 72,
                        highlighted = true,
                        onClick = onIncreaseFont
                    )

                    // 1-tap Day/Night High-Contrast toggle
                    TopActionChip(
                        icon = if (highContrastDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                        label = if (highContrastDark) "白底" else "黑底护眼",
                        highlighted = highContrastDark,
                        highlightColor = Color(0xFF334155),
                        onClick = onToggleTheme
                    )

                    if (hasMessages) {
                        TopActionChip(
                            icon = Icons.Rounded.DeleteOutline,
                            label = "清屏",
                            highlighted = false,
                            highlightColor = TingJianColors.DangerRed,
                            onClick = onRequestClear
                        )
                    }

                    // Discreet Settings button
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable(onClick = onOpenSettings)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "家人设置",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            } else {
                // Clean two-row header for narrower phones so every button stays huge and tappable
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isListening) TingJianColors.PrimaryGreenBright else Color(0xFF94A3B8)
                                )
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "听见",
                            fontSize = 23.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FontStepChip(
                            label = "字小",
                            enabled = fontSizeSp > 22,
                            highlighted = false,
                            onClick = onDecreaseFont
                        )
                        FontStepChip(
                            label = "字大",
                            enabled = fontSizeSp < 72,
                            highlighted = true,
                            onClick = onIncreaseFont
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable(onClick = onOpenSettings)
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Settings,
                                contentDescription = "家人设置",
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        TopActionChip(
                            icon = if (displayMode == CaptionDisplayMode.BUBBLES) Icons.Rounded.Subtitles else Icons.Rounded.Forum,
                            label = if (displayMode == CaptionDisplayMode.BUBBLES) "切大字幕" else "切对话气泡",
                            highlighted = displayMode == CaptionDisplayMode.SUBTITLES,
                            highlightColor = TingJianColors.WarmOrange,
                            onClick = onToggleDisplayMode
                        )
                    }
                    if (hasMomVoiceprint) {
                        item {
                            TopActionChip(
                                icon = Icons.Rounded.Person,
                                label = if (onlyShowOthers) "只看对方 ✓" else "看所有人",
                                highlighted = onlyShowOthers,
                                highlightColor = TingJianColors.SelfBlue,
                                onClick = onToggleOnlyOthers
                            )
                        }
                    }
                    item {
                        TopActionChip(
                            icon = if (highContrastDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            label = if (highContrastDark) "白底" else "黑底护眼",
                            highlighted = highContrastDark,
                            highlightColor = Color(0xFF334155),
                            onClick = onToggleTheme
                        )
                    }
                    if (hasMessages) {
                        item {
                            TopActionChip(
                                icon = Icons.Rounded.DeleteOutline,
                                label = "清屏",
                                highlighted = false,
                                highlightColor = TingJianColors.DangerRed,
                                onClick = onRequestClear
                            )
                        }
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
        }
    }
}

@Composable
private fun FontStepChip(
    label: String,
    enabled: Boolean,
    highlighted: Boolean,
    onClick: () -> Unit
) {
    val bg = when {
        !enabled -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        highlighted -> TingJianColors.PrimaryGreen
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val fg = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
        highlighted -> Color.White
        else -> MaterialTheme.colorScheme.onSurface
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = 18.sp,
            fontWeight = FontWeight.ExtraBold
        )
    }
}

@Composable
private fun TopActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    highlighted: Boolean,
    highlightColor: Color,
    onClick: () -> Unit
) {
    val bg = if (highlighted) highlightColor else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (highlighted) Color.White else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            color = fg,
            fontSize = 16.sp,
            fontWeight = FontWeight.ExtraBold
        )
    }
}

@Composable
private fun EmptyPadCaptionGuide(
    isListening: Boolean,
    engineState: EngineState,
    hasMomVoiceprint: Boolean,
    audioBoost: Boolean,
    displayMode: CaptionDisplayMode,
    fontSizeSp: Int,
    isTablet: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .widthIn(max = 720.dp)
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Box(
            modifier = Modifier
                .size(if (isTablet) 104.dp else 84.dp)
                .clip(CircleShape)
                .background(
                    if (isListening) TingJianColors.PrimaryGreen.copy(alpha = 0.16f)
                    else MaterialTheme.colorScheme.surfaceVariant
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Mic,
                contentDescription = null,
                tint = if (isListening) TingJianColors.PrimaryGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(if (isTablet) 56.dp else 46.dp)
            )
        }

        Text(
            text = when {
                engineState is EngineState.Error -> engineState.message
                isListening -> "正在听声音，请说话或打开手机外放…"
                else -> "点下方绿色大按钮\n说话和视频外放立刻变大字"
            },
            fontSize = fontSizeSp.coerceIn(26, 44).sp,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            lineHeight = (fontSizeSp.coerceIn(26, 44) * 1.35f).sp
        )

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "• 放在苹果手机或电视旁：打微信视频（开免提）或看视频时，字幕实时显示在这块屏幕上",
                    fontSize = if (isTablet) 20.sp else 17.sp,
                    lineHeight = if (isTablet) 30.sp else 25.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (hasMomVoiceprint) {
                        "• 已记住妈妈声音：自己说显示蓝色，别人说自动按不同颜色分开"
                    } else {
                        "• 点任何一句话就能标记「我自己」或记住家人名字（如儿子/女儿），颜色清晰区分"
                    },
                    fontSize = if (isTablet) 20.sp else 17.sp,
                    lineHeight = if (isTablet) 30.sp else 25.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "• 顶部「字大 / 字小」随时改字号 · 外放收音增强：${if (audioBoost) "已开启" else "关闭"} · 当前视图：${if (displayMode == CaptionDisplayMode.SUBTITLES) "大字幕模式" else "对话气泡"}",
                    fontSize = if (isTablet) 18.sp else 16.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * Full-width cinema / teleprompter row for effortless sideways glancing from an iPhone video call or TV.
 */
@Composable
private fun CinemaSubtitleRow(
    message: ChatMessage,
    fontSizeSp: Int,
    dark: Boolean,
    onClick: () -> Unit
) {
    val style = TingJianColors.speakerStyle(
        isSelf = message.isSelf,
        colorIndex = message.colorIndex,
        dark = dark
    )
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = style.cardBg,
        border = BorderStroke(2.dp, style.borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.Top
        ) {
            // Bold speaker badge on the left
            Box(
                modifier = Modifier
                    .padding(top = 4.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(style.badgeBg)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = message.speakerName,
                    color = style.badgeText,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            Spacer(Modifier.width(14.dp))
            Text(
                text = message.text,
                fontSize = (fontSizeSp + 4).coerceAtMost(74).sp,
                lineHeight = ((fontSizeSp + 4).coerceAtMost(74) * 1.28f).sp,
                fontWeight = FontWeight.ExtraBold,
                color = style.bodyText,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun CinemaLiveSubtitleRow(
    partial: LivePartialUtterance,
    fontSizeSp: Int,
    dark: Boolean
) {
    val style = TingJianColors.speakerStyle(
        isSelf = partial.speaker.isSelf,
        colorIndex = partial.speaker.colorIndex,
        dark = dark
    )
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = style.cardBg,
        border = BorderStroke(3.5.dp, style.borderColor),
        shadowElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 4.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(style.badgeBg)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "${partial.speaker.displayName}…",
                    color = style.badgeText,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            Spacer(Modifier.width(14.dp))
            Text(
                text = partial.text,
                fontSize = (fontSizeSp + 6).coerceAtMost(76).sp,
                lineHeight = ((fontSizeSp + 6).coerceAtMost(76) * 1.28f).sp,
                fontWeight = FontWeight.ExtraBold,
                color = style.bodyText,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun ChatBubbleItem(
    message: ChatMessage,
    fontSizeSp: Int,
    dark: Boolean,
    isTablet: Boolean,
    onClick: () -> Unit
) {
    val style = TingJianColors.speakerStyle(
        isSelf = message.isSelf,
        colorIndex = message.colorIndex,
        dark = dark
    )
    val timeStr = remember(message.timestampMs) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(message.timestampMs))
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.isSelf) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 22.dp,
                topEnd = 22.dp,
                bottomStart = if (message.isSelf) 22.dp else 6.dp,
                bottomEnd = if (message.isSelf) 6.dp else 22.dp
            ),
            color = style.cardBg,
            border = BorderStroke(2.5.dp, style.borderColor),
            shadowElevation = 2.dp,
            modifier = Modifier
                .widthIn(min = 200.dp, max = if (isTablet) 820.dp else 340.dp)
                .clickable(onClick = onClick)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(style.badgeBg)
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (message.isSelf) Icons.Rounded.RecordVoiceOver else Icons.Rounded.Person,
                                contentDescription = null,
                                tint = style.badgeText,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = message.speakerName,
                                color = style.badgeText,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }

                    Text(
                        text = timeStr,
                        fontSize = 15.sp,
                        color = style.bodyText.copy(alpha = 0.65f)
                    )
                }

                Text(
                    text = message.text,
                    fontSize = fontSizeSp.sp,
                    lineHeight = (fontSizeSp * 1.32f).sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = style.bodyText
                )
            }
        }
    }
}

@Composable
private fun LivePartialBubble(
    partial: LivePartialUtterance,
    fontSizeSp: Int,
    dark: Boolean,
    isTablet: Boolean
) {
    val style = TingJianColors.speakerStyle(
        isSelf = partial.speaker.isSelf,
        colorIndex = partial.speaker.colorIndex,
        dark = dark
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (partial.speaker.isSelf) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = style.cardBg.copy(alpha = 0.92f),
            border = BorderStroke(3.5.dp, style.borderColor),
            modifier = Modifier.widthIn(min = 220.dp, max = if (isTablet) 820.dp else 340.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(style.borderColor)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${partial.speaker.displayName} · 正在说话…",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = style.borderColor
                    )
                }
                Text(
                    text = partial.text,
                    fontSize = fontSizeSp.sp,
                    lineHeight = (fontSizeSp * 1.32f).sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = style.bodyText
                )
            }
        }
    }
}

@Composable
private fun SpeakerTogglePill(
    label: String,
    selected: Boolean,
    activeColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) activeColor else MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
            fontSize = 18.sp,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 10.dp)
        )
    }
}

@Composable
private fun SoundLevelBars(amplitude: Float) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val factors = listOf(0.45f, 0.9f, 1.0f, 0.7f)
        factors.forEach { factor ->
            val barH = (10 + (amplitude * factor * 26f)).coerceIn(8f, 34f)
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .height(barH.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color.White)
            )
        }
    }
}

@Composable
private fun MessageActionDialog(
    message: ChatMessage,
    onDismiss: () -> Unit,
    onFullScreen: () -> Unit,
    onMarkAsSelf: () -> Unit,
    onMarkAsOther: () -> Unit,
    onRenameSpeaker: (newName: String, rememberVoice: Boolean) -> Unit,
    onCopy: () -> Unit
) {
    var showRenameInput by remember { mutableStateOf(false) }
    var nameInput by remember { mutableStateOf(message.speakerName) }
    var rememberVoiceprint by remember { mutableStateOf(message.embedding != null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "这句话的操作（${message.speakerName}）",
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "“${message.text}”",
                    fontSize = 19.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3
                )

                if (showRenameInput) {
                    Text("点个常用称呼，或自己输入：", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    val presets = listOf("儿子", "女儿", "老伴", "儿媳", "女婿", "孙子", "孙女", "医生")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(presets) { preset ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = TingJianColors.PrimaryGreen.copy(alpha = 0.14f),
                                modifier = Modifier.clickable {
                                    onRenameSpeaker(preset, rememberVoiceprint)
                                }
                            ) {
                                Text(
                                    text = preset,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = TingJianColors.PrimaryGreen,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        singleLine = true,
                        label = { Text("说话人称呼") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (message.embedding != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { rememberVoiceprint = !rememberVoiceprint }
                        ) {
                            Checkbox(
                                checked = rememberVoiceprint,
                                onCheckedChange = { rememberVoiceprint = it }
                            )
                            Text(
                                text = "永久记住TA的声音（以后视频或聊天自动标名字）",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Button(
                        onClick = { onRenameSpeaker(nameInput, rememberVoiceprint) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        Text("保存称呼", fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                    }
                } else {
                    ActionSheetButton(
                        icon = Icons.Rounded.Fullscreen,
                        label = "全屏超大字展示",
                        containerColor = TingJianColors.PrimaryGreen,
                        onClick = onFullScreen
                    )

                    if (!message.isSelf) {
                        ActionSheetButton(
                            icon = Icons.Rounded.RecordVoiceOver,
                            label = "这是我自己说的（记住妈妈声音）",
                            containerColor = TingJianColors.SelfBlue,
                            onClick = onMarkAsSelf
                        )
                    } else {
                        ActionSheetButton(
                            icon = Icons.Rounded.Person,
                            label = "改成「对方说的」",
                            containerColor = TingJianColors.WarmOrange,
                            onClick = onMarkAsOther
                        )
                    }

                    ActionSheetButton(
                        icon = Icons.Rounded.Edit,
                        label = "标为家人名字并记住声音（如儿子/女儿）",
                        containerColor = Color(0xFF0F766E),
                        onClick = { showRenameInput = true }
                    )

                    OutlinedButton(
                        onClick = onCopy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("复制文字", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("关闭", fontSize = 19.sp, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun ActionSheetButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    containerColor: Color,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = containerColor, contentColor = Color.White),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
fun FullScreenBoardDialog(
    text: String,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = Color(0xFF000000),
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(28.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TingJianColors.DangerRed,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.height(60.dp)
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "关闭", modifier = Modifier.size(30.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("关闭大字板", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = text,
                        color = Color(0xFFFEF08A),
                        fontSize = 62.sp,
                        lineHeight = 82.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
