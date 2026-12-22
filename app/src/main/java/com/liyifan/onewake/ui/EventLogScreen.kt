// [INPUT]: 依赖 Compose Material3/Foundation、androidx.activity.compose.BackHandler、R.string、core 包 RecordedEvent 与 java.time
// [OUTPUT]: 提供 EventLogScreen 事件记录页（最近 200 条，按时间倒序）与 formatEventTime/eventTypeLabel
// [POS]: ui 包的诊断查看页。MainActivity 读取 EventLog 并倒序传入；本文件只负责展示。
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.liyifan.onewake.R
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
) {
    BackHandler(onBack = onBack)
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding(),
    ) {
        EventLogHeader(onBack = onBack)
        when {
            errorMessage != null -> EventLogMessage(text = errorMessage, color = MaterialTheme.colorScheme.error)
            events.isEmpty() -> EventLogMessage(
                text = stringResource(R.string.events_empty),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            else -> EventLogList(events = events)
        }
    }
}

@Composable
private fun EventLogHeader(onBack: () -> Unit) {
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
        )
    }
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
private fun EventLogList(events: List<RecordedEvent>) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(events) { _, event ->
            EventLogRow(event = event)
        }
    }
}

@Composable
private fun EventLogRow(event: RecordedEvent) {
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
                event.alarmId?.takeIf { it.isNotBlank() }?.let { add("闹钟 $it") }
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

fun eventTypeLabel(type: String): String = EVENT_TYPE_LABELS[type] ?: type.removePrefix("TRIAL_")

private val EVENT_TIME_FORMATTER = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss")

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
    "ALARM_SAVED" to "保存闹钟",
    "ALARM_ENABLED" to "启用闹钟",
    "ALARM_DISABLED" to "停用闹钟",
    "ALARM_DELETED" to "删除闹钟",
    "VOLUME_RAISED" to "自动调高音量",
    "HEADPHONE_ROUTE_UNAVAILABLE" to "耳机路由不可用",
    "SPEAKER_ROUTE_UNAVAILABLE" to "扬声器路由不可用",
    "SPEAKER_ROUTE_REJECTED" to "扬声器路由被拒绝",
    "AUDIO_ERROR" to "音频错误",
    "STORAGE_ERROR" to "存储错误",
    "BOOT_RESCHEDULED" to "重新登记闹钟",
    "TRIAL_STARTED" to "试跑开始",
    "TRIAL_FINISHED" to "试跑结束",
)
