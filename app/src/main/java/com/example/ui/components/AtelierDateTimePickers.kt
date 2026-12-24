package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.system.SyncDialogImmersiveSystemBars
import com.example.ui.theme.CampusDepth
import com.example.ui.theme.CampusShapeTokens
import com.example.ui.theme.EmphasizedTypography
import java.util.Calendar
import java.util.TimeZone

/**
 * Converts a local epoch millisecond timestamp into the UTC midnight epoch millis expected by
 * Material 3 [DatePicker], eliminating off-by-one-day shifts across timezones.
 */
private fun localMillisToUtcDatePickerMillis(localMillis: Long): Long {
    val localCal = Calendar.getInstance().apply {
        timeInMillis = if (localMillis > 0L) localMillis else System.currentTimeMillis()
    }
    return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(
            localCal.get(Calendar.YEAR),
            localCal.get(Calendar.MONTH),
            localCal.get(Calendar.DAY_OF_MONTH),
            0,
            0,
            0
        )
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

/**
 * Theme-unified Material 3 DatePicker wrapped in the Chrono-Paper Atelier dialog frame.
 * Strictly binds all colors to [MaterialTheme.colorScheme] across all 12 paper-ink themes,
 * Light/Dark mode, and Material You, and enforces immersive fullscreen window consistency.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AtelierDatePickerDialog(
    initialMillis: Long,
    onDismissRequest: () -> Unit,
    onConfirm: (year: Int, monthZeroBased: Int, dayOfMonth: Int) -> Unit,
    title: String = "选择日期",
    confirmLabel: String = "确认"
) {
    val initialUtcMillis = remember(initialMillis) {
        localMillisToUtcDatePickerMillis(initialMillis)
    }
    val datePickerState = rememberDatePickerState(
        initialSelectedDateMillis = initialUtcMillis
    )
    val cs = MaterialTheme.colorScheme
    val pickerColors = DatePickerDefaults.colors(
        containerColor = cs.surfaceContainerHigh,
        titleContentColor = cs.onSurfaceVariant,
        headlineContentColor = cs.onSurface,
        weekdayContentColor = cs.onSurfaceVariant,
        subheadContentColor = cs.onSurfaceVariant,
        navigationContentColor = cs.onSurface,
        yearContentColor = cs.onSurface,
        currentYearContentColor = cs.primary,
        selectedYearContentColor = cs.onPrimary,
        selectedYearContainerColor = cs.primary,
        dayContentColor = cs.onSurface,
        disabledDayContentColor = cs.onSurface.copy(alpha = 0.35f),
        selectedDayContentColor = cs.onPrimary,
        disabledSelectedDayContentColor = cs.onPrimary.copy(alpha = 0.5f),
        selectedDayContainerColor = cs.primary,
        disabledSelectedDayContainerColor = cs.primary.copy(alpha = 0.38f),
        todayContentColor = cs.primary,
        todayDateBorderColor = cs.primary,
        dayInSelectionRangeContentColor = cs.onPrimaryContainer,
        dayInSelectionRangeContainerColor = cs.primaryContainer,
        dividerColor = cs.outlineVariant.copy(alpha = 0.45f)
    )

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        SyncDialogImmersiveSystemBars()
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .widthIn(max = 420.dp)
                .testTag("atelier_date_picker_dialog"),
            shape = CampusShapeTokens.extraLarge,
            color = cs.surfaceContainerHigh,
            contentColor = cs.onSurface,
            border = CampusDepth.hairlineBorder(),
            shadowElevation = CampusDepth.floatingShadowElevation(),
            tonalElevation = 0.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(top = 18.dp, bottom = 14.dp)
            ) {
                Text(
                    text = title,
                    style = EmphasizedTypography.titleLarge,
                    color = cs.onSurface,
                    modifier = Modifier.padding(horizontal = 22.dp)
                )
                Spacer(modifier = Modifier.height(6.dp))
                DatePicker(
                    state = datePickerState,
                    colors = pickerColors,
                    showModeToggle = false,
                    title = null,
                    headline = {
                        DatePickerDefaults.DatePickerHeadline(
                            selectedDateMillis = datePickerState.selectedDateMillis,
                            displayMode = datePickerState.displayMode,
                            dateFormatter = remember { DatePickerDefaults.dateFormatter() },
                            modifier = Modifier.padding(start = 22.dp, end = 14.dp, bottom = 8.dp)
                        )
                    }
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismissRequest,
                        modifier = Modifier.testTag("date_picker_cancel_btn")
                    ) {
                        Text("取消", color = cs.onSurfaceVariant)
                    }
                    Button(
                        onClick = {
                            val selectedUtc = datePickerState.selectedDateMillis ?: initialUtcMillis
                            val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                                timeInMillis = selectedUtc
                            }
                            onConfirm(
                                utcCal.get(Calendar.YEAR),
                                utcCal.get(Calendar.MONTH),
                                utcCal.get(Calendar.DAY_OF_MONTH)
                            )
                        },
                        shape = CampusShapeTokens.pill,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = cs.primary,
                            contentColor = cs.onPrimary
                        ),
                        modifier = Modifier.testTag("date_picker_confirm_btn")
                    ) {
                        Text(confirmLabel)
                    }
                }
            }
        }
    }
}

/**
 * Theme-unified Material 3 TimePicker wrapped in [AtelierDialog].
 * Supports switching between radial clock dial and numeric keyboard input, binds strictly to
 * [MaterialTheme.colorScheme], and inherits [SyncDialogImmersiveSystemBars].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AtelierTimePickerDialog(
    initialHour: Int,
    initialMinute: Int,
    onDismissRequest: () -> Unit,
    onConfirm: (hour: Int, minute: Int) -> Unit,
    title: String = "选择时间",
    confirmLabel: String = "确认"
) {
    val timePickerState = rememberTimePickerState(
        initialHour = initialHour.coerceIn(0, 23),
        initialMinute = initialMinute.coerceIn(0, 59),
        is24Hour = true
    )
    var useKeyboardInput by remember { mutableStateOf(false) }
    val cs = MaterialTheme.colorScheme
    val pickerColors = TimePickerDefaults.colors(
        clockDialColor = cs.surfaceContainerLowest,
        clockDialSelectedContentColor = cs.onPrimary,
        clockDialUnselectedContentColor = cs.onSurface,
        selectorColor = cs.primary,
        containerColor = cs.surfaceContainerHigh,
        periodSelectorBorderColor = cs.outlineVariant,
        periodSelectorSelectedContainerColor = cs.primaryContainer,
        periodSelectorUnselectedContainerColor = cs.surfaceContainerLowest,
        periodSelectorSelectedContentColor = cs.onPrimaryContainer,
        periodSelectorUnselectedContentColor = cs.onSurfaceVariant,
        timeSelectorSelectedContainerColor = cs.primaryContainer,
        timeSelectorUnselectedContainerColor = cs.surfaceContainerLowest,
        timeSelectorSelectedContentColor = cs.onPrimaryContainer,
        timeSelectorUnselectedContentColor = cs.onSurface
    )

    AtelierDialog(
        onDismissRequest = onDismissRequest,
        title = title,
        modifier = Modifier.testTag("atelier_time_picker_dialog"),
        actions = {
            IconButton(
                onClick = { useKeyboardInput = !useKeyboardInput },
                modifier = Modifier.testTag("time_picker_mode_toggle_btn")
            ) {
                Icon(
                    imageVector = if (useKeyboardInput) Icons.Rounded.AccessTime else Icons.Rounded.Keyboard,
                    contentDescription = if (useKeyboardInput) "切换为时钟表盘" else "切换为键盘输入",
                    tint = cs.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            TextButton(
                onClick = onDismissRequest,
                modifier = Modifier.testTag("time_picker_cancel_btn")
            ) {
                Text("取消", color = cs.onSurfaceVariant)
            }
            Button(
                onClick = { onConfirm(timePickerState.hour, timePickerState.minute) },
                shape = CampusShapeTokens.pill,
                colors = ButtonDefaults.buttonColors(
                    containerColor = cs.primary,
                    contentColor = cs.onPrimary
                ),
                modifier = Modifier.testTag("time_picker_confirm_btn")
            ) {
                Text(confirmLabel)
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (useKeyboardInput) {
                TimeInput(
                    state = timePickerState,
                    colors = pickerColors
                )
            } else {
                TimePicker(
                    state = timePickerState,
                    colors = pickerColors
                )
            }
        }
    }
}
