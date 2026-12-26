package com.example.ui.pomodoro

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.CampusDepth
import com.example.ui.theme.CampusRadius
import com.example.ui.theme.CampusSpacing
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.solidMutedTextOnSurface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

data class FocusBriefingData(
    val periodLabel: String,
    val dateRangeText: String,
    val academicWeekText: String,
    val totalMinutes: Int,
    val completedRounds: Int,
    val completedTodosCount: Int,
    val topCategories: List<CategorySlice>
)

@Composable
fun FocusBriefingPreviewDialog(
    briefing: FocusBriefingData,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var isSavingImage by remember { mutableStateOf(false) }
    var inlineFeedback by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(inlineFeedback) {
        if (inlineFeedback != null) {
            delay(2200L)
            inlineFeedback = null
        }
    }

    val colorScheme = MaterialTheme.colorScheme
    val top3 = remember(briefing.topCategories) { briefing.topCategories.take(3) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        com.example.system.SyncDialogImmersiveSystemBars()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.65f))
                .clickable(
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 20.dp)
                    .clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .verticalScroll(rememberScrollState())
                    .testTag("focus_briefing_dialog"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                val mutedLabelColor = colorScheme.solidMutedTextOnSurface(0.76f)

                // Chrono-Paper Atelier Vertical Study Briefing Poster
                Surface(
                    shape = RoundedCornerShape(CampusRadius.sheet),
                    color = CampusDepth.editorialCardContainer(),
                    tonalElevation = 0.dp,
                    shadowElevation = if (CampusDepth.isDarkTheme()) 0.dp else 10.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("briefing_preview_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = CampusSpacing.xl, vertical = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(CampusSpacing.xl)
                    ) {
                        // Modal Header cleanly anchored inside top of briefing card
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "学情简报预览",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = colorScheme.onSurface
                                )
                                Text(
                                    text = "${briefing.periodLabel} · ${briefing.dateRangeText} · ${briefing.academicWeekText}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.testTag("briefing_close_btn")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(colorScheme.surfaceContainerHigh),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "关闭简报",
                                        tint = colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                    HorizontalDivider(
                        thickness = 0.6.dp,
                        color = colorScheme.onSurface.copy(alpha = 0.08f)
                    )

                    // Focal KPI: Total Focus Duration (strictly baseline-aligned)
                    Column(verticalArrangement = Arrangement.spacedBy(CampusSpacing.xs)) {
                        Text(
                            text = "累计专注时长",
                            style = MaterialTheme.typography.labelSmall,
                            color = mutedLabelColor
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(CampusSpacing.xs)
                        ) {
                            Text(
                                text = "${briefing.totalMinutes}",
                                style = MaterialTheme.typography.displayLarge,
                                color = colorScheme.onSurface,
                                modifier = Modifier.alignByBaseline()
                            )
                            Text(
                                text = "分钟",
                                style = MaterialTheme.typography.titleSmall,
                                color = colorScheme.onSurfaceVariant,
                                modifier = Modifier.alignByBaseline()
                            )
                            if (briefing.totalMinutes >= 60) {
                                val h = briefing.totalMinutes / 60
                                val m = briefing.totalMinutes % 60
                                Text(
                                    text = "≈ ${h}h ${m}m",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colorScheme.primary,
                                    modifier = Modifier
                                        .alignByBaseline()
                                        .padding(start = CampusSpacing.xs)
                                )
                            }
                        }
                    }

                    // Secondary Metrics Row: Completed Pomodoro Rounds & Completed Todos
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(CampusSpacing.lg)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(CampusSpacing.xs)
                        ) {
                            Text(
                                text = "完成番茄轮次",
                                style = MaterialTheme.typography.labelSmall,
                                color = mutedLabelColor
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(CampusSpacing.xs)
                            ) {
                                Text(
                                    text = "${briefing.completedRounds}",
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = colorScheme.onSurface,
                                    modifier = Modifier.alignByBaseline()
                                )
                                Text(
                                    text = "轮",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colorScheme.onSurfaceVariant,
                                    modifier = Modifier.alignByBaseline()
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(CampusSpacing.xs)
                        ) {
                            Text(
                                text = "已完成待办",
                                style = MaterialTheme.typography.labelSmall,
                                color = mutedLabelColor
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(CampusSpacing.xs)
                            ) {
                                Text(
                                    text = "${briefing.completedTodosCount}",
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = colorScheme.onSurface,
                                    modifier = Modifier.alignByBaseline()
                                )
                                Text(
                                    text = "项",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colorScheme.onSurfaceVariant,
                                    modifier = Modifier.alignByBaseline()
                                )
                            }
                        }
                    }

                    // Top 3 Category Distribution Bars
                    Column(verticalArrangement = Arrangement.spacedBy(CampusSpacing.md)) {
                        Text(
                            text = "专注投入前三分类",
                            style = MaterialTheme.typography.labelSmall,
                            color = mutedLabelColor
                        )

                        if (top3.isEmpty()) {
                            Text(
                                text = "本周期暂无分类专注记录",
                                style = MaterialTheme.typography.bodySmall,
                                color = mutedLabelColor
                            )
                        } else {
                            top3.forEach { slice ->
                                val pct = (slice.ratio * 100f).roundToInt().coerceIn(0, 100)
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(CampusSpacing.sm),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(slice.color)
                                            )
                                            Text(
                                                text = slice.label,
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = "${slice.minutes}m · $pct%",
                                            fontFamily = JetBrainsMonoFontFamily,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colorScheme.onSurfaceVariant
                                        )
                                    }

                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(5.dp)
                                            .clip(CircleShape)
                                            .background(colorScheme.surfaceVariant.copy(alpha = 0.65f))
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(slice.ratio.coerceIn(0.04f, 1f))
                                                .height(5.dp)
                                                .clip(CircleShape)
                                                .background(slice.color)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    // Minimalist Footer Watermark
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HorizontalDivider(
                            thickness = 0.6.dp,
                            color = colorScheme.onSurface.copy(alpha = 0.08f)
                        )
                        Text(
                            text = "学途备忘录",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            letterSpacing = 2.4.sp,
                            color = colorScheme.solidMutedTextOnSurface(0.6f)
                        )
                    }
                }
            }

            // Dual Export Action Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val md = buildBriefingMarkdown(briefing)
                            copyTextToClipboard(context, md)
                            inlineFeedback = "已复制 Markdown 简报"
                            onShowMessage("已复制 Markdown 简报到剪贴板")
                        }
                        .testTag("briefing_copy_markdown_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = null,
                            tint = colorScheme.onSurface,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "复制 Markdown 简报",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Button(
                    onClick = {
                        if (isSavingImage) return@Button
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        isSavingImage = true
                        scope.launch {
                            val result = saveBriefingCardToGallery(
                                context = context,
                                briefing = briefing,
                                bgArgb = colorScheme.background.toArgb(),
                                cardArgb = colorScheme.surface.toArgb(),
                                primaryArgb = colorScheme.primary.toArgb(),
                                onSurfaceArgb = colorScheme.onSurface.toArgb(),
                                onSurfaceVariantArgb = colorScheme.onSurfaceVariant.toArgb(),
                                trackArgb = colorScheme.surfaceVariant.toArgb()
                            )
                            isSavingImage = false
                            result.onSuccess {
                                inlineFeedback = "已保存高清简报图片至相册"
                                onShowMessage("已保存高清简报图片至相册")
                            }.onFailure { err ->
                                val msg = "保存图片失败：${err.localizedMessage ?: "请稍后重试"}"
                                inlineFeedback = msg
                                onShowMessage(msg)
                            }
                        }
                    },
                    enabled = !isSavingImage,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colorScheme.primary,
                        contentColor = colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp)
                        .testTag("briefing_save_image_btn")
                ) {
                    if (isSavingImage) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Download,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isSavingImage) "生成中..." else "保存为高清图片",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            AnimatedVisibility(
                visible = inlineFeedback != null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.Black.copy(alpha = 0.72f)
                ) {
                    Text(
                        text = inlineFeedback.orEmpty(),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }
        }
        }
    }
}

private fun buildBriefingMarkdown(briefing: FocusBriefingData): String = buildString {
    appendLine("## ${briefing.periodLabel} · ${briefing.dateRangeText}")
    appendLine("> ${briefing.academicWeekText}")
    appendLine()
    appendLine("- **累计专注**：${briefing.totalMinutes} 分钟")
    appendLine("- **完成轮次**：${briefing.completedRounds} 轮")
    appendLine("- **完成待办**：${briefing.completedTodosCount} 项")
    val top3 = briefing.topCategories.take(3)
    if (top3.isNotEmpty()) {
        appendLine()
        appendLine("### 投入前三分类")
        top3.forEachIndexed { idx, slice ->
            val pct = (slice.ratio * 100f).roundToInt().coerceIn(0, 100)
            appendLine("${idx + 1}. **${slice.label}**：${slice.minutes} 分钟（$pct%）")
        }
    }
    appendLine()
    append("---\n*学途备忘录*")
}

private fun copyTextToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText("学途专注简报", text))
}

private suspend fun saveBriefingCardToGallery(
    context: Context,
    briefing: FocusBriefingData,
    bgArgb: Int,
    cardArgb: Int,
    primaryArgb: Int,
    onSurfaceArgb: Int,
    onSurfaceVariantArgb: Int,
    trackArgb: Int
): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
        val width = 1080
        val height = 1480
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            drawBriefingBitmap(
                canvas = Canvas(bitmap),
                width = width,
                height = height,
                briefing = briefing,
                bgArgb = bgArgb,
                cardArgb = cardArgb,
                primaryArgb = primaryArgb,
                onSurfaceArgb = onSurfaceArgb,
                onSurfaceVariantArgb = onSurfaceVariantArgb,
                trackArgb = trackArgb
            )

            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.CHINA).format(Date())
            val fileName = "XueTu_Briefing_$stamp.png"
            val resolver = context.contentResolver

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(
                        MediaStore.Images.Media.RELATIVE_PATH,
                        "${Environment.DIRECTORY_PICTURES}/学途备忘录"
                    )
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: error("无法创建相册图片记录")
                resolver.openOutputStream(uri)?.use { out ->
                    check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) { "PNG 编码失败" }
                } ?: error("无法写入相册输出流")
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } else {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                }
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: error("无法创建相册图片记录")
                resolver.openOutputStream(uri)?.use { out ->
                    check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) { "PNG 编码失败" }
                } ?: error("无法写入相册输出流")
            }
            Unit
        } finally {
            bitmap.recycle()
        }
    }
}

private fun drawBriefingBitmap(
    canvas: Canvas,
    width: Int,
    height: Int,
    briefing: FocusBriefingData,
    bgArgb: Int,
    cardArgb: Int,
    primaryArgb: Int,
    onSurfaceArgb: Int,
    onSurfaceVariantArgb: Int,
    trackArgb: Int
) {
    // 1. Paper Canvas Backdrop
    canvas.drawColor(bgArgb)

    // 2. Elevated Inner Card
    val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cardArgb }
    val cardRect = RectF(64f, 84f, width - 64f, height - 84f)
    canvas.drawRoundRect(cardRect, 56f, 56f, cardPaint)

    val left = 136f
    val right = width - 136f
    val contentWidth = right - left
    var y = 196f

    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = primaryArgb
        textSize = 32f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        letterSpacing = 0.08f
    }
    canvas.drawText(briefing.periodLabel, left, y, labelPaint)
    y += 54f

    val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = onSurfaceVariantArgb
        textSize = 36f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
    }
    canvas.drawText("${briefing.dateRangeText} · ${briefing.academicWeekText}", left, y, datePaint)
    y += 56f

    val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = withAlpha(onSurfaceArgb, 0.09f)
        strokeWidth = 2f
    }
    canvas.drawLine(left, y, right, y, dividerPaint)
    y += 72f

    // 3. Total Focus Minutes Hero
    val sectionLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = withAlpha(onSurfaceVariantArgb, 0.85f)
        textSize = 30f
    }
    canvas.drawText("累计专注时长", left, y, sectionLabelPaint)
    y += 126f

    val heroValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = onSurfaceArgb
        textSize = 128f
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    val heroText = "${briefing.totalMinutes}"
    canvas.drawText(heroText, left, y, heroValuePaint)
    val heroAdvance = heroValuePaint.measureText(heroText)

    val unitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = onSurfaceVariantArgb
        textSize = 36f
    }
    canvas.drawText("分钟", left + heroAdvance + 18f, y - 8f, unitPaint)
    if (briefing.totalMinutes >= 60) {
        val h = briefing.totalMinutes / 60
        val m = briefing.totalMinutes % 60
        val approxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(primaryArgb, 0.85f)
            textSize = 32f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
        canvas.drawText("≈ ${h}h ${m}m", left + heroAdvance + 108f, y - 8f, approxPaint)
    }
    y += 96f

    // 4. Two-Column Secondary Metrics
    val col2Left = left + contentWidth * 0.52f
    canvas.drawText("完成番茄轮次", left, y, sectionLabelPaint)
    canvas.drawText("已完成待办", col2Left, y, sectionLabelPaint)
    y += 70f

    val statNumPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = onSurfaceArgb
        textSize = 64f
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    val statUnitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = onSurfaceVariantArgb
        textSize = 30f
    }

    val roundsStr = "${briefing.completedRounds}"
    canvas.drawText(roundsStr, left, y, statNumPaint)
    canvas.drawText("轮", left + statNumPaint.measureText(roundsStr) + 12f, y - 4f, statUnitPaint)

    val todosStr = "${briefing.completedTodosCount}"
    canvas.drawText(todosStr, col2Left, y, statNumPaint)
    canvas.drawText("项", col2Left + statNumPaint.measureText(todosStr) + 12f, y - 4f, statUnitPaint)
    y += 94f

    // 5. Top 3 Category Distribution Bars
    canvas.drawText("专注投入前三分类", left, y, sectionLabelPaint)
    y += 56f

    val top3 = briefing.topCategories.take(3)
    if (top3.isEmpty()) {
        val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(onSurfaceVariantArgb, 0.65f)
            textSize = 32f
        }
        canvas.drawText("本周期暂无分类专注记录", left, y + 10f, emptyPaint)
    } else {
        val catNamePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = onSurfaceArgb
            textSize = 34f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val catValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = onSurfaceVariantArgb
            textSize = 30f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(trackArgb, 0.72f)
        }

        top3.forEach { slice ->
            val pct = (slice.ratio * 100f).roundToInt().coerceIn(0, 100)
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = slice.color.toArgb() }
            canvas.drawCircle(left + 12f, y - 11f, 10f, dotPaint)
            canvas.drawText(slice.label, left + 38f, y, catNamePaint)
            canvas.drawText("${slice.minutes}m · $pct%", right, y, catValPaint)
            y += 24f

            val barRect = RectF(left, y, right, y + 14f)
            canvas.drawRoundRect(barRect, 7f, 7f, trackPaint)
            val fillWidth = (contentWidth * slice.ratio.coerceIn(0.04f, 1f)).coerceAtLeast(14f)
            val fillRect = RectF(left, y, left + fillWidth, y + 14f)
            canvas.drawRoundRect(fillRect, 7f, 7f, dotPaint)
            y += 72f
        }
    }

    // 6. Subtle Bottom Watermark
    val footerLineY = height - 208f
    canvas.drawLine(left, footerLineY, right, footerLineY, dividerPaint)

    val watermarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = withAlpha(onSurfaceVariantArgb, 0.55f)
        textSize = 26f
        textAlign = Paint.Align.CENTER
        letterSpacing = 0.28f
    }
    canvas.drawText("学途备忘录", width / 2f, height - 144f, watermarkPaint)
}

private fun withAlpha(argb: Int, alpha: Float): Int {
    val a = (alpha.coerceIn(0f, 1f) * 255f).roundToInt()
    return (argb and 0x00FFFFFF) or (a shl 24)
}
