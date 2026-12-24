// [INPUT]: 依赖 Compose Material3/Foundation、androidx.activity.compose.BackHandler、R.string、core 包 RecordedEvent/Alarm 与 java.time
// [OUTPUT]: 提供 EventLogScreen 事件记录页（最近 200 条按时间倒序、按闹钟筛选、带确认的「清空记录」）、alarmDisplayName、formatEventTime 与 eventTypeLabel（含试跑与贪睡事件本地化）
// [POS]: ui 包的诊断查看页。MainActivity 读取 EventLog 并倒序传入，同时传入当前闹钟用于筛选与把 alarmId 显示为时间 + 备注；清空由外部回调执行。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.liyifan.onewake.R
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.storage.RecordedEvent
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
) {
    BackHandler(onBack = onBack)
    var selectedAlarmId by rememberSaveable { mutableStateOf<String?>(null) }
    var showClearDialog by rememberSaveable { mutableStateOf(false) }
    val visibleEvents = if (selectedAlarmId == null) events else events.filter { it.alarmId == selectedAlarmId }
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding(),
    ) {
        EventLogHeader(
            onBack = onBack,
            canClear = onClear != null && events.isNotEmpty() && errorMessage == null,
            onRequestClear = { showClearDialog = true },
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
            else -> EventLogList(events = visibleEvents, alarms = alarms)
        }
    }
    if (showClearDialog && onClear != null) {
        ClearEventsDialog(
            onDismiss = { showClearDialog = false },
            onConfirm = {
                showClearDialog = false
                onClear()
            },
        )
    }
}

@Composable
private fun EventLogHeader(onBack: () -> Unit, canClear: Boolean, onRequestClear: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onBack) {
            Text(text = stringResource(R.string.events_back))
        }
        Text(
            text = stringResource(R.string.events_title),
            color = MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        if (canClear) {
            TextButton(onClick = onRequestClear) {
                Text(text = stringResource(R.string.events_clear))
            }
        }
    }
}

@Composable
private fun AlarmFilterRow(
    alarms: List<Alarm>,
    selectedAlarmId: String?,
    onSelect: (String?) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(
            selected = selectedAlarmId == null,
            onClick = { onSelect(null) },
            label = { Text(text = stringResource(R.string.events_filter_all)) },
        )
        alarms.forEach { alarm ->
            FilterChip(
                selected = selectedAlarmId == alarm.id,
                onClick = { onSelect(alarm.id) },
                label = { Text(text = alarmDisplayName(alarm.id, alarms)) },
            )
        }
    }
}

@Composable
private fun ClearEventsDialog(onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.events_clear_confirm_title)) },
        text = { Text(text = stringResource(R.string.events_clear_confirm_text)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(text = stringResource(R.string.events_clear_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.events_cancel))
            }
        },
    )
}

@Composable
private fun EventLogMessage(text: String, color: androidx.compose.ui.graphics.Color) {
    Text(
        text = text,
        color = color,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.padding(24.dp),
    )
}

@Composable
private fun EventLogList(events: List<RecordedEvent>, alarms: List<Alarm>) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(events) { _, event ->
            EventLogRow(event = event, alarms = alarms)
        }
    }
}

@Composable
private fun EventLogRow(event: RecordedEvent, alarms: List<Alarm>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = eventTypeLabel(event.type),
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = formatEventTime(event.timestampMillis),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            val meta = buildList {
                event.alarmId?.takeIf { it.isNotBlank() }?.let { add("闹钟 ${alarmDisplayName(it, alarms)}") }
                event.detail.takeIf { it.isNotBlank() }?.let { add(it) }
            }.joinToString(" · ")
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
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

private val EVENT_TIME_FORMATTER = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss")

private const val SHORT_ALARM_ID_LENGTH = 8
private const val TRIAL_FALLBACK_LABEL = "试跑事件"

private val EVENT_TYPE_LABELS = mapOf(
    "ARMED" to "已布防",
    "DISARMED" to "已关闭",
    "ROUTE_CHANGED" to "路由变化",
    "STARTED" to "开始响铃",
    "ROUTE_OUTPUT_STOPPED" to "耳机断开转震动",
    "HEADPHONE_RESUMED" to "切回耳机",
    "DEADLINE_ESCALATED" to "兜底扬声器",
    "DEADLINE_IGNORED" to "忽略兜底",
    "DISCONNECT_ALERT" to "断连提醒",
    "DISCONNECT_DETECTED" to "检测到耳机断开",
    "CONFIRMED" to "已确认",
    "SNOOZED" to "贪睡",
    "ALARM_SAVED" to "保存闹钟",
    "ALARM_ENABLED" to "启用闹钟",
    "ALARM_DISABLED" to "停用闹钟",
    "ALARM_DELETED" to "删除闹钟",
    "VOLUME_RAISED" to "自动调高音量",
    "HEADPHONE_ROUTE_UNAVAILABLE" to "耳机路由不可用",
    "SPEAKER_ROUTE_UNAVAILABLE" to "扬声器路由不可用",
    "SPEAKER_ROUTE_REJECTED" to "扬声器路由被拒绝",
    "AUDIO_ERROR" to "音频错误",
    "HEADPHONE_ROUTE_REJECTED" to "耳机路由被拒绝",
    "HEADPHONE_ROUTE_MISMATCH" to "耳机路由不匹配",
    "VOLUME_RESTORED" to "恢复试跑前音量",
    "STORAGE_ERROR" to "存储错误",
    "STORAGE_RESET" to "重置闹钟数据",
    "BOOT_RESCHEDULED" to "重新登记闹钟",
    "TRIAL_ARMED" to "试跑布防",
    "TRIAL_DISARMED" to "试跑关闭",
    "TRIAL_ROUTE_CHANGED" to "试跑路由变化",
    "TRIAL_STARTED" to "试跑开始",
    "TRIAL_ROUTE_OUTPUT_STOPPED" to "试跑耳机断开转震动",
    "TRIAL_HEADPHONE_RESUMED" to "试跑切回耳机",
    "TRIAL_DEADLINE_ESCALATED" to "试跑兜底扬声器",
    "TRIAL_DEADLINE_IGNORED" to "试跑忽略兜底",
    "TRIAL_DISCONNECT_ALERT" to "试跑断连提醒",
    "TRIAL_CONFIRMED" to "试跑确认",
    "TRIAL_FINISHED" to "试跑结束",
    "TRIAL_STOPPED" to "试跑停止",
)
