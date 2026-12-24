// [INPUT]: 依赖 Compose Material3/Foundation、R.string、core 包 Alarm/Mode、AlarmFormatting、BedtimeStatusCard 与 java.time.DayOfWeek
// [OUTPUT]: 提供 AlarmListScreen 纯展示组件：顶部「正在响铃」卡（有活动响铃会话时）、睡前状态卡、闹钟列表（底部留白 104dp 清开右下新建按钮）、条件句规则、开关、右下新建按钮与存储错误时的「重置数据」入口
// [POS]: ui 包的首页。MainActivity 提供数据与回调；无状态、无存储依赖；列表与「正在响铃」卡共用 Scaffold，底部留白保证滚动到底时最后一张闹钟卡的开关与规则行完全露出。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liyifan.onewake.R
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import java.time.DayOfWeek

@Composable
fun AlarmListScreen(
    alarms: List<Alarm>,
    status: BedtimeStatusUi,
    actions: AlarmListActions,
    modifier: Modifier = Modifier,
    storageError: String? = null,
    ringingAlarm: Alarm? = null,
    onConfirmRinging: () -> Unit = {},
) {
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            val addLabel = stringResource(R.string.home_add_alarm)
            FloatingActionButton(
                onClick = actions.onAdd,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.semantics { contentDescription = addLabel },
            ) {
                Text(text = "+", fontSize = 28.sp, fontWeight = FontWeight.Medium)
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            HomeHeader(
                onOpenEvents = actions.onOpenEvents,
                onOpenPermissions = actions.onOpenPermissions,
            )
            if (ringingAlarm != null) {
                RingingNowCard(alarm = ringingAlarm, onConfirm = onConfirmRinging)
            }
            BedtimeStatusCard(
                status = status,
                onOpenPermissions = actions.onOpenPermissions,
                onStartTrial = actions.onStartTrial,
            )
            if (storageError != null) {
                StorageErrorRow(storageError = storageError, onReset = actions.onResetStorage)
            }
            if (alarms.isEmpty()) {
                EmptyAlarms(modifier = Modifier.weight(1f))
            } else {
                AlarmList(
                    alarms = alarms,
                    actions = actions,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun StorageErrorRow(storageError: String, onReset: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = storageError,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onReset) {
            Text(text = stringResource(R.string.home_storage_reset_action))
        }
    }
}

@Composable
private fun HomeHeader(onOpenEvents: () -> Unit, onOpenPermissions: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.home_title),
            color = MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onOpenEvents) {
            Text(text = stringResource(R.string.home_events_entry))
        }
        TextButton(onClick = onOpenPermissions) {
            Text(text = stringResource(R.string.home_permissions_entry))
        }
    }
}

@Composable
private fun EmptyAlarms(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(24.dp),
        ) {
            Text(
                text = stringResource(R.string.home_empty_title),
                color = MaterialTheme.colorScheme.onBackground,
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = stringResource(R.string.home_empty_subtitle),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun AlarmList(
    alarms: List<Alarm>,
    actions: AlarmListActions,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = LIST_BOTTOM_CLEARANCE),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(items = alarms, key = { it.id }) { alarm ->
            AlarmRow(
                alarm = alarm,
                actions = actions,
            )
        }
    }
}

@Composable
private fun AlarmRow(
    alarm: Alarm,
    actions: AlarmListActions,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { actions.onEdit(alarm) },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = formatAlarmTime(alarm.hour, alarm.minute),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 40.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = alarm.label.ifBlank { stringResource(R.string.ring_label_default) },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    text = "${repeatSummary(alarm)} · ${modeLabel(alarm.mode)}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = ruleSummary(alarm),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            val toggleLabel = stringResource(R.string.home_alarm_enabled_desc)
            Switch(
                checked = alarm.enabled,
                onCheckedChange = { checked -> actions.onToggleEnabled(alarm, checked) },
                modifier = Modifier.semantics { contentDescription = toggleLabel },
            )
        }
    }
}

@Composable
private fun modeLabel(mode: Mode): String = stringResource(
    when (mode) {
        Mode.STRICT_SILENT -> R.string.mode_strict_silent
        Mode.FALLBACK -> R.string.mode_fallback
        Mode.CUSTOM -> R.string.mode_custom
    },
)

@Composable
private fun ruleSummary(alarm: Alarm): String = when {
    alarm.mode == Mode.STRICT_SILENT -> stringResource(R.string.home_alarm_rule_strict)
    alarm.effectiveDeadlineMinutes() <= 0 -> stringResource(R.string.home_alarm_rule_no_fallback)
    else -> stringResource(R.string.home_alarm_rule_fallback, formatDeadlineTime(alarm))
}

@Composable
private fun repeatSummary(alarm: Alarm): String {
    val weekdays = setOf(
        DayOfWeek.MONDAY,
        DayOfWeek.TUESDAY,
        DayOfWeek.WEDNESDAY,
        DayOfWeek.THURSDAY,
        DayOfWeek.FRIDAY,
    )
    return when {
        alarm.days.isEmpty() -> stringResource(R.string.repeat_once)
        alarm.days.size == ALL_DAYS_COUNT -> stringResource(R.string.repeat_everyday)
        alarm.days == weekdays -> stringResource(R.string.repeat_weekdays)
        else -> {
            val labels = orderedWeekdays(alarm.days).map { day -> weekdayShortLabel(day) }
            labels.joinToString("、")
        }
    }
}

@Composable
private fun weekdayShortLabel(day: DayOfWeek): String = stringResource(
    when (day) {
        DayOfWeek.MONDAY -> R.string.weekday_short_mon
        DayOfWeek.TUESDAY -> R.string.weekday_short_tue
        DayOfWeek.WEDNESDAY -> R.string.weekday_short_wed
        DayOfWeek.THURSDAY -> R.string.weekday_short_thu
        DayOfWeek.FRIDAY -> R.string.weekday_short_fri
        DayOfWeek.SATURDAY -> R.string.weekday_short_sat
        DayOfWeek.SUNDAY -> R.string.weekday_short_sun
    },
)

private const val ALL_DAYS_COUNT = 7

// 底部留白 = FAB 高度 56dp + Scaffold 下边距 16dp + 额外间距 32dp，滚动到底时最后一张卡片完全高于 FAB。
private val LIST_BOTTOM_CLEARANCE = 104.dp
