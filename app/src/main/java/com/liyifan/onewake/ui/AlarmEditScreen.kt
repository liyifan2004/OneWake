// [INPUT]: 依赖 Compose Material3/Foundation、androidx.activity.compose.BackHandler、androidx.activity.compose.rememberLauncherForActivityResult、android.media.RingtoneManager、R.string、core 包 Alarm/Mode、AlarmFormatting、ui/theme 的 OneWakeTheme 语义色与 java.time.DayOfWeek/UUID
// [OUTPUT]: 提供 AlarmEditScreen：时间选择、备注、重复（仅一次/每天/工作日/自选星期）、模式三选一、光唤醒开关与提前量选择（含一行小字「更耗电 · 屏幕需朝上」提示）、自定义铃声（系统铃声选择器存 URI，可恢复内置渐强音）、进阶折叠参数（含断连提醒间隔重复 1–15 分钟），系统返回键回到首页；草稿用 rememberSaveable 在配置变更后保留
// [POS]: ui 包的闹钟编辑页。MainActivity 负责持久化与调度；本文件用 AlarmDraft 维护表单状态并通过 AlarmDraftSaver 保存到 Bundle。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.mapSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liyifan.onewake.R
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.ui.theme.OneWakeTheme
import java.time.DayOfWeek
import java.util.UUID
import kotlin.math.roundToInt

@Composable
fun AlarmEditScreen(
    initialAlarm: Alarm?,
    onBack: () -> Unit,
    onSave: (Alarm) -> Unit,
    onDelete: (Alarm) -> Unit,
    modifier: Modifier = Modifier,
    initiallyAdvancedExpanded: Boolean = false,
) {
    BackHandler(onBack = onBack)
    var draft by rememberSaveable(initialAlarm?.id, stateSaver = AlarmDraftSaver) {
        mutableStateOf(initialAlarm?.toDraft() ?: newDraft())
    }
    var advancedExpanded by rememberSaveable(initialAlarm?.id) { mutableStateOf(initiallyAdvancedExpanded) }
    var showTimePicker by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 32.dp),
    ) {
        AlarmEditHeader(
            isNew = initialAlarm == null,
            onBack = onBack,
            onSave = { onSave(draft.toAlarm()) },
        )
        TimeSection(hour = draft.hour, minute = draft.minute, onClick = { showTimePicker = true })
        LabelSection(label = draft.label, onLabelChange = { draft = draft.copy(label = it) })
        RepeatSection(
            repeatChoice = draft.repeatChoice,
            days = draft.days,
            onChoiceChange = { choice ->
                draft = draft.copy(repeatChoice = choice, days = applyRepeatChoice(choice, draft.days))
            },
            onToggleDay = { day ->
                draft = draft.copy(days = if (day in draft.days) draft.days - day else draft.days + day)
            },
        )
        ModeSection(mode = draft.mode, onModeChange = { draft = draft.copy(mode = it) })
        LightWakeSection(draft = draft, onDraftChange = { draft = it })
        RingtoneSection(draft = draft, onDraftChange = { draft = it })
        AdvancedToggle(expanded = advancedExpanded, onToggle = { advancedExpanded = !advancedExpanded })
        if (advancedExpanded) {
            AdvancedSection(draft = draft, onDraftChange = { draft = it })
        }
        if (initialAlarm != null) {
            DeleteAlarmButton(alarm = initialAlarm, onDelete = onDelete)
        }
    }

    if (showTimePicker) {
        AlarmTimePickerDialog(
            initialHour = draft.hour,
            initialMinute = draft.minute,
            onConfirm = { newHour, newMinute ->
                draft = draft.copy(hour = newHour, minute = newMinute)
                showTimePicker = false
            },
            onDismiss = { showTimePicker = false },
        )
    }
}

@Composable
private fun DeleteAlarmButton(alarm: Alarm, onDelete: (Alarm) -> Unit) {
    TextButton(
        onClick = { onDelete(alarm) },
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
        Text(text = stringResource(R.string.edit_delete), color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun AlarmEditHeader(isNew: Boolean, onBack: () -> Unit, onSave: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onBack) {
            Text(text = stringResource(R.string.edit_back))
        }
        Text(
            text = stringResource(if (isNew) R.string.edit_title_new else R.string.edit_title_edit),
            color = MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onSave) {
            Text(text = stringResource(R.string.edit_save), fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun TimeSection(hour: Int, minute: Int, onClick: () -> Unit) {
    Text(
        text = formatAlarmTime(hour, minute),
        color = MaterialTheme.colorScheme.primary,
        fontSize = 64.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
    )
}

@Composable
private fun LabelSection(label: String, onLabelChange: (String) -> Unit) {
    OutlinedTextField(
        value = label,
        onValueChange = onLabelChange,
        label = { Text(stringResource(R.string.edit_label_field)) },
        placeholder = { Text(stringResource(R.string.edit_label_placeholder)) },
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RepeatSection(
    repeatChoice: RepeatChoice,
    days: Set<DayOfWeek>,
    onChoiceChange: (RepeatChoice) -> Unit,
    onToggleDay: (DayOfWeek) -> Unit,
) {
    SectionContainer(title = stringResource(R.string.edit_repeat)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RepeatChoice.entries.forEach { choice ->
                FilterChip(
                    selected = repeatChoice == choice,
                    onClick = { onChoiceChange(choice) },
                    label = { Text(stringResource(repeatChoiceRes(choice))) },
                )
            }
        }
        if (repeatChoice == RepeatChoice.CUSTOM) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                orderedWeekdays(ALL_WEEKDAYS).forEach { day ->
                    FilterChip(
                        selected = day in days,
                        onClick = { onToggleDay(day) },
                        label = { Text(stringResource(weekdayShortRes(day))) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModeSection(mode: Mode, onModeChange: (Mode) -> Unit) {
    SectionContainer(title = stringResource(R.string.edit_mode)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Mode.entries.forEach { option ->
                FilterChip(
                    selected = mode == option,
                    onClick = { onModeChange(option) },
                    label = { Text(stringResource(modeRes(option))) },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LightWakeSection(draft: AlarmDraft, onDraftChange: (AlarmDraft) -> Unit) {
    SectionContainer(title = stringResource(R.string.edit_light_wake)) {
        SwitchRow(
            title = stringResource(R.string.edit_light_wake_switch),
            checked = draft.lightWakeEnabled,
            onCheckedChange = { enabled ->
                val lead = if (enabled && draft.lightWakeLeadMinutes == 0) {
                    Alarm.DEFAULT_LIGHT_WAKE_LEAD_MINUTES
                } else {
                    draft.lightWakeLeadMinutes
                }
                onDraftChange(draft.copy(lightWakeEnabled = enabled, lightWakeLeadMinutes = lead))
            },
        )
        if (draft.lightWakeEnabled) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Alarm.LIGHT_WAKE_LEAD_OPTIONS.filter { it > 0 }.sorted().forEach { minutes ->
                    FilterChip(
                        selected = draft.lightWakeLeadMinutes == minutes,
                        onClick = { onDraftChange(draft.copy(lightWakeLeadMinutes = minutes)) },
                        label = { Text(stringResource(R.string.edit_light_wake_lead_option, minutes)) },
                    )
                }
            }
        }
        Text(
            text = stringResource(R.string.edit_light_wake_risk),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun RingtoneSection(draft: AlarmDraft, onDraftChange: (AlarmDraft) -> Unit) {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != Activity.RESULT_OK) {
            return@rememberLauncherForActivityResult
        }
        val picked = extractPickedRingtone(result.data)
        if (picked != null) {
            try {
                context.contentResolver.takePersistableUriPermission(picked, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: SecurityException) {
                // 系统铃声 URI 未提供可持久化授权时按临时 URI 使用，读取失败由播放器回退内置音。
            }
        }
        onDraftChange(draft.copy(ringtoneUri = picked?.toString()))
    }
    SectionContainer(title = stringResource(R.string.edit_ringtone)) {
        Text(
            text = ringtoneValueLabel(draft.ringtoneUri),
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyLarge,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { picker.launch(ringtonePickerIntent(context, draft.ringtoneUri)) }) {
                Text(text = stringResource(R.string.edit_ringtone_pick))
            }
            if (draft.ringtoneUri != null) {
                TextButton(onClick = { onDraftChange(draft.copy(ringtoneUri = null)) }) {
                    Text(text = stringResource(R.string.edit_ringtone_builtin))
                }
            }
        }
        Text(
            text = stringResource(R.string.edit_ringtone_hint),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Suppress("DEPRECATION")
private fun extractPickedRingtone(data: Intent?): Uri? {
    if (data == null) {
        return null
    }
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
    } else {
        data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
    }
}

private fun ringtonePickerIntent(context: Context, currentUri: String?): Intent {
    val existing = currentUri?.takeIf { it.isNotBlank() }?.let(Uri::parse)
        ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
    return Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
        putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
        putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, context.getString(R.string.edit_ringtone_picker_title))
        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
        putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, existing)
    }
}

@Composable
private fun ringtoneValueLabel(uriString: String?): String {
    if (uriString.isNullOrBlank()) {
        return stringResource(R.string.edit_ringtone_builtin_value)
    }
    val context = LocalContext.current
    val title = remember(uriString) { ringtoneTitleOrNull(context, uriString) }
    return title ?: uriString
}

private fun ringtoneTitleOrNull(context: Context, uriString: String): String? = try {
    RingtoneManager.getRingtone(context, Uri.parse(uriString))?.getTitle(context)
} catch (_: RuntimeException) {
    null
}

@Composable
private fun AdvancedToggle(expanded: Boolean, onToggle: () -> Unit) {
    TextButton(
        onClick = onToggle,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        Text(
            text = stringResource(
                if (expanded) R.string.edit_advanced_hide else R.string.edit_advanced_show,
            ),
        )
    }
}

@Composable
private fun AdvancedSection(draft: AlarmDraft, onDraftChange: (AlarmDraft) -> Unit) {
    Column(
        modifier = Modifier.padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        DeadlineControl(
            mode = draft.mode,
            deadlineMinutes = draft.deadlineMinutes,
            onDeadlineChange = { onDraftChange(draft.copy(deadlineMinutes = it)) },
        )
        SwitchRow(
            title = stringResource(R.string.edit_auto_resume),
            checked = draft.autoResumeHeadphone,
            onCheckedChange = { onDraftChange(draft.copy(autoResumeHeadphone = it)) },
        )
        SwitchRow(
            title = stringResource(R.string.edit_bluetooth_as_speaker),
            checked = draft.bluetoothDevicesAreSpeakers,
            onCheckedChange = { onDraftChange(draft.copy(bluetoothDevicesAreSpeakers = it)) },
        )
        DisconnectAlertControls(draft = draft, onDraftChange = onDraftChange)
        SwitchRow(
            title = stringResource(R.string.edit_auto_volume),
            checked = draft.autoVolume,
            onCheckedChange = { onDraftChange(draft.copy(autoVolume = it)) },
        )
        SnoozeControls(draft = draft, onDraftChange = onDraftChange)
    }
}

@Composable
private fun DisconnectAlertControls(draft: AlarmDraft, onDraftChange: (AlarmDraft) -> Unit) {
    SwitchRow(
        title = stringResource(R.string.edit_disconnect_alert),
        checked = draft.disconnectAlertEnabled,
        onCheckedChange = { onDraftChange(draft.copy(disconnectAlertEnabled = it)) },
    )
    if (!draft.disconnectAlertEnabled) {
        return
    }
    SliderControl(
        title = stringResource(R.string.edit_disconnect_window),
        valueText = stringResource(R.string.edit_deadline_value, draft.windowMinutes),
        value = draft.windowMinutes,
        spec = WINDOW_SLIDER_SPEC,
        onValueChange = { onDraftChange(draft.copy(windowMinutes = it)) },
    )
    SliderControl(
        title = stringResource(R.string.edit_disconnect_debounce),
        valueText = stringResource(R.string.edit_debounce_value, draft.debounceSeconds),
        value = draft.debounceSeconds,
        spec = DEBOUNCE_SLIDER_SPEC,
        onValueChange = { onDraftChange(draft.copy(debounceSeconds = it)) },
    )
    SwitchRow(
        title = stringResource(R.string.edit_disconnect_repeat),
        checked = draft.disconnectAlertRepeatEnabled,
        onCheckedChange = { onDraftChange(draft.copy(disconnectAlertRepeatEnabled = it)) },
    )
    if (draft.disconnectAlertRepeatEnabled) {
        SliderControl(
            title = stringResource(R.string.edit_disconnect_repeat_interval),
            valueText = stringResource(R.string.edit_deadline_value, draft.disconnectAlertRepeatMinutes),
            value = draft.disconnectAlertRepeatMinutes,
            spec = REPEAT_SLIDER_SPEC,
            onValueChange = { onDraftChange(draft.copy(disconnectAlertRepeatMinutes = it)) },
        )
    }
}

@Composable
private fun SnoozeControls(draft: AlarmDraft, onDraftChange: (AlarmDraft) -> Unit) {
    SliderControl(
        title = stringResource(R.string.edit_snooze_minutes),
        valueText = stringResource(R.string.edit_deadline_value, draft.snoozeMinutes),
        value = draft.snoozeMinutes,
        spec = SNOOZE_MINUTES_SLIDER_SPEC,
        onValueChange = { onDraftChange(draft.copy(snoozeMinutes = it)) },
    )
    SliderControl(
        title = stringResource(R.string.edit_snooze_max),
        valueText = stringResource(R.string.edit_snooze_count_value, draft.snoozeMaxCount),
        value = draft.snoozeMaxCount,
        spec = SNOOZE_MAX_SLIDER_SPEC,
        onValueChange = { onDraftChange(draft.copy(snoozeMaxCount = it)) },
    )
}

@Composable
private fun DeadlineControl(mode: Mode, deadlineMinutes: Int, onDeadlineChange: (Int) -> Unit) {
    when (mode) {
        Mode.STRICT_SILENT -> Text(
            text = stringResource(R.string.edit_deadline_fixed_strict),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        Mode.FALLBACK -> Text(
            text = stringResource(R.string.edit_deadline_fixed_fallback),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        Mode.CUSTOM -> SliderControl(
            title = stringResource(R.string.edit_deadline_title),
            valueText = stringResource(R.string.edit_deadline_value, deadlineMinutes),
            value = deadlineMinutes,
            spec = DEADLINE_SLIDER_SPEC,
            onValueChange = onDeadlineChange,
        )
    }
}

@Composable
private fun SliderControl(
    title: String,
    valueText: String,
    value: Int,
    spec: SliderSpec,
    onValueChange: (Int) -> Unit,
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(text = title, color = MaterialTheme.colorScheme.onSurface)
            Text(text = valueText, color = OneWakeTheme.colors.textPrimary)
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onValueChange(it.roundToInt()) },
            valueRange = spec.range,
            steps = spec.steps,
        )
    }
}

@Composable
private fun SwitchRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.semantics { contentDescription = title },
        )
    }
}

@Composable
private fun SectionContainer(title: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = title,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelLarge,
        )
        content()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AlarmTimePickerDialog(
    initialHour: Int,
    initialMinute: Int,
    onConfirm: (Int, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val timePickerState = rememberTimePickerState(
        initialHour = initialHour,
        initialMinute = initialMinute,
        is24Hour = true,
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { onConfirm(timePickerState.hour, timePickerState.minute) }) {
                Text(stringResource(R.string.edit_time_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.edit_time_cancel))
            }
        },
        text = { TimePicker(state = timePickerState) },
    )
}

private enum class RepeatChoice { ONCE, EVERYDAY, WEEKDAYS, CUSTOM }

private data class SliderSpec(val range: ClosedFloatingPointRange<Float>, val steps: Int)

private data class AlarmDraft(
    val id: String?,
    val hour: Int,
    val minute: Int,
    val label: String,
    val days: Set<DayOfWeek>,
    val repeatChoice: RepeatChoice,
    val mode: Mode,
    val deadlineMinutes: Int,
    val autoResumeHeadphone: Boolean,
    val disconnectAlertEnabled: Boolean,
    val windowMinutes: Int,
    val debounceSeconds: Int,
    val autoVolume: Boolean,
    val enabled: Boolean,
    val bluetoothDevicesAreSpeakers: Boolean,
    val lightWakeEnabled: Boolean,
    val lightWakeLeadMinutes: Int,
    val snoozeMinutes: Int,
    val snoozeMaxCount: Int,
    val disconnectAlertRepeatEnabled: Boolean,
    val disconnectAlertRepeatMinutes: Int,
    val ringtoneUri: String?,
) {
    fun toAlarm(): Alarm = Alarm(
        id = id ?: UUID.randomUUID().toString(),
        hour = hour,
        minute = minute,
        days = days,
        enabled = enabled,
        label = label.trim(),
        mode = mode,
        deadlineMinutes = deadlineMinutes,
        autoResumeHeadphone = autoResumeHeadphone,
        disconnectAlertEnabled = disconnectAlertEnabled,
        disconnectAlertWindowMinutes = windowMinutes,
        disconnectAlertDebounceSeconds = debounceSeconds,
        autoVolume = autoVolume,
        bluetoothDevicesAreSpeakers = bluetoothDevicesAreSpeakers,
        lightWakeEnabled = lightWakeEnabled,
        lightWakeLeadMinutes = lightWakeLeadMinutes,
        snoozeMinutes = snoozeMinutes,
        snoozeMaxCount = snoozeMaxCount,
        disconnectAlertRepeatEnabled = disconnectAlertRepeatEnabled,
        disconnectAlertRepeatMinutes = disconnectAlertRepeatMinutes,
        ringtoneUri = ringtoneUri,
    )
}

private val AlarmDraftSaver: Saver<AlarmDraft, Any> = mapSaver(
    save = { draft ->
        mapOf(
            "id" to (draft.id ?: ""),
            "hour" to draft.hour,
            "minute" to draft.minute,
            "label" to draft.label,
            "days" to draft.days.joinToString(",") { day -> day.name },
            "repeatChoice" to draft.repeatChoice.name,
            "mode" to draft.mode.name,
            "deadlineMinutes" to draft.deadlineMinutes,
            "autoResumeHeadphone" to draft.autoResumeHeadphone,
            "disconnectAlertEnabled" to draft.disconnectAlertEnabled,
            "windowMinutes" to draft.windowMinutes,
            "debounceSeconds" to draft.debounceSeconds,
            "autoVolume" to draft.autoVolume,
            "enabled" to draft.enabled,
            "bluetoothDevicesAreSpeakers" to draft.bluetoothDevicesAreSpeakers,
            "lightWakeEnabled" to draft.lightWakeEnabled,
            "lightWakeLeadMinutes" to draft.lightWakeLeadMinutes,
            "snoozeMinutes" to draft.snoozeMinutes,
            "snoozeMaxCount" to draft.snoozeMaxCount,
            "disconnectAlertRepeatEnabled" to draft.disconnectAlertRepeatEnabled,
            "disconnectAlertRepeatMinutes" to draft.disconnectAlertRepeatMinutes,
            "ringtoneUri" to (draft.ringtoneUri ?: ""),
        )
    },
    restore = { values ->
        AlarmDraft(
            id = (values["id"] as String).ifEmpty { null },
            hour = values["hour"] as Int,
            minute = values["minute"] as Int,
            label = values["label"] as String,
            days = (values["days"] as String)
                .split(",")
                .filter { it.isNotBlank() }
                .map { DayOfWeek.valueOf(it) }
                .toSet(),
            repeatChoice = RepeatChoice.valueOf(values["repeatChoice"] as String),
            mode = Mode.valueOf(values["mode"] as String),
            deadlineMinutes = values["deadlineMinutes"] as Int,
            autoResumeHeadphone = values["autoResumeHeadphone"] as Boolean,
            disconnectAlertEnabled = values["disconnectAlertEnabled"] as Boolean,
            windowMinutes = values["windowMinutes"] as Int,
            debounceSeconds = values["debounceSeconds"] as Int,
            autoVolume = values["autoVolume"] as Boolean,
            enabled = values["enabled"] as Boolean,
            bluetoothDevicesAreSpeakers = values["bluetoothDevicesAreSpeakers"] as Boolean,
            lightWakeEnabled = values["lightWakeEnabled"] as Boolean,
            lightWakeLeadMinutes = values["lightWakeLeadMinutes"] as Int,
            snoozeMinutes = values["snoozeMinutes"] as Int,
            snoozeMaxCount = values["snoozeMaxCount"] as Int,
            disconnectAlertRepeatEnabled = values["disconnectAlertRepeatEnabled"] as Boolean,
            disconnectAlertRepeatMinutes = values["disconnectAlertRepeatMinutes"] as Int,
            ringtoneUri = (values["ringtoneUri"] as String).ifEmpty { null },
        )
    },
)

private fun newDraft(): AlarmDraft = AlarmDraft(
    id = null,
    hour = DEFAULT_HOUR,
    minute = DEFAULT_MINUTE,
    label = "",
    days = emptySet(),
    repeatChoice = RepeatChoice.ONCE,
    mode = Mode.FALLBACK,
    deadlineMinutes = Alarm.DEFAULT_DEADLINE_MINUTES,
    autoResumeHeadphone = true,
    disconnectAlertEnabled = true,
    windowMinutes = Alarm.DEFAULT_DISCONNECT_ALERT_WINDOW_MINUTES,
    debounceSeconds = Alarm.DEFAULT_DISCONNECT_ALERT_DEBOUNCE_SECONDS,
    autoVolume = true,
    enabled = true,
    bluetoothDevicesAreSpeakers = false,
    lightWakeEnabled = false,
    lightWakeLeadMinutes = Alarm.DEFAULT_LIGHT_WAKE_LEAD_MINUTES,
    snoozeMinutes = Alarm.DEFAULT_SNOOZE_MINUTES,
    snoozeMaxCount = Alarm.DEFAULT_SNOOZE_MAX_COUNT,
    disconnectAlertRepeatEnabled = false,
    disconnectAlertRepeatMinutes = Alarm.DEFAULT_DISCONNECT_ALERT_REPEAT_MINUTES,
    ringtoneUri = null,
)

private fun Alarm.toDraft(): AlarmDraft = AlarmDraft(
    id = id,
    hour = hour,
    minute = minute,
    label = label,
    days = days,
    repeatChoice = choiceFor(days),
    mode = mode,
    deadlineMinutes = deadlineMinutes,
    autoResumeHeadphone = autoResumeHeadphone,
    disconnectAlertEnabled = disconnectAlertEnabled,
    windowMinutes = disconnectAlertWindowMinutes,
    debounceSeconds = disconnectAlertDebounceSeconds,
    autoVolume = autoVolume,
    enabled = enabled,
    bluetoothDevicesAreSpeakers = bluetoothDevicesAreSpeakers,
    lightWakeEnabled = lightWakeEnabled,
    lightWakeLeadMinutes = lightWakeLeadMinutes,
    snoozeMinutes = snoozeMinutes,
    snoozeMaxCount = snoozeMaxCount,
    disconnectAlertRepeatEnabled = disconnectAlertRepeatEnabled,
    disconnectAlertRepeatMinutes = disconnectAlertRepeatMinutes,
    ringtoneUri = ringtoneUri,
)

private fun choiceFor(days: Set<DayOfWeek>): RepeatChoice = when {
    days.isEmpty() -> RepeatChoice.ONCE
    days.size == ALL_DAYS_COUNT -> RepeatChoice.EVERYDAY
    days == WEEKDAYS -> RepeatChoice.WEEKDAYS
    else -> RepeatChoice.CUSTOM
}

private fun applyRepeatChoice(choice: RepeatChoice, currentDays: Set<DayOfWeek>): Set<DayOfWeek> = when (choice) {
    RepeatChoice.ONCE -> emptySet()
    RepeatChoice.EVERYDAY -> ALL_WEEKDAYS
    RepeatChoice.WEEKDAYS -> WEEKDAYS
    RepeatChoice.CUSTOM -> currentDays.ifEmpty { WEEKDAYS }
}

@Composable
private fun repeatChoiceRes(choice: RepeatChoice): Int = when (choice) {
    RepeatChoice.ONCE -> R.string.repeat_once
    RepeatChoice.EVERYDAY -> R.string.repeat_everyday
    RepeatChoice.WEEKDAYS -> R.string.repeat_weekdays
    RepeatChoice.CUSTOM -> R.string.repeat_custom
}

@Composable
private fun modeRes(mode: Mode): Int = when (mode) {
    Mode.STRICT_SILENT -> R.string.mode_strict_silent
    Mode.FALLBACK -> R.string.mode_fallback
    Mode.CUSTOM -> R.string.mode_custom
}

@Composable
private fun weekdayShortRes(day: DayOfWeek): Int = when (day) {
    DayOfWeek.MONDAY -> R.string.weekday_short_mon
    DayOfWeek.TUESDAY -> R.string.weekday_short_tue
    DayOfWeek.WEDNESDAY -> R.string.weekday_short_wed
    DayOfWeek.THURSDAY -> R.string.weekday_short_thu
    DayOfWeek.FRIDAY -> R.string.weekday_short_fri
    DayOfWeek.SATURDAY -> R.string.weekday_short_sat
    DayOfWeek.SUNDAY -> R.string.weekday_short_sun
}

private val ALL_WEEKDAYS = DayOfWeek.entries.toSet()
private val WEEKDAYS = setOf(
    DayOfWeek.MONDAY,
    DayOfWeek.TUESDAY,
    DayOfWeek.WEDNESDAY,
    DayOfWeek.THURSDAY,
    DayOfWeek.FRIDAY,
)
private const val ALL_DAYS_COUNT = 7
private const val DEFAULT_HOUR = 7
private const val DEFAULT_MINUTE = 30
private val DEADLINE_SLIDER_SPEC = SliderSpec(0f..30f, 29)
private val WINDOW_SLIDER_SPEC = SliderSpec(5f..60f, 10)
private val DEBOUNCE_SLIDER_SPEC = SliderSpec(1f..30f, 28)
private val SNOOZE_MINUTES_SLIDER_SPEC = SliderSpec(1f..20f, 18)
private val SNOOZE_MAX_SLIDER_SPEC = SliderSpec(0f..10f, 9)
private val REPEAT_SLIDER_SPEC = SliderSpec(1f..15f, 13)
