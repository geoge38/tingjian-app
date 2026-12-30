package com.tingjian.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.OndemandVideo
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tingjian.app.service.FloatingSubtitleService
import com.tingjian.app.ui.MainViewModel
import com.tingjian.app.ui.theme.TingJianColors
import com.tingjian.app.util.PermissionHelper

@Composable
fun FamilySettingsScreen(
    viewModel: MainViewModel,
    hasMicPermission: Boolean,
    hasOverlayPermission: Boolean,
    onRequestMicPermission: () -> Unit,
    onRequestMicAndEnrollMom: () -> Unit,
    onRequestMicAndEnrollFamily: (String) -> Unit,
    onStartPadVideoFloating: () -> Unit,
    onStopFloatingSubtitles: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val hasMomVoiceprint by viewModel.prefs.hasMomVoiceprint.collectAsState()
    val familyProfiles by viewModel.prefs.familyVoiceProfiles.collectAsState()
    val enrollment by viewModel.enrollmentState.collectAsState()
    val momThreshold by viewModel.prefs.momThreshold.collectAsState()
    val fontSizeSp by viewModel.prefs.fontSizeSp.collectAsState()
    val highContrastDark by viewModel.prefs.highContrastDark.collectAsState()
    val keepScreenOn by viewModel.prefs.keepScreenOn.collectAsState()
    val autoStartListening by viewModel.prefs.autoStartListening.collectAsState()
    val audioBoost by viewModel.prefs.audioBoostEnabled.collectAsState()
    val floatingState by FloatingSubtitleService.state.collectAsState()
    val hasBatteryIgnored = PermissionHelper.isIgnoringBatteryOptimizations(context)

    var familyNameInput by remember { mutableStateOf("儿子") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Header with large Back button
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 4.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onBack,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "返回")
                    Spacer(Modifier.width(4.dp))
                    Text("返回字幕页", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                }
                Spacer(Modifier.width(14.dp))
                Text(
                    text = "家人设置（一次性配好）",
                    fontSize = 23.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Section 1: Dedicated Pad Quick Habits
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(2.dp, TingJianColors.PrimaryGreen),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "平板摆在身边使用习惯（推荐全开）",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = TingJianColors.PrimaryGreen
                    )

                    SettingToggleRow(
                        title = "打开软件自动开始听（免点按钮）",
                        subtitle = "开启后，妈妈只要点桌面「听见」图标就立刻出字幕，完全不用再找按钮",
                        checked = autoStartListening,
                        onCheckedChange = { viewModel.prefs.setAutoStartListening(it) }
                    )

                    SettingToggleRow(
                        title = "手机外放 / 电视收音增强",
                        subtitle = "柔和放大旁边苹果手机微信视频外放和电视的人声，同时防近距离破音",
                        checked = audioBoost,
                        onCheckedChange = { viewModel.prefs.setAudioBoostEnabled(it) }
                    )

                    SettingToggleRow(
                        title = "屏幕常亮不自动熄屏",
                        subtitle = "平板放在桌边当字幕屏时一直亮着，不会中途黑屏",
                        checked = keepScreenOn,
                        onCheckedChange = { viewModel.prefs.setKeepScreenOn(it) }
                    )

                    SettingToggleRow(
                        title = "极黑高对比护眼模式",
                        subtitle = "纯黑底+亮白/亮黄大字，放在手机旁扫一眼更省力不刺眼",
                        checked = highContrastDark,
                        onCheckedChange = { viewModel.prefs.setHighContrastDark(it) }
                    )

                    Column {
                        Text(
                            text = "默认字幕字号：${fontSizeSp}号（拖动即可实时预览）",
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Slider(
                            value = fontSizeSp.toFloat(),
                            onValueChange = { viewModel.prefs.setFontSizeSp(it.toInt()) },
                            valueRange = 22f..72f,
                            steps = 11
                        )
                        Text(
                            text = "示例：妈，今晚想吃什么呀？",
                            fontSize = fontSizeSp.coerceIn(22, 52).sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Section 2: Mom Voiceprint Enrollment
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(2.dp, TingJianColors.SelfBlue),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.RecordVoiceOver,
                                contentDescription = null,
                                tint = TingJianColors.SelfBlue,
                                modifier = Modifier.size(32.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "1. 记住妈妈的声音（我自己）",
                                fontSize = 22.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (hasMomVoiceprint) TingJianColors.PrimaryGreen else Color(0xFF64748B)
                        ) {
                            Text(
                                text = if (hasMomVoiceprint) "已录入 ✓" else "未录入",
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Text(
                        text = "录 6 秒妈妈平时说话的声音（纯本地保存）。录好后，妈妈自己说的话自动标为「右侧蓝色 · 我自己」，打苹果手机微信视频时还可一键「只看对方」。",
                        fontSize = 16.sp,
                        lineHeight = 24.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = TingJianColors.SelfBlue.copy(alpha = 0.09f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "朗读示例：\n“今天天气真不错，我想和家人聊聊天，放在旁边看大字字幕非常清楚。”",
                            fontSize = 19.sp,
                            lineHeight = 28.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(14.dp)
                        )
                    }

                    if (enrollment.isRecording && enrollment.isForMom) {
                        LinearProgressIndicator(
                            progress = { (enrollment.progressSeconds / 6f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(12.dp),
                            color = TingJianColors.SelfBlue
                        )
                        Text(
                            text = "正在录妈妈声音… ${enrollment.progressSeconds.toInt()} / 6 秒",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = TingJianColors.SelfBlue
                        )
                    }

                    if (enrollment.statusMessage.isNotBlank() && enrollment.isForMom) {
                        Text(
                            text = enrollment.statusMessage,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (enrollment.isSuccess) TingJianColors.PrimaryGreen else TingJianColors.WarmOrange
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                if (enrollment.isRecording && enrollment.isForMom) {
                                    viewModel.stopEnrollment()
                                } else {
                                    onRequestMicAndEnrollMom()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (enrollment.isRecording && enrollment.isForMom) {
                                    TingJianColors.DangerRed
                                } else {
                                    TingJianColors.SelfBlue
                                },
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(60.dp)
                        ) {
                            Icon(
                                imageVector = if (enrollment.isRecording && enrollment.isForMom) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                contentDescription = null,
                                modifier = Modifier.size(26.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (enrollment.isRecording && enrollment.isForMom) {
                                    "停止录音"
                                } else if (hasMomVoiceprint) {
                                    "重新录 6 秒"
                                } else {
                                    "开始录 6 秒妈妈声音"
                                },
                                fontSize = 19.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }

                        if (hasMomVoiceprint && !enrollment.isRecording) {
                            OutlinedButton(
                                onClick = { viewModel.clearMomVoiceprint() },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.height(60.dp)
                            ) {
                                Text("清除", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    if (hasMomVoiceprint) {
                        Text(
                            text = "妈妈声音灵敏度（把妈妈认成别人就选「宽松」，把别人认成妈妈就选「严格」）：",
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("宽松" to 0.34f, "标准" to 0.42f, "严格" to 0.50f).forEach { (label, value) ->
                                val selected = kotlin.math.abs(momThreshold - value) < 0.04f
                                Button(
                                    onClick = { viewModel.prefs.setMomThreshold(value) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (selected) TingJianColors.SelfBlue else MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(label, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            // Section 3: Named Family Voiceprints (e.g., Son, Daughter, Spouse)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(2.dp, Color(0xFF0F766E)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.Group,
                            contentDescription = null,
                            tint = Color(0xFF0F766E),
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "2. 记住常聊天的家人声音（可选）",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    Text(
                        text = "录 6 秒家人的声音（甚至可以直接开着苹果手机微信视频外放对着平板录！），以后他们一说话，平板就直接显示「儿子 / 女儿 / 老伴」和专属颜色！",
                        fontSize = 16.sp,
                        lineHeight = 24.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(listOf("儿子", "女儿", "老伴", "儿媳", "女婿", "孙子", "孙女")) { preset ->
                            val selected = familyNameInput == preset
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) Color(0xFF0F766E) else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.clickable { familyNameInput = preset }
                            ) {
                                Text(
                                    text = preset,
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = familyNameInput,
                        onValueChange = { familyNameInput = it },
                        singleLine = true,
                        label = { Text("要记住的家人称呼") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (enrollment.isRecording && !enrollment.isForMom) {
                        LinearProgressIndicator(
                            progress = { (enrollment.progressSeconds / 6f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(12.dp),
                            color = Color(0xFF0F766E)
                        )
                        Text(
                            text = "正在录「${enrollment.targetLabel}」的声音… ${enrollment.progressSeconds.toInt()} / 6 秒",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0F766E)
                        )
                    }

                    if (enrollment.statusMessage.isNotBlank() && !enrollment.isForMom) {
                        Text(
                            text = enrollment.statusMessage,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (enrollment.isSuccess) TingJianColors.PrimaryGreen else TingJianColors.WarmOrange
                        )
                    }

                    Button(
                        onClick = {
                            if (enrollment.isRecording && !enrollment.isForMom) {
                                viewModel.stopEnrollment()
                            } else {
                                onRequestMicAndEnrollFamily(familyNameInput)
                            }
                        },
                        enabled = familyNameInput.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (enrollment.isRecording && !enrollment.isForMom) {
                                TingJianColors.DangerRed
                            } else {
                                Color(0xFF0F766E)
                            },
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp)
                    ) {
                        Icon(
                            imageVector = if (enrollment.isRecording && !enrollment.isForMom) Icons.Rounded.Stop else Icons.Rounded.Mic,
                            contentDescription = null,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (enrollment.isRecording && !enrollment.isForMom) {
                                "停止录音"
                            } else {
                                "录 6 秒记住「${familyNameInput.ifBlank { "家人" }}」的声音"
                            },
                            fontSize = 19.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    if (familyProfiles.isNotEmpty()) {
                        Text("已记住的家人：", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        familyProfiles.forEach { profile ->
                            val style = TingJianColors.speakerStyle(
                                isSelf = false,
                                colorIndex = profile.colorIndex,
                                dark = highContrastDark
                            )
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = style.cardBg,
                                border = BorderStroke(1.5.dp, style.borderColor),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(style.badgeBg)
                                            .padding(horizontal = 12.dp, vertical = 5.dp)
                                    ) {
                                        Text(
                                            text = profile.name,
                                            color = style.badgeText,
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { viewModel.removeFamilyVoiceprint(profile.id) },
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除")
                                        Spacer(Modifier.width(4.dp))
                                        Text("删除", fontSize = 16.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Section 4: Permission Checklist
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "权限检查",
                        fontSize = 21.sp,
                        fontWeight = FontWeight.ExtraBold
                    )

                    PermissionCheckRow(
                        title = "1. 麦克风权限（必需）",
                        subtitle = "用于实时识别旁边说话、手机外放和电视声音",
                        granted = hasMicPermission,
                        onGrant = onRequestMicPermission
                    )

                    PermissionCheckRow(
                        title = "2. 允许后台不休眠（推荐）",
                        subtitle = "防止平板长时间摆放时系统省电限制录音",
                        granted = hasBatteryIgnored,
                        onGrant = { PermissionHelper.openBatteryOptimizationSettings(context) }
                    )
                }
            }

            // Section 5: Optional Pad-local Floating Subtitle (when watching videos directly ON this Pad)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.OndemandVideo,
                            contentDescription = null,
                            tint = TingJianColors.WarmOrange,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "备用：在这台平板本机看视频出悬浮字幕",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Text(
                        text = "如果有时直接用这台安卓平板看抖音/新闻视频，可点这里开启本机悬浮字幕（需授予悬浮窗权限）。",
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!hasOverlayPermission) {
                        OutlinedButton(
                            onClick = { PermissionHelper.openOverlaySettings(context) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("先开启悬浮窗权限", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        }
                    } else if (floatingState.isRunning) {
                        Button(
                            onClick = onStopFloatingSubtitles,
                            colors = ButtonDefaults.buttonColors(containerColor = TingJianColors.DangerRed),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.StopCircle, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("关闭本机悬浮字幕", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Button(
                            onClick = onStartPadVideoFloating,
                            colors = ButtonDefaults.buttonColors(containerColor = TingJianColors.WarmOrange),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("开启本机看视频悬浮字幕", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
            Text(
                subtitle,
                fontSize = 15.sp,
                lineHeight = 22.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun PermissionCheckRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    onGrant: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (granted) {
            TingJianColors.PrimaryGreen.copy(alpha = 0.08f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        },
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                    contentDescription = null,
                    tint = if (granted) TingJianColors.PrimaryGreen else TingJianColors.WarmOrange,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(24.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(title, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                    Text(
                        subtitle,
                        fontSize = 15.sp,
                        lineHeight = 21.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            if (granted) {
                Text(
                    text = "已开启",
                    color = TingJianColors.PrimaryGreen,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            } else {
                Button(
                    onClick = onGrant,
                    colors = ButtonDefaults.buttonColors(containerColor = TingJianColors.WarmOrange),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("去开启", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
