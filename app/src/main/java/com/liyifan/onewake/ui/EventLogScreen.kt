// [INPUT]: 依赖 Compose Material3/Foundation、androidx.activity.compose.BackHandler、R.string、core 包 RecordedEvent/Alarm、ui/components 的 OneWakeTopBar/OneWakeChipRow/OneWakeChip/OneWakeDangerButton/OneWakeDangerConfirm 与 ui/theme 的 OneWakeTheme 语义色、java.time
// [OUTPUT]: 提供 EventLogScreen 事件记录页（顶栏返回图标 + 危险描边按钮「清空记录」二次确认、横向滚动渐隐筛选芯片（视觉高 40dp、热区 48dp、间距 12dp）、紧凑事件列表：每行时间 + 事件 + 闹钟并分色与术语本地化（含光唤醒开始/结束/跳过与「会话已过期」标签），同一秒内显示文案完全相同的事件经 mergeSameSecondEvents 合并为一条，分隔线与行内文字共用 16dp 左内边距）、alarmDisplayName、formatEventTime、eventTypeLabel、eventDetailLabel、eventTone 与 mergeSameSecondEvents
// [POS]: ui 包的诊断查看页。MainActivity 读取 EventLog 并倒序传入，同时传入当前闹钟用于筛选与把 alarmId 显示为时间 + 备注；清空由外部回调执行。正常事件用文字主色，降级与异常用警戒色（含跳过光唤醒与 SESSION_EXPIRED），试跑用文字次色；事件术语收敛为「外放失败」「闹钟已设定」「试跑开始」；参数 bottomContentInset 追加到列表末尾内边距（横幅可见时等于横幅高度）。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liyifan.onewake.R
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.storage.RecordedEvent
import com.liyifan.onewake.ui.components.OneWakeChip
import com.liyifan.onewake.ui.components.OneWakeChipRow
import com.liyifan.onewake.ui.components.OneWakeDangerButton
import com.liyifan.onewake.ui.components.OneWakeDangerConfirm
import com.liyifan.onewake.ui.components.OneWakeTopBar
import com.liyifan.onewake.ui.theme.OneWakeColors
import com.liyifan.onewake.ui.theme.OneWakeTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun EventLogScreen(
    events: List<RecordedEvent>,
    onBack: () -> Unit,
    errorMessage: String? = null,
    modifier: Modifier = Modifier,
    alarms: List<Alarm> = emptyList(),
    onClear: (() -> Unit)? = null,
    bottomContentInset: Dp = 0.dp,
) {
    BackHandler(onBack = onBack)
    var selectedAlarmId by rememberSaveable { mutableStateOf<String?>(null) }
    val mergedEvents = mergeSameSecondEvents(events)
    val visibleEvents = if (selectedAlarmId == null) mergedEvents else mergedEvents.filter { it.alarmId == selectedAlarmId }
    val canClear = onClear != null && events.isNotEmpty() && errorMessage == null
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding(),
    ) {
        EventLogHeader(
            onBack = onBack,
            canClear = canClear,
            onClear = onClear,
        )
        when {
            errorMessage != null -> EventLogMessage(text = errorMessage, color = MaterialTheme.colorScheme.error)
            events.isNotEmpty() && alarms.isNotEmpty() -> AlarmFilterRow(
                alarms = alarms,
                selectedAlarmId = selectedAlarmId,
                onSelect = { selectedAlarmId = it },
            )
            else -> Unit
        }
        when {
            errorMessage != null -> Unit
            visibleEvents.isEmpty() -> EventLogMessage(
                text = stringResource(R.string.events_empty),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            else -> EventLogList(events = visibleEvents, alarms = alarms, bottomContentInset = bottomContentInset)
        }
    }
}

@Composable
private fun EventLogHeader(
    onBack: () -> Unit,
    canClear: Boolean,
    onClear: (() -> Unit)?,
) {
    OneWakeTopBar(
        title = stringResource(R.string.events_title),
        onBack = onBack,
        backContentDescription = stringResource(R.string.events_back),
        trailingContent = if (canClear && onClear != null) {
            {
                OneWakeDangerButton(
                    text = stringResource(R.string.events_clear),
                    confirm = OneWakeDangerConfirm(
                        title = stringResource(R.string.events_clear_confirm_title),
                        text = stringResource(R.string.events_clear_confirm_text),
                        confirmLabel = stringResource(R.string.events_clear_confirm),
                        dismissLabel = stringResource(R.string.events_cancel),
                    ),
                    onConfirmed = onClear,
                )
            }
        } else {
            null
        },
    )
}

@Composable
private fun AlarmFilterRow(
    alarms: List<Alarm>,
    selectedAlarmId: String?,
    onSelect: (String?) -> Unit,
) {
    OneWakeChipRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, top = 4.dp, bottom = 4.dp),
        fadeColor = OneWakeTheme.colors.surfaceBackground,
    ) {
        OneWakeChip(
            text = stringResource(R.string.events_filter_all),
            selected = selectedAlarmId == null,
            onClick = { onSelect(null) },
        )
        alarms.forEach { alarm ->
            OneWakeChip(
                text = alarmDisplayName(alarm.id, alarms),
                selected = selectedAlarmId == alarm.id,
                onClick = { onSelect(alarm.id) },
            )
        }
    }
}

@Composable
private fun EventLogMessage(text: String, color: Color) {
    Text(
        text = text,
        color = color,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.padding(24.dp),
    )
}

@Composable
private fun EventLogList(events: List<RecordedEvent>, alarms: List<Alarm>, bottomContentInset: Dp) {
    val dividerColor = OneWakeTheme.colors.surfaceBorder
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp + bottomContentInset),
    ) {
        itemsIndexed(events) { index, event ->
            EventLogRow(event = event, alarms = alarms)
            if (index < events.lastIndex) {
                HorizontalDivider(
                    color = dividerColor,
                    thickness = 1.dp,
                    modifier = Modifier
                        .padding(horizontal = LIST_HORIZONTAL_PADDING)
                        .testTag(EVENT_DIVIDER_TAG),
                )
            }
        }
    }
}

@Composable
private fun EventLogRow(event: RecordedEvent, alarms: List<Alarm>) {
    val colors = OneWakeTheme.colors
    val alarmText = event.alarmId
        ?.takeIf { it.isNotBlank() }
        ?.let { alarmId -> alarmDisplayName(alarmId, alarms) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = LIST_HORIZONTAL_PADDING)
            .padding(vertical = ROW_VERTICAL_PADDING),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = formatEventTime(event.timestampMillis),
            color = colors.textSecondary,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            modifier = Modifier.width(TIME_COLUMN_WIDTH),
        )
        EventRowTextColumn(
            event = event,
            eventColor = eventToneColor(eventTone(event.type), colors),
            modifier = Modifier
                .weight(1f)
                .padding(start = COLUMN_GAP),
        )
        if (alarmText != null) {
            Text(
                text = alarmText,
                color = colors.textSecondary,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier
                    .padding(start = COLUMN_GAP)
                    .widthIn(max = ALARM_COLUMN_MAX_WIDTH),
            )
        }
    }
}

@Composable
private fun EventRowTextColumn(
    event: RecordedEvent,
    eventColor: Color,
    modifier: Modifier = Modifier,
) {
    val detailText = event.detail
        .takeIf { it.isNotBlank() }
        ?.let(::eventDetailLabel)
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(ROW_LINE_SPACING),
    ) {
        Text(
            text = eventTypeLabel(event.type),
            color = eventColor,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (detailText != null) {
            Text(
                text = detailText,
                color = OneWakeTheme.colors.textSecondary,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

internal enum class EventTone { NORMAL, WARNING, TRIAL }

internal fun eventTone(type: String): EventTone = when {
    type.startsWith("TRIAL_") -> EventTone.TRIAL
    type in EVENT_WARNING_TYPES -> EventTone.WARNING
    else -> EventTone.NORMAL
}

private fun eventToneColor(tone: EventTone, colors: OneWakeColors): Color = when (tone) {
    EventTone.NORMAL -> colors.textPrimary
    EventTone.WARNING -> colors.warning
    EventTone.TRIAL -> colors.textSecondary
}

fun eventDetailLabel(detail: String): String {
    if (detail.isBlank()) {
        return detail
    }
    return VOLUME_DETAIL_PATTERN.replace(detail) { match ->
        "音量调到 ${match.groupValues[1]}%"
    }
}

fun formatEventTime(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String = Instant.ofEpochMilli(millis).atZone(zoneId).format(EVENT_TIME_FORMATTER)

fun alarmDisplayName(alarmId: String, alarms: List<Alarm>): String {
    val alarm = alarms.firstOrNull { it.id == alarmId } ?: return alarmId.take(SHORT_ALARM_ID_LENGTH)
    val time = formatAlarmTime(alarm.hour, alarm.minute)
    return if (alarm.label.isBlank()) time else "$time · ${alarm.label}"
}

fun eventTypeLabel(type: String): String = EVENT_TYPE_LABELS[type]
    ?: if (type.startsWith("TRIAL_")) TRIAL_FALLBACK_LABEL else type

internal fun mergeSameSecondEvents(events: List<RecordedEvent>): List<RecordedEvent> {
    val seen = HashSet<EventDisplayKey>()
    return events.filter { event ->
        seen.add(
            EventDisplayKey(
                second = event.timestampMillis / MILLIS_PER_SECOND,
                typeLabel = eventTypeLabel(event.type),
                alarmId = event.alarmId,
                detail = eventDetailLabel(event.detail),
            ),
        )
    }
}

private data class EventDisplayKey(
    val second: Long,
    val typeLabel: String,
    val alarmId: String?,
    val detail: String,
)

private val EVENT_TIME_FORMATTER = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss")
private val VOLUME_DETAIL_PATTERN = Regex("\\bto=(\\d+)\\b")
private const val MILLIS_PER_SECOND = 1000L

private const val SHORT_ALARM_ID_LENGTH = 8
private const val TRIAL_FALLBACK_LABEL = "试跑事件"
internal const val EVENT_DIVIDER_TAG = "event_log_divider"
private val LIST_HORIZONTAL_PADDING = 16.dp
private val TIME_COLUMN_WIDTH = 88.dp
private val COLUMN_GAP = 8.dp
private val ALARM_COLUMN_MAX_WIDTH = 112.dp
private val ROW_VERTICAL_PADDING = 8.dp
private val ROW_LINE_SPACING = 2.dp

private val EVENT_WARNING_TYPES = setOf(
    "ROUTE_OUTPUT_STOPPED",
    "DEADLINE_ESCALATED",
    "DEADLINE_IGNORED",
    "DISCONNECT_ALERT",
    "DISCONNECT_DETECTED",
    "HEADPHONE_ROUTE_UNAVAILABLE",
    "SPEAKER_ROUTE_UNAVAILABLE",
    "SPEAKER_ROUTE_REJECTED",
    "AUDIO_ERROR",
    "HEADPHONE_ROUTE_REJECTED",
    "HEADPHONE_ROUTE_MISMATCH",
    "STORAGE_ERROR",
    "STORAGE_RESET",
    "LIGHT_WAKE_SKIPPED",
    "SESSION_EXPIRED",
)

private val EVENT_TYPE_LABELS = mapOf(
    "ARMED" to "闹钟已设定",
    "DISARMED" to "已关闭",
    "ROUTE_CHANGED" to "路由变化",
    "STARTED" to "开始响铃",
    "ROUTE_OUTPUT_STOPPED" to "耳机断开转震动",
    "HEADPHONE_RESUMED" to "切回耳机",
    "DEADLINE_ESCALATED" to "外放兜底",
    "DEADLINE_IGNORED" to "忽略兜底",
    "DISCONNECT_ALERT" to "断连提醒",
    "DISCONNECT_DETECTED" to "检测到耳机断开",
    "CONFIRMED" to "已确认",
    "SNOOZED" to "贪睡",
    "SESSION_EXPIRED" to "会话已过期",
    "LIGHT_WAKE_STARTED" to "光唤醒开始",
    "LIGHT_WAKE_ENDED" to "光唤醒结束",
    "LIGHT_WAKE_SKIPPED" to "跳过光唤醒",
    "ALARM_SAVED" to "保存闹钟",
    "ALARM_ENABLED" to "启用闹钟",
    "ALARM_DISABLED" to "停用闹钟",
    "ALARM_DELETED" to "删除闹钟",
    "VOLUME_RAISED" to "自动调高音量",
    "HEADPHONE_ROUTE_UNAVAILABLE" to "耳机路由不可用",
    "SPEAKER_ROUTE_UNAVAILABLE" to "扬声器路由不可用",
    "SPEAKER_ROUTE_REJECTED" to "外放失败",
    "AUDIO_ERROR" to "音频错误",
    "HEADPHONE_ROUTE_REJECTED" to "耳机路由被拒绝",
    "HEADPHONE_ROUTE_MISMATCH" to "耳机路由不匹配",
    "VOLUME_RESTORED" to "恢复试跑前音量",
    "STORAGE_ERROR" to "存储错误",
    "STORAGE_RESET" to "重置闹钟数据",
    "BOOT_RESCHEDULED" to "重新登记闹钟",
    "TRIAL_ARMED" to "试跑开始",
    "TRIAL_DISARMED" to "试跑关闭",
    "TRIAL_ROUTE_CHANGED" to "试跑路由变化",
    "TRIAL_STARTED" to "试跑开始",
    "TRIAL_ROUTE_OUTPUT_STOPPED" to "试跑耳机断开转震动",
    "TRIAL_HEADPHONE_RESUMED" to "试跑切回耳机",
    "TRIAL_DEADLINE_ESCALATED" to "试跑外放兜底",
    "TRIAL_DEADLINE_IGNORED" to "试跑忽略兜底",
    "TRIAL_DISCONNECT_ALERT" to "试跑断连提醒",
    "TRIAL_CONFIRMED" to "试跑确认",
    "TRIAL_FINISHED" to "试跑结束",
    "TRIAL_STOPPED" to "试跑停止",
)
