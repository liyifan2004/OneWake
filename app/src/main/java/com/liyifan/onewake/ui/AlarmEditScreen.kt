// [INPUT]: 依赖 Compose Material3/Foundation、androidx.activity.compose.BackHandler、androidx.activity.compose.rememberLauncherForActivityResult、android.media.RingtoneManager、R.string、core 包 Alarm/Mode、AlarmFormatting、ModeLinkedControl 判定、ui/components 的 OneWakeTopBar/OneWakeCard/OneWakeSectionTitle/OneWakeChip/OneWakeTextField/OneWakeSlider/OneWakeSwitch/OneWakeSecondaryButton/OneWakeDangerButton/OneWakeDangerConfirm、ui/theme 的 OneWakeTheme/oneWakePressScale 与 java.time.DayOfWeek/UUID
// [OUTPUT]: 提供 AlarmEditScreen：顶栏固定（页面底色 + 底部分隔 + 返回 48dp + 保存主按钮 40dp/48dp 热区）与下方裁切滚动内容（底部 24dp）；六组卡片（时间与重复含可点时间区与「点击修改」提示、备注主色与首页默认文案一致 / 唤醒方式含模式三选一解释、光唤醒、铃声 / 高级设置默认折叠且标题「高级设置（N 项）」展开内容并入同一张卡、16dp 箭头，内部兜底与安全、提醒、贪睡三组且兜底分钟按模式呈现：严格静音禁用滑杆 + 说明、兜底唤醒可点行显示当前 10 分钟点击进入自定义、自定义滑杆；严格静音联动禁用自动音量并保留重连耳机自动切回 / 危险区删除闹钟二次确认）；时间对话框 12 小时制加 AM/PM（上午/下午）与取消文字次色/确定琥珀；芯片间距 12dp；草稿用 rememberSaveable 在配置变更后保留；导出 EDIT_HEADER_TAG/EDIT_SCROLL_TAG/ADVANCED_CHEVRON_TAG 供实测
// [POS]: ui 包的闹钟编辑页。MainActivity 负责持久化与调度；本文件用 AlarmDraft 维护表单状态并通过 AlarmDraftSaver 保存到 Bundle；模式联动判定来自 ModeLinkedControl.kt 并已接线到兜底分钟、自动音量与重连耳机自动切回。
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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liyifan.onewake.R
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.ui.components.OneWakeCard
import com.liyifan.onewake.ui.components.OneWakeChip
import com.liyifan.onewake.ui.components.OneWakeChipSpacing
import com.liyifan.onewake.ui.components.OneWakeDangerButton
import com.liyifan.onewake.ui.components.OneWakeDangerConfirm
import com.liyifan.onewake.ui.components.OneWakeSecondaryButton
import com.liyifan.onewake.ui.components.OneWakeSectionTitle
import com.liyifan.onewake.ui.components.OneWakeSlider
import com.liyifan.onewake.ui.components.OneWakeSwitch
import com.liyifan.onewake.ui.components.OneWakeTextField
import com.liyifan.onewake.ui.components.OneWakeTopBar
import com.liyifan.onewake.ui.components.OneWakeTopBarAction
import com.liyifan.onewake.ui.theme.OneWakeTheme
import com.liyifan.onewake.ui.theme.oneWakePressScale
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
            .safeDrawingPadding(),
    ) {
        AlarmEditHeader(
            isNew = initialAlarm == null,
            onBack = onBack,
            onSave = { onSave(draft.toAlarm()) },
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
                .testTag(EDIT_SCROLL_TAG)
                .verticalScroll(rememberScrollState())
                .padding(bottom = PAGE_BOTTOM_PADDING),
        ) {
            AlarmEditForm(
                draft = draft,
                advancedExpanded = advancedExpanded,
                onDraftChange = { draft = it },
                onToggleAdvanced = { advancedExpanded = !advancedExpanded },
                onTimeClick = { showTimePicker = true },
            ) {
                if (initialAlarm != null) {
                    EditGroup(title = stringResource(R.string.edit_group_danger)) {
                        DeleteAlarmButton(
                            alarm = initialAlarm,
                            onDelete = onDelete,
                            modifier = Modifier.align(Alignment.Start),
                        )
                    }
                }
            }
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
private fun AlarmEditForm(
    draft: AlarmDraft,
    advancedExpanded: Boolean,
    onDraftChange: (AlarmDraft) -> Unit,
    onToggleAdvanced: () -> Unit,
    onTimeClick: () -> Unit,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
) {
    Column(
        modifier = Modifier.padding(
            start = PAGE_HORIZONTAL_PADDING,
            end = PAGE_HORIZONTAL_PADDING,
            top = PAGE_VERTICAL_PADDING,
            bottom = 0.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(GROUP_SPACING),
    ) {
        TimeRepeatGroup(draft = draft, onDraftChange = onDraftChange, onTimeClick = onTimeClick)
        WakeGroup(draft = draft, onDraftChange = onDraftChange)
        AdvancedCard(
            draft = draft,
            expanded = advancedExpanded,
            itemCount = advancedItemCount(draft),
            onToggle = onToggleAdvanced,
            onDraftChange = onDraftChange,
        )
        if (footer != null) {
            footer()
        }
    }
}

@Composable
private fun TimeRepeatGroup(
    draft: AlarmDraft,
    onDraftChange: (AlarmDraft) -> Unit,
    onTimeClick: () -> Unit,
) {
    EditGroup(title = stringResource(R.string.edit_group_time_repeat)) {
        TimeBlockRow(hour = draft.hour, minute = draft.minute, onClick = onTimeClick)
        OneWakeTextField(
            value = draft.label,
            onValueChange = { onDraftChange(draft.copy(label = it)) },
            label = stringResource(R.string.edit_label_field),
            placeholder = stringResource(R.string.edit_label_placeholder),
            containerColor = OneWakeTheme.colors.surfaceControl,
        )
        Text(
            text = stringResource(R.string.edit_repeat),
            color = OneWakeTheme.colors.textSecondary,
            style = MaterialTheme.typography.labelLarge,
        )
        RepeatChips(
            repeatChoice = draft.repeatChoice,
            days = draft.days,
            onChoiceChange = { choice ->
                onDraftChange(draft.copy(repeatChoice = choice, days = applyRepeatChoice(choice, draft.days)))
            },
            onToggleDay = { day ->
                onDraftChange(draft.copy(days = if (day in draft.days) draft.days - day else draft.days + day))
            },
        )
    }
}

@Composable
private fun WakeGroup(draft: AlarmDraft, onDraftChange: (AlarmDraft) -> Unit) {
    EditGroup(title = stringResource(R.string.edit_group_wake)) {
        ModeControls(mode = draft.mode, onModeChange = { onDraftChange(draft.copy(mode = it)) })
        LightWakeControls(draft = draft, onDraftChange = onDraftChange)
        RingtoneControls(draft = draft, onDraftChange = onDraftChange)
    }
}

@Composable
private fun AdvancedCard(
    draft: AlarmDraft,
    expanded: Boolean,
    itemCount: Int,
    onToggle: () -> Unit,
    onDraftChange: (AlarmDraft) -> Unit,
) {
    OneWakeCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = MIN_TOUCH_TARGET)
                .clickable(
                    role = Role.Button,
                    onClick = onToggle,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.edit_advanced_title, itemCount),
                color = OneWakeTheme.colors.textPrimary,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            ChevronGlyph(
                direction = if (expanded) ChevronDirection.UP else ChevronDirection.DOWN,
                modifier = Modifier.testTag(ADVANCED_CHEVRON_TAG),
            )
        }
        if (expanded) {
            AdvancedCardExpandedContent(draft = draft, onDraftChange = onDraftChange)
        }
    }
}

@Composable
private fun AdvancedCardExpandedContent(draft: AlarmDraft, onDraftChange: (AlarmDraft) -> Unit) {
    HorizontalDivider(color = OneWakeTheme.colors.surfaceBorder, thickness = 1.dp)
    CardSection(title = stringResource(R.string.edit_group_safety)) {
        SafetyControls(draft = draft, onDraftChange = onDraftChange)
    }
    CardSection(title = stringResource(R.string.edit_group_reminder)) {
        DisconnectAlertControls(draft = draft, onDraftChange = onDraftChange)
    }
    CardSection(title = stringResource(R.string.edit_group_snooze)) {
        SnoozeControls(draft = draft, onDraftChange = onDraftChange)
    }
}

@Composable
private fun SafetyControls(draft: AlarmDraft, onDraftChange: (AlarmDraft) -> Unit) {
    DeadlineControl(draft = draft, onDraftChange = onDraftChange)
    SwitchRow(
        title = stringResource(R.string.edit_auto_resume),
        checked = draft.autoResumeHeadphone,
        enabled = isControlEnabled(ModeLinkedControl.AUTO_RESUME, draft.mode),
        onCheckedChange = { onDraftChange(draft.copy(autoResumeHeadphone = it)) },
    )
    SwitchRow(
        title = stringResource(R.string.edit_bluetooth_as_speaker),
        checked = draft.bluetoothDevicesAreSpeakers,
        onCheckedChange = { onDraftChange(draft.copy(bluetoothDevicesAreSpeakers = it)) },
    )
    SwitchRow(
        title = stringResource(R.string.edit_auto_volume),
        checked = draft.autoVolume,
        enabled = isControlEnabled(ModeLinkedControl.AUTO_VOLUME, draft.mode),
        onCheckedChange = { onDraftChange(draft.copy(autoVolume = it)) },
    )
    if (showsStrictSilentNote(draft.mode)) {
        Text(
            text = stringResource(R.string.edit_strict_silent_note),
            color = OneWakeTheme.colors.textSecondary,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun CardSection(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(CONTROL_SPACING)) {
        OneWakeSectionTitle(text = title)
        content()
    }
}

@Composable
private fun EditGroup(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(SECTION_TITLE_SPACING)) {
        OneWakeSectionTitle(text = title)
        OneWakeCard(content = content)
    }
}

@Composable
private fun DeleteAlarmButton(
    alarm: Alarm,
    onDelete: (Alarm) -> Unit,
    modifier: Modifier = Modifier,
) {
    OneWakeDangerButton(
        text = stringResource(R.string.edit_delete),
        confirm = OneWakeDangerConfirm(
            title = stringResource(R.string.edit_delete_confirm_title),
            text = stringResource(R.string.edit_delete_confirm_text),
            confirmLabel = stringResource(R.string.edit_delete_confirm_ok),
            dismissLabel = stringResource(R.string.edit_delete_confirm_cancel),
        ),
        onConfirmed = { onDelete(alarm) },
        modifier = modifier,
    )
}

@Composable
private fun AlarmEditHeader(isNew: Boolean, onBack: () -> Unit, onSave: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .testTag(EDIT_HEADER_TAG),
    ) {
        OneWakeTopBar(
            title = stringResource(if (isNew) R.string.edit_title_new else R.string.edit_title_edit),
            onBack = onBack,
            backContentDescription = stringResource(R.string.edit_back),
            action = OneWakeTopBarAction(
                label = stringResource(R.string.edit_save),
                onClick = onSave,
            ),
        )
        HorizontalDivider(
            color = OneWakeTheme.colors.surfaceBorder,
            thickness = TOP_BAR_DIVIDER_THICKNESS,
        )
    }
}

@Composable
private fun TimeBlockRow(hour: Int, minute: Int, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(TIME_BLOCK_RADIUS))
            .oneWakePressScale(interactionSource = interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(vertical = TIME_BLOCK_VERTICAL_PADDING),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = formatAlarmTime(hour, minute),
            color = MaterialTheme.colorScheme.primary,
            fontSize = TIME_FONT_SIZE,
            fontWeight = FontWeight.Bold,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(HINT_CHEVRON_SPACING),
        ) {
            Text(
                text = stringResource(R.string.edit_time_tap_hint),
                color = OneWakeTheme.colors.textSecondary,
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = CHEVRON,
                color = OneWakeTheme.colors.textSecondary,
                style = MaterialTheme.typography.titleLarge,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RepeatChips(
    repeatChoice: RepeatChoice,
    days: Set<DayOfWeek>,
    onChoiceChange: (RepeatChoice) -> Unit,
    onToggleDay: (DayOfWeek) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(CHIP_ROW_SPACING)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(CHIP_SPACING),
            verticalArrangement = Arrangement.spacedBy(CHIP_ROW_SPACING),
        ) {
            RepeatChoice.entries.forEach { choice ->
                OneWakeChip(
                    text = stringResource(repeatChoiceRes(choice)),
                    selected = repeatChoice == choice,
                    onClick = { onChoiceChange(choice) },
                )
            }
        }
        if (repeatChoice == RepeatChoice.CUSTOM) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(CHIP_SPACING),
                verticalArrangement = Arrangement.spacedBy(CHIP_ROW_SPACING),
            ) {
                orderedWeekdays(ALL_WEEKDAYS).forEach { day ->
                    OneWakeChip(
                        text = stringResource(weekdayShortRes(day)),
                        selected = day in days,
                        onClick = { onToggleDay(day) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModeControls(mode: Mode, onModeChange: (Mode) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(CONTROL_SPACING)) {
        Text(
            text = stringResource(R.string.edit_mode),
            color = OneWakeTheme.colors.textSecondary,
            style = MaterialTheme.typography.labelLarge,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(CHIP_SPACING),
            verticalArrangement = Arrangement.spacedBy(CHIP_ROW_SPACING),
        ) {
            Mode.entries.forEach { option ->
                OneWakeChip(
                    text = stringResource(modeRes(option)),
                    selected = mode == option,
                    onClick = { onModeChange(option) },
                )
            }
        }
        Text(
            text = stringResource(modeDescriptionRes(mode)),
            color = OneWakeTheme.colors.textSecondary,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LightWakeControls(draft: AlarmDraft, onDraftChange: (AlarmDraft) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(CONTROL_SPACING)) {
        Text(
            text = stringResource(R.string.edit_light_wake),
            color = OneWakeTheme.colors.textSecondary,
            style = MaterialTheme.typography.labelLarge,
        )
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
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(CHIP_SPACING),
                verticalArrangement = Arrangement.spacedBy(CHIP_ROW_SPACING),
            ) {
                Alarm.LIGHT_WAKE_LEAD_OPTIONS.filter { it > 0 }.sorted().forEach { minutes ->
                    OneWakeChip(
                        text = stringResource(R.string.edit_light_wake_lead_option, minutes),
                        selected = draft.lightWakeLeadMinutes == minutes,
                        onClick = { onDraftChange(draft.copy(lightWakeLeadMinutes = minutes)) },
                    )
                }
            }
        }
        Text(
            text = stringResource(R.string.edit_light_wake_risk),
            color = OneWakeTheme.colors.textSecondary,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun RingtoneControls(draft: AlarmDraft, onDraftChange: (AlarmDraft) -> Unit) {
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
    Column(verticalArrangement = Arrangement.spacedBy(CONTROL_SPACING)) {
        Text(
            text = stringResource(R.string.edit_ringtone),
            color = OneWakeTheme.colors.textSecondary,
            style = MaterialTheme.typography.labelLarge,
        )
        Text(
            text = ringtoneValueLabel(draft.ringtoneUri),
            color = OneWakeTheme.colors.textPrimary,
            style = MaterialTheme.typography.bodyLarge,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(RINGTONE_ACTION_SPACING),
            verticalArrangement = Arrangement.spacedBy(RINGTONE_ACTION_SPACING),
        ) {
            OneWakeSecondaryButton(
                text = stringResource(R.string.edit_ringtone_pick),
                onClick = { picker.launch(ringtonePickerIntent(context, draft.ringtoneUri)) },
            )
            if (draft.ringtoneUri != null) {
                OneWakeSecondaryButton(
                    text = stringResource(R.string.edit_ringtone_builtin),
                    onClick = { onDraftChange(draft.copy(ringtoneUri = null)) },
                )
            }
        }
        if (draft.ringtoneUri != null) {
            Text(
                text = stringResource(R.string.edit_ringtone_hint),
                color = OneWakeTheme.colors.textTertiary,
                style = MaterialTheme.typography.bodySmall,
            )
        }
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
private fun DisconnectAlertControls(draft: AlarmDraft, onDraftChange: (AlarmDraft) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(CONTROL_SPACING)) {
        SwitchRow(
            title = stringResource(R.string.edit_disconnect_alert),
            checked = draft.disconnectAlertEnabled,
            onCheckedChange = { onDraftChange(draft.copy(disconnectAlertEnabled = it)) },
        )
        if (!draft.disconnectAlertEnabled) {
            return@Column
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
}

@Composable
private fun SnoozeControls(draft: AlarmDraft, onDraftChange: (AlarmDraft) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(CONTROL_SPACING)) {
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
}

@Composable
private fun DeadlineControl(draft: AlarmDraft, onDraftChange: (AlarmDraft) -> Unit) {
    when (draft.mode) {
        Mode.STRICT_SILENT -> Column(verticalArrangement = Arrangement.spacedBy(CONTROL_SPACING)) {
            SliderControl(
                title = stringResource(R.string.edit_deadline_title),
                valueText = stringResource(R.string.edit_deadline_value, draft.deadlineMinutes),
                value = draft.deadlineMinutes,
                spec = DEADLINE_SLIDER_SPEC,
                enabled = isControlEnabled(ModeLinkedControl.DEADLINE_MINUTES, draft.mode),
                onValueChange = { onDraftChange(draft.copy(deadlineMinutes = it)) },
            )
            Text(
                text = stringResource(R.string.edit_strict_silent_note),
                color = OneWakeTheme.colors.textSecondary,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Mode.FALLBACK -> FallbackDeadlineRow(
            valueText = stringResource(R.string.edit_deadline_value, Alarm.DEFAULT_DEADLINE_MINUTES),
            onClick = {
                onDraftChange(
                    draft.copy(
                        mode = Mode.CUSTOM,
                        deadlineMinutes = Alarm.DEFAULT_DEADLINE_MINUTES,
                    ),
                )
            },
        )
        Mode.CUSTOM -> SliderControl(
            title = stringResource(R.string.edit_deadline_title),
            valueText = stringResource(R.string.edit_deadline_value, draft.deadlineMinutes),
            value = draft.deadlineMinutes,
            spec = DEADLINE_SLIDER_SPEC,
            enabled = isControlEnabled(ModeLinkedControl.DEADLINE_MINUTES, draft.mode),
            onValueChange = { onDraftChange(draft.copy(deadlineMinutes = it)) },
        )
    }
}

@Composable
private fun FallbackDeadlineRow(valueText: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = MIN_TOUCH_TARGET)
            .clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = stringResource(R.string.edit_deadline_title),
            color = OneWakeTheme.colors.textPrimary,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(HINT_CHEVRON_SPACING),
        ) {
            Text(
                text = valueText,
                color = OneWakeTheme.colors.textPrimary,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
            )
            ChevronGlyph(direction = ChevronDirection.RIGHT)
        }
    }
}

@Composable
private fun SliderControl(
    title: String,
    valueText: String,
    value: Int,
    spec: SliderSpec,
    onValueChange: (Int) -> Unit,
    enabled: Boolean = true,
) {
    OneWakeSlider(
        title = title,
        valueText = valueText,
        value = value.toFloat(),
        valueRange = spec.range,
        step = spec.step,
        enabled = enabled,
        contentDescription = title,
        onValueChange = { onValueChange(it.roundToInt()) },
    )
}

@Composable
private fun SwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = MIN_TOUCH_TARGET),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            color = if (enabled) OneWakeTheme.colors.textPrimary else OneWakeTheme.colors.textTertiary,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        OneWakeSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            modifier = Modifier.semantics { contentDescription = title },
        )
    }
}

@Composable
private fun ChevronGlyph(
    direction: ChevronDirection,
    modifier: Modifier = Modifier,
) {
    val color = OneWakeTheme.colors.textSecondary
    Canvas(modifier = modifier.size(CHEVRON_SIZE)) {
        val strokeWidth = CHEVRON_STROKE.toPx()
        val width = size.width
        val height = size.height
        when (direction) {
            ChevronDirection.DOWN -> {
                drawLine(
                    color = color,
                    start = Offset(width * CHEVRON_SIDE_FRACTION, height * CHEVRON_NEAR_FRACTION),
                    end = Offset(width / 2f, height * CHEVRON_FAR_FRACTION),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = color,
                    start = Offset(width / 2f, height * CHEVRON_FAR_FRACTION),
                    end = Offset(width * (1f - CHEVRON_SIDE_FRACTION), height * CHEVRON_NEAR_FRACTION),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round,
                )
            }
            ChevronDirection.UP -> {
                drawLine(
                    color = color,
                    start = Offset(width * CHEVRON_SIDE_FRACTION, height * CHEVRON_FAR_FRACTION),
                    end = Offset(width / 2f, height * CHEVRON_NEAR_FRACTION),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = color,
                    start = Offset(width / 2f, height * CHEVRON_NEAR_FRACTION),
                    end = Offset(width * (1f - CHEVRON_SIDE_FRACTION), height * CHEVRON_FAR_FRACTION),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round,
                )
            }
            ChevronDirection.RIGHT -> {
                drawLine(
                    color = color,
                    start = Offset(width * CHEVRON_NEAR_FRACTION, height * CHEVRON_SIDE_FRACTION),
                    end = Offset(width * CHEVRON_FAR_FRACTION, height / 2f),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = color,
                    start = Offset(width * CHEVRON_FAR_FRACTION, height / 2f),
                    end = Offset(width * CHEVRON_NEAR_FRACTION, height * (1f - CHEVRON_SIDE_FRACTION)),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round,
                )
            }
        }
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
        is24Hour = false,
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = { onConfirm(timePickerState.hour, timePickerState.minute) },
                modifier = Modifier.heightIn(min = MIN_TOUCH_TARGET),
            ) {
                Text(
                    text = stringResource(R.string.edit_time_confirm),
                    color = OneWakeTheme.colors.brand,
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = MIN_TOUCH_TARGET),
            ) {
                Text(
                    text = stringResource(R.string.edit_time_cancel),
                    color = OneWakeTheme.colors.textSecondary,
                )
            }
        },
        text = { TimePicker(state = timePickerState) },
    )
}

private enum class ChevronDirection { UP, DOWN, RIGHT }

private enum class RepeatChoice { ONCE, EVERYDAY, WEEKDAYS, CUSTOM }

private data class SliderSpec(val range: ClosedFloatingPointRange<Float>, val step: Float)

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

private fun advancedItemCount(draft: AlarmDraft): Int {
    val reminderItems = when {
        !draft.disconnectAlertEnabled -> REMINDER_SWITCH_ONLY_ITEMS
        draft.disconnectAlertRepeatEnabled -> REMINDER_WITH_REPEAT_ITEMS
        else -> REMINDER_DEFAULT_ITEMS
    }
    return SAFETY_ITEMS + reminderItems + SNOOZE_ITEMS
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
private fun modeDescriptionRes(mode: Mode): Int = when (mode) {
    Mode.STRICT_SILENT -> R.string.edit_mode_desc_strict
    Mode.FALLBACK -> R.string.edit_mode_desc_fallback
    Mode.CUSTOM -> R.string.edit_mode_desc_custom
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
private const val CHEVRON = "›"
private const val SAFETY_ITEMS = 4
private const val REMINDER_SWITCH_ONLY_ITEMS = 1
private const val REMINDER_DEFAULT_ITEMS = 4
private const val REMINDER_WITH_REPEAT_ITEMS = 5
private const val SNOOZE_ITEMS = 2
private val PAGE_HORIZONTAL_PADDING = 16.dp
private val PAGE_VERTICAL_PADDING = 8.dp
private val PAGE_BOTTOM_PADDING = 24.dp
private val TOP_BAR_DIVIDER_THICKNESS = 1.dp
private val CHEVRON_SIZE = 16.dp
private val CHEVRON_STROKE = 2.dp
private const val CHEVRON_SIDE_FRACTION = 0.22f
private const val CHEVRON_NEAR_FRACTION = 0.30f
private const val CHEVRON_FAR_FRACTION = 0.70f
internal const val EDIT_HEADER_TAG = "edit_header"
internal const val EDIT_SCROLL_TAG = "edit_scroll"
internal const val ADVANCED_CHEVRON_TAG = "edit_advanced_chevron"
private val GROUP_SPACING = 20.dp
private val SECTION_TITLE_SPACING = 8.dp
private val CONTROL_SPACING = 8.dp
private val CHIP_SPACING = OneWakeChipSpacing
private val CHIP_ROW_SPACING = OneWakeChipSpacing
private val RINGTONE_ACTION_SPACING = 8.dp
private val HINT_CHEVRON_SPACING = 4.dp
private val TIME_BLOCK_RADIUS = 12.dp
private val TIME_BLOCK_VERTICAL_PADDING = 4.dp
private val TIME_FONT_SIZE = 64.sp
private val MIN_TOUCH_TARGET = 48.dp
private val DEADLINE_SLIDER_SPEC = SliderSpec(0f..30f, 1f)
private val WINDOW_SLIDER_SPEC = SliderSpec(5f..60f, 5f)
private val DEBOUNCE_SLIDER_SPEC = SliderSpec(1f..30f, 1f)
private val SNOOZE_MINUTES_SLIDER_SPEC = SliderSpec(1f..20f, 1f)
private val SNOOZE_MAX_SLIDER_SPEC = SliderSpec(0f..10f, 1f)
private val REPEAT_SLIDER_SPEC = SliderSpec(1f..15f, 1f)
