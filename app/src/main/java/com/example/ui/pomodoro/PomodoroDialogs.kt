package com.example.ui.pomodoro

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.MemoItem
import com.example.system.AmbientSoundPreset
import com.example.system.CompletedSessionSummary
import com.example.system.DistractionAlert
import com.example.system.ImportedAmbientTrack
import com.example.system.atelierImeNavigationPadding
import com.example.ui.components.AtelierDialog
import com.example.ui.components.AtelierOutlinedButton
import com.example.ui.components.AtelierPrimaryButton
import com.example.ui.components.AtelierTextField
import com.example.ui.components.AtelierTonalButton
import com.example.ui.components.atelierHorizonGlow
import com.example.ui.components.parseCategoryInkColor
import com.example.ui.theme.CampusDepth
import com.example.ui.theme.CampusMotion
import com.example.ui.theme.CampusShapeTokens
import com.example.ui.theme.ChronoTypography
import com.example.ui.theme.EmphasizedTypography
import com.example.ui.theme.LocalExtendedColors
import com.example.ui.theme.LocalReducedMotion
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Soundscape Studio Bottom Sheet:
 * 44.1kHz Stereo procedural soundscapes + imported local audio tracks (SAF OpenDocument),
 * master switch, timer-sync toggle, and independent volume slider.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AmbientSoundBottomSheet(
    ambientEnabled: Boolean,
    selectedPreset: AmbientSoundPreset,
    selectedLocalAudioId: String?,
    importedTracks: List<ImportedAmbientTrack>,
    syncWithTimer: Boolean,
    volume: Float,
    accentColor: Color,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectPreset: (AmbientSoundPreset) -> Unit,
    onImportLocalAudio: (Uri) -> Unit,
    onSelectLocalTrack: (String) -> Unit,
    onRenameLocalTrack: (String, String) -> Unit,
    onDeleteLocalTrack: (String) -> Unit,
    onToggleSyncWithTimer: (Boolean) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val volumePercent = (volume * 100f).roundToInt().coerceIn(0, 100)
    var renamingTrack by remember { mutableStateOf<ImportedAmbientTrack?>(null) }
    var renameText by remember { mutableStateOf("") }

    val openAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            onImportLocalAudio(uri)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = CampusShapeTokens.extraLargeTop,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp,
        dragHandle = { AtelierSheetDragBar() }
    ) {
        com.example.system.SyncDialogImmersiveSystemBars()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .atelierImeNavigationPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header + Master Switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = accentColor.copy(alpha = 0.14f),
                        shape = CircleShape,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (ambientEnabled) {
                                LiveSoundscapeMiniBars(
                                    isPlaying = true,
                                    color = accentColor,
                                    maxBarHeight = 14.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.GraphicEq,
                                    contentDescription = null,
                                    tint = accentColor,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                    Column {
                        Text(
                            text = "SOUNDSCAPE STUDIO",
                            style = ChronoTypography.eyebrowCode,
                            color = accentColor
                        )
                        Text(
                            text = "专注声景与本地音效",
                            style = EmphasizedTypography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Switch(
                    checked = ambientEnabled,
                    onCheckedChange = onToggleEnabled,
                    modifier = Modifier.testTag("ambient_master_switch")
                )
            }

            // Independent Volume Slider
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = CampusDepth.editorialCardContainer(),
                border = CampusDepth.hairlineBorder(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.VolumeUp,
                                contentDescription = "环境音音量",
                                tint = accentColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "独立音量调节",
                                style = EmphasizedTypography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "$volumePercent%",
                            style = ChronoTypography.telemetryPill,
                            color = accentColor
                        )
                    }
                    Slider(
                        value = volume,
                        onValueChange = onVolumeChange,
                        valueRange = 0.05f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = accentColor,
                            activeTrackColor = accentColor,
                            inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ambient_volume_slider")
                    )
                }
            }

            // Pomodoro Start/Pause/Stop Linkage Switch
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = CampusDepth.editorialCardContainer(),
                border = CampusDepth.hairlineBorder(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "随番茄钟启停联动",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "暂停或结束专注时自动暂停音效，继续专注时恢复",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = syncWithTimer,
                        onCheckedChange = onToggleSyncWithTimer,
                        modifier = Modifier.testTag("ambient_timer_sync_switch")
                    )
                }
            }

            // Built-in 4 High-Warmth Procedural Soundscapes
            Text(
                text = "内置柔和声景",
                style = EmphasizedTypography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AmbientSoundPreset.entries.forEach { preset ->
                    val isSelected = selectedLocalAudioId == null && selectedPreset == preset
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = if (isSelected) {
                            accentColor.copy(alpha = 0.12f)
                        } else {
                            CampusDepth.editorialCardContainer()
                        },
                        border = CampusDepth.hairlineBorder(
                            highlightColor = if (isSelected) accentColor.copy(alpha = 0.55f) else null
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .clickable(role = Role.RadioButton) { onSelectPreset(preset) }
                            .testTag("ambient_preset_${preset.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = preset.label,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (isSelected) accentColor else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = preset.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isSelected && ambientEnabled) {
                                Surface(
                                    color = accentColor.copy(alpha = 0.16f),
                                    shape = CampusShapeTokens.pill
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    ) {
                                        LiveSoundscapeMiniBars(
                                            isPlaying = true,
                                            color = accentColor,
                                            maxBarHeight = 10.dp
                                        )
                                        Text(
                                            text = "播放中",
                                            style = ChronoTypography.eyebrowCode,
                                            color = accentColor
                                        )
                                    }
                                }
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = "播放${preset.label}",
                                    tint = if (isSelected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Local Imported Audio Tracks Section
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "本地音频 (${importedTracks.size})",
                    style = EmphasizedTypography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                AtelierOutlinedButton(
                    text = "导入音频",
                    icon = Icons.Filled.Add,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    onClick = { openAudioLauncher.launch(arrayOf("audio/*")) },
                    modifier = Modifier.testTag("ambient_import_local_btn")
                )
            }

            if (importedTracks.isEmpty()) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = CampusDepth.editorialCardContainer(),
                    border = CampusDepth.hairlineBorder(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable(role = Role.Button) { openAudioLauncher.launch(arrayOf("audio/*")) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LibraryMusic,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "支持导入 .mp3 / .wav / .m4a / .ogg 雨声或纯音乐，支持无缝循环播放与重命名。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    importedTracks.forEach { track ->
                        val isSelected = selectedLocalAudioId == track.id
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = if (isSelected) {
                                accentColor.copy(alpha = 0.12f)
                            } else {
                                CampusDepth.editorialCardContainer()
                            },
                            border = CampusDepth.hairlineBorder(
                                highlightColor = if (isSelected) accentColor.copy(alpha = 0.55f) else null
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .clickable(role = Role.RadioButton) { onSelectLocalTrack(track.id) }
                                .testTag("ambient_local_track_${track.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.LibraryMusic,
                                        contentDescription = null,
                                        tint = if (isSelected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = track.title,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (isSelected) accentColor else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (isSelected && ambientEnabled) "本地音频 · 循环播放中" else "本地音频 · 点击循环播放",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (isSelected && ambientEnabled) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = {
                                            renamingTrack = track
                                            renameText = track.title
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Edit,
                                            contentDescription = "重命名音频",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteLocalTrack(track.id) }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = "删除音频",
                                            tint = MaterialTheme.colorScheme.error.copy(alpha = 0.85f),
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    renamingTrack?.let { track ->
        AtelierDialog(
            onDismissRequest = { renamingTrack = null },
            title = "重命名本地音频",
            actions = {
                TextButton(
                    onClick = { renamingTrack = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("取消")
                }
                AtelierPrimaryButton(
                    text = "保存",
                    onClick = {
                        onRenameLocalTrack(track.id, renameText)
                        renamingTrack = null
                    }
                )
            }
        ) {
            AtelierTextField(
                value = renameText,
                onValueChange = { renameText = it.take(48) },
                placeholder = "输入音频名称"
            )
        }
    }
}

/**
 * Abandon focus session dialog styled with AtelierDialog.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AbandonFocusDialog(
    onDismiss: () -> Unit,
    onConfirmAbandon: (String) -> Unit
) {
    val presetReasons = remember { listOf("走神", "被消息打断", "临时有事", "精力不足", "自定义") }
    var selectedReason by rememberSaveable { mutableStateOf("走神") }
    var customReasonText by rememberSaveable { mutableStateOf("") }

    AtelierDialog(
        onDismissRequest = onDismiss,
        title = "放弃本轮专注？",
        actions = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("继续专注")
            }
            Button(
                onClick = {
                    val finalReason = if (selectedReason == "自定义") {
                        customReasonText.trim().ifEmpty { "自定义中断" }
                    } else {
                        selectedReason
                    }
                    onConfirmAbandon(finalReason)
                },
                shape = CampusShapeTokens.pill,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("abandon_confirm_btn")
            ) {
                Text("确认放弃并记录", style = EmphasizedTypography.labelLarge)
            }
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = "记录中断原因便于后续复盘与节奏优化：",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                presetReasons.forEach { reason ->
                    val selected = selectedReason == reason
                    Surface(
                        shape = CampusShapeTokens.pill,
                        color = if (selected) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainer
                        },
                        border = CampusDepth.hairlineBorder(
                            highlightColor = if (selected) MaterialTheme.colorScheme.error.copy(alpha = 0.55f) else null
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(CampusShapeTokens.pill)
                            .clickable(role = Role.RadioButton) { selectedReason = reason }
                            .testTag("abandon_reason_chip_$reason")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = reason,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }

            if (selectedReason == "自定义") {
                AtelierTextField(
                    value = customReasonText,
                    onValueChange = { customReasonText = it.take(60) },
                    placeholder = "例如：临时接了个电话",
                    modifier = Modifier.testTag("abandon_reason_custom_input")
                )
            }
        }
    }
}

/**
 * Strict Mode distraction alert styled with AtelierDialog.
 */
@Composable
fun StrictModeDistractionDialog(
    alert: DistractionAlert,
    onDismiss: () -> Unit
) {
    AtelierDialog(
        onDismissRequest = onDismiss,
        title = "严格模式分心提醒",
        actions = {
            AtelierPrimaryButton(
                text = "收心继续专注",
                onClick = onDismiss,
                modifier = Modifier.testTag("strict_distraction_confirm_btn")
            )
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "检测到你在专注期间切出应用约 ${alert.awaySeconds} 秒，已记为 1 次分心。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Surface(
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f),
                shape = MaterialTheme.shapes.medium,
                border = CampusDepth.hairlineBorder(highlightColor = MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "本轮累计分心：${alert.totalSessionDistractions} 次 · 放下干扰，立刻回到心流！",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        }
    }
}

/**
 * Keynote-grade Focus Completion Ceremony Modal:
 * - Restrained expanding concentric hairline ripple halo + spring-settled checkmark seal
 * - Tabular hero duration seal (`+Xm`)
 * - Optional reflection note + instant next-round launch
 */
@Composable
fun FocusSessionSummaryDialog(
    summary: CompletedSessionSummary,
    onSaveSummary: (reflectionNote: String, completeBoundMemo: MemoItem?) -> Unit,
    onStartNextRound: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val reducedMotion = LocalReducedMotion.current
    val extendedColors = LocalExtendedColors.current

    var reflectionNote by remember(summary.recordId) { mutableStateOf("") }
    var checkOffMemo by remember(summary.recordId) { mutableStateOf(false) }
    val memo = summary.boundMemo
    val canCheckOffMemo = memo != null && !memo.isCompleted

    LaunchedEffect(summary.recordId) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .widthIn(max = 440.dp),
            shape = CampusShapeTokens.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = CampusDepth.hairlineBorder(emphasis = true),
            shadowElevation = CampusDepth.floatingShadowElevation(),
            tonalElevation = 0.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .atelierHorizonGlow(intensity = 0.85f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Restrained Ceremonial Expanding Halo + Spring Checkmark Seal
                FocusCompletionCeremonyEmblem(
                    accentColor = extendedColors.success,
                    onAccentColor = extendedColors.onSuccess,
                    reducedMotion = reducedMotion
                )

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "SESSION COMPLETE",
                        style = ChronoTypography.eyebrowCode,
                        color = extendedColors.success
                    )
                    Text(
                        text = "本轮专注圆满完成",
                        style = EmphasizedTypography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                // Hero Tabular Duration Seal
                Surface(
                    color = CampusDepth.editorialCardContainer(),
                    shape = MaterialTheme.shapes.large,
                    border = CampusDepth.hairlineBorder(
                        highlightColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.30f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = "+${summary.focusedMinutes}",
                                style = ChronoTypography.heroClock.copy(fontSize = 42.sp, lineHeight = 46.sp),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "分钟",
                                style = EmphasizedTypography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(bottom = 5.dp)
                            )
                        }

                        Text(
                            text = buildString {
                                append(summary.modeLabel)
                                if (summary.distractionCount > 0) {
                                    append(" · 严格模式分心 ${summary.distractionCount} 次")
                                } else {
                                    append(" · 全程无分心")
                                }
                            },
                            style = ChronoTypography.telemetryPill,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (summary.nextBreakLabel != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                shape = CampusShapeTokens.pill
                            ) {
                                Text(
                                    text = if (summary.autoBreakStarted) {
                                        "已自动进入${summary.nextBreakLabel}"
                                    } else {
                                        "已为你切换至${summary.nextBreakLabel}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                // Optional Bound Memo Progress Card
                if (memo != null) {
                    Surface(
                        color = CampusDepth.editorialCardContainer(),
                        shape = MaterialTheme.shapes.medium,
                        border = CampusDepth.hairlineBorder(
                            highlightColor = if (checkOffMemo) MaterialTheme.colorScheme.primary else null
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .then(
                                if (canCheckOffMemo) {
                                    Modifier.clickable(role = Role.Checkbox) { checkOffMemo = !checkOffMemo }
                                } else {
                                    Modifier
                                }
                            )
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "已累加至待办：「${memo.title}」",
                                style = EmphasizedTypography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "该事项累计专注耗时：${summary.updatedMemoTotalMinutes} 分钟",
                                style = ChronoTypography.telemetryPill,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (canCheckOffMemo) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Checkbox(
                                        checked = checkOffMemo,
                                        onCheckedChange = { checkOffMemo = it },
                                        modifier = Modifier.testTag("summary_complete_memo_checkbox")
                                    )
                                    Text(
                                        text = "直接勾选完成该待办事项",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }

                // Recessed Atelier Reflection Input
                AtelierTextField(
                    value = reflectionNote,
                    onValueChange = { reflectionNote = it.take(160) },
                    placeholder = "写一句复盘小结（选填，例如：推完微积分第三章）",
                    singleLine = false,
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.testTag("summary_reflection_input")
                )

                // Primary & Secondary Actions
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AtelierPrimaryButton(
                        text = if (checkOffMemo) "保存并勾选完成" else "保存专注小结",
                        onClick = {
                            onSaveSummary(reflectionNote, if (checkOffMemo) memo else null)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("summary_save_btn")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AtelierOutlinedButton(
                            text = "稍后再说",
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f)
                        )
                        if (onStartNextRound != null) {
                            AtelierTonalButton(
                                text = "继续下一轮",
                                icon = Icons.Filled.PlayArrow,
                                onClick = {
                                    if (reflectionNote.isNotBlank() || checkOffMemo) {
                                        onSaveSummary(reflectionNote, if (checkOffMemo) memo else null)
                                    }
                                    onStartNextRound()
                                },
                                modifier = Modifier
                                    .weight(1.2f)
                                    .testTag("summary_next_round_btn")
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Restrained ceremonial emblem: single concentric ripple halo + spring-settled checkmark seal.
 */
@Composable
private fun FocusCompletionCeremonyEmblem(
    accentColor: Color,
    onAccentColor: Color,
    reducedMotion: Boolean
) {
    val sealScale = remember { Animatable(if (reducedMotion) 1f else 0.45f) }
    val rippleProgress = remember { Animatable(if (reducedMotion) 1f else 0f) }

    LaunchedEffect(reducedMotion) {
        if (!reducedMotion) {
            launch {
                sealScale.animateTo(
                    targetValue = 1f,
                    animationSpec = androidx.compose.animation.core.spring(
                        dampingRatio = 0.58f,
                        stiffness = 460f
                    )
                )
            }
            launch {
                rippleProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 780, easing = CampusMotion.EaseOutCubic)
                )
            }
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(84.dp)
    ) {
        Canvas(modifier = Modifier.size(84.dp)) {
            val p = rippleProgress.value
            val maxR = size.minDimension / 2f
            val baseR = 24.dp.toPx()

            // Outer expanding concentric ring (fades cleanly out)
            if (p < 0.99f) {
                val outerR = baseR + (maxR - baseR) * p
                drawCircle(
                    color = accentColor.copy(alpha = (1f - p) * 0.42f),
                    radius = outerR,
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }
            // Inner soft halo ring resting quietly around seal
            drawCircle(
                color = accentColor.copy(alpha = 0.14f),
                radius = 31.dp.toPx()
            )
        }

        Surface(
            shape = CircleShape,
            color = accentColor,
            contentColor = onAccentColor,
            modifier = Modifier
                .size(48.dp)
                .graphicsLayer {
                    scaleX = sealScale.value
                    scaleY = sealScale.value
                }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = "专注完成",
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    }
}

/**
 * Task Binding Bottom Sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskBindingBottomSheet(
    uncompletedMemos: List<MemoItem>,
    boundMemo: MemoItem?,
    accentColor: Color,
    onBindMemo: (MemoItem?) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = CampusShapeTokens.extraLargeTop,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp,
        dragHandle = { AtelierSheetDragBar() }
    ) {
        com.example.system.SyncDialogImmersiveSystemBars()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .atelierImeNavigationPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "BIND FOCUS TARGET",
                    style = ChronoTypography.eyebrowCode,
                    color = accentColor
                )
                Text(
                    text = "关联专注事项",
                    style = EmphasizedTypography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            // Free focus option
            val isFreeSelected = boundMemo == null
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = if (isFreeSelected) accentColor.copy(alpha = 0.12f) else CampusDepth.editorialCardContainer(),
                border = CampusDepth.hairlineBorder(
                    highlightColor = if (isFreeSelected) accentColor.copy(alpha = 0.55f) else null
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 54.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .clickable(role = Role.RadioButton) {
                        onBindMemo(null)
                        onDismiss()
                    }
                    .testTag("task_bind_free_option")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "自由专注（不关联待办）",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = if (isFreeSelected) accentColor else MaterialTheme.colorScheme.onSurface
                    )
                    if (isFreeSelected) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = "已选中",
                            tint = accentColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (uncompletedMemos.isEmpty()) {
                Text(
                    text = "暂无未完成待办，可直接开启自由专注",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            } else {
                uncompletedMemos.forEach { memo ->
                    val isSelected = boundMemo?.id == memo.id
                    val catInk = parseCategoryInkColor(memo.category)
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = if (isSelected) accentColor.copy(alpha = 0.12f) else CampusDepth.editorialCardContainer(),
                        border = CampusDepth.hairlineBorder(
                            highlightColor = if (isSelected) accentColor.copy(alpha = 0.55f) else null
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .clickable(role = Role.RadioButton) {
                                onBindMemo(memo)
                                onDismiss()
                            }
                            .testTag("task_bind_memo_${memo.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = memo.title,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (isSelected) accentColor else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = memo.category,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = catInk,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (memo.focusedMinutes > 0) {
                                        Text(
                                            text = "已专注 ${memo.focusedMinutes}m",
                                            style = ChronoTypography.eyebrowCode,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = "已选中",
                                    tint = accentColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Focus Preferences Bottom Sheet (Strict Mode & Auto-Start Break).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FocusPreferencesBottomSheet(
    strictModeEnabled: Boolean,
    autoStartBreakEnabled: Boolean,
    accentColor: Color,
    onSetStrictMode: (Boolean) -> Unit,
    onSetAutoStartBreak: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = CampusShapeTokens.extraLargeTop,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp,
        dragHandle = { AtelierSheetDragBar() }
    ) {
        com.example.system.SyncDialogImmersiveSystemBars()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .atelierImeNavigationPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "SESSION PREFERENCES",
                    style = ChronoTypography.eyebrowCode,
                    color = accentColor
                )
                Text(
                    text = "专注偏好",
                    style = EmphasizedTypography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = CampusDepth.editorialCardContainer(),
                border = CampusDepth.hairlineBorder(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "严格模式",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "专注期间切出应用超 5 秒返回弹窗提醒并记分心",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Switch(
                        checked = strictModeEnabled,
                        onCheckedChange = onSetStrictMode,
                        modifier = Modifier.testTag("pomodoro_strict_mode_switch")
                    )
                }
            }

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = CampusDepth.editorialCardContainer(),
                border = CampusDepth.hairlineBorder(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "专注结束自动进入休息",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "每轮完成后自动切换至短休或长休阶段",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Switch(
                        checked = autoStartBreakEnabled,
                        onCheckedChange = onSetAutoStartBreak,
                        modifier = Modifier.testTag("pomodoro_auto_break_switch")
                    )
                }
            }
        }
    }
}

/**
 * Refined Floating Celebration Capsule shown when a bound-memo focus session finishes.
 */
@Composable
fun BoundMemoFocusCompletionBar(
    summary: CompletedSessionSummary,
    memo: MemoItem,
    onCompleteBoundMemo: (MemoItem) -> Unit,
    onStartNextRound: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val extendedColors = LocalExtendedColors.current

    LaunchedEffect(summary.recordId) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = CampusDepth.hairlineBorder(highlightColor = extendedColors.success.copy(alpha = 0.45f)),
        shadowElevation = CampusDepth.floatingShadowElevation(),
        tonalElevation = 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("bound_memo_focus_completion_bar")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .atelierHorizonGlow(intensity = 0.55f)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = extendedColors.success,
                    contentColor = extendedColors.onSuccess,
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = "本轮专注完成",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = memo.title,
                        style = EmphasizedTypography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "本轮 +${summary.focusedMinutes}m · 累计 ${summary.updatedMemoTotalMinutes}m",
                        style = ChronoTypography.telemetryPill,
                        color = extendedColors.success
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("bound_memo_bar_dismiss_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "关闭提示",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!memo.isCompleted) {
                    AtelierPrimaryButton(
                        text = "标记已完成",
                        onClick = { onCompleteBoundMemo(memo) },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("bound_memo_mark_complete_btn")
                    )
                }
                AtelierTonalButton(
                    text = "继续下一轮",
                    icon = Icons.Filled.PlayArrow,
                    onClick = onStartNextRound,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("bound_memo_next_round_btn")
                )
            }
        }
    }
}

@Composable
private fun AtelierSheetDragBar() {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 8.dp)
    ) {
        Box(
            modifier = Modifier
                .width(38.dp)
                .height(4.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.outlineVariant)
        )
    }
}
