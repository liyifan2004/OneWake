// [INPUT]: 依赖 Compose Material3/Foundation、R.string、core 包 Alarm/Mode、AlarmFormatting 与 java.time.DayOfWeek
// [OUTPUT]: 提供 AlarmListScreen 纯展示组件：闹钟列表、规则一句话、开关、精确闹钟降级提示与右下新建按钮
// [POS]: ui 包的首页列表。MainActivity 提供数据与回调；无状态、无存储依赖。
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
    exactAlarmDegraded: Boolean,
    actions: AlarmListActions,
    modifier: Modifier = Modifier,
    storageError: String? = null,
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
            HomeHeader(onOpenPermissions = actions.onOpenPermissions)
            if (exactAlarmDegraded) {
                DegradedExactAlarmBanner(onOpenPermissions = actions.onOpenPermissions)
            }
            if (storageError != null) {
                Text(
                    text = storageError,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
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
private fun HomeHeader(onOpenPermissions: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = stringResource(R.string.home_title),
            color = MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
        )
        TextButton(onClick = onOpenPermissions) {
            Text(text = stringResource(R.string.home_permissions_entry))
        }
    }
}

@Composable
private fun DegradedExactAlarmBanner(onOpenPermissions: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.home_exact_alarm_degraded),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onOpenPermissions) {
                Text(text = stringResource(R.string.home_exact_alarm_degraded_action))
            }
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
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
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
