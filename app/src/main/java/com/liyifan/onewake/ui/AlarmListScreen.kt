// [INPUT]: 依赖 Compose Material3/Foundation、R.string、core 包 Alarm、AlarmSummaryText、BedtimeStatusCard、ui/theme 的 OneWakeTheme 语义色与 java.time.DayOfWeek
// [OUTPUT]: 提供 AlarmListScreen 纯展示组件：顶部标题与记录/权限/设置入口；响铃态只保留滚动列表首项「正在响铃」卡（含贪睡与危险操作）、隐藏睡前状态卡与试跑、隐藏新建按钮、滚动裁切顶部加渐隐；非响铃态显示睡前状态卡、三行闹钟列表（底部留白 104dp 清开右下新建按钮）、开关、新建按钮与存储错误时的「重置数据」入口
// [POS]: ui 包的首页。MainActivity 提供数据与回调；无状态、无存储依赖；响铃时列表正常滚动且「正在响铃」卡不再钉住，底部留白保证非响铃列表滚动到底时最后一张闹钟卡的开关与摘要行完全露出。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liyifan.onewake.R
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.ui.theme.OneWakeTheme

@Composable
fun AlarmListScreen(
    alarms: List<Alarm>,
    status: BedtimeStatusUi,
    actions: AlarmListActions,
    modifier: Modifier = Modifier,
    storageError: String? = null,
    ringingAlarm: Alarm? = null,
    onConfirmRinging: () -> Unit = {},
    ringingSnoozeRemaining: Int = 0,
    onSnoozeRinging: () -> Unit = {},
    onDisarmRinging: () -> Unit = {},
) {
    val ringingHome = ringingAlarm?.let { alarm ->
        RingingHomeUi(
            alarm = alarm,
            snoozeRemaining = ringingSnoozeRemaining,
            onConfirm = onConfirmRinging,
            onSnooze = onSnoozeRinging,
            onDisarm = onDisarmRinging,
        )
    }
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            if (ringingHome == null) {
                val addLabel = stringResource(R.string.home_add_alarm)
                FloatingActionButton(
                    onClick = actions.onAdd,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.semantics { contentDescription = addLabel },
                ) {
                    Text(text = "+", fontSize = 28.sp, fontWeight = FontWeight.Medium)
                }
            }
        },
    ) { innerPadding ->
        HomeContent(
            alarms = alarms,
            status = status,
            actions = actions,
            storageError = storageError,
            ringingHome = ringingHome,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        )
    }
}

@Composable
private fun HomeContent(
    alarms: List<Alarm>,
    status: BedtimeStatusUi,
    actions: AlarmListActions,
    storageError: String?,
    ringingHome: RingingHomeUi?,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        HomeHeader(
            onOpenEvents = actions.onOpenEvents,
            onOpenPermissions = actions.onOpenPermissions,
            onOpenSettings = actions.onOpenSettings,
        )
        if (ringingHome != null) {
            if (storageError != null) {
                StorageErrorRow(storageError = storageError, onReset = actions.onResetStorage)
            }
            RingingHomeList(
                alarms = alarms,
                actions = actions,
                ringingHome = ringingHome,
                modifier = Modifier.weight(1f),
            )
        } else {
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

private data class RingingHomeUi(
    val alarm: Alarm,
    val snoozeRemaining: Int,
    val onConfirm: () -> Unit,
    val onSnooze: () -> Unit,
    val onDisarm: () -> Unit,
)

@Composable
private fun RingingHomeList(
    alarms: List<Alarm>,
    actions: AlarmListActions,
    ringingHome: RingingHomeUi,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val showTopFade by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0
        }
    }
    val background = MaterialTheme.colorScheme.background
    Box(modifier = modifier.fillMaxWidth()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = RINGING_LIST_BOTTOM_CLEARANCE,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "ringing-now") {
                RingingNowCard(
                    alarm = ringingHome.alarm,
                    onConfirm = ringingHome.onConfirm,
                    snoozeMinutes = ringingHome.alarm.snoozeMinutes,
                    snoozeRemaining = ringingHome.snoozeRemaining,
                    canSnooze = ringingHome.snoozeRemaining > 0,
                    onSnooze = ringingHome.onSnooze,
                    onDisarm = ringingHome.onDisarm,
                )
            }
            items(items = alarms, key = { it.id }) { alarm ->
                AlarmRow(
                    alarm = alarm,
                    actions = actions,
                )
            }
        }
        if (showTopFade) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(RINGING_TOP_FADE_HEIGHT)
                    .background(Brush.verticalGradient(listOf(background, Color.Transparent))),
            )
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
private fun HomeHeader(onOpenEvents: () -> Unit, onOpenPermissions: () -> Unit, onOpenSettings: () -> Unit) {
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
        TextButton(onClick = onOpenSettings) {
            Text(text = stringResource(R.string.home_settings_entry))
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
                    text = alarmListSummary(alarm),
                    color = OneWakeTheme.colors.textSecondary,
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

// 底部留白 = FAB 高度 56dp + Scaffold 下边距 16dp + 额外间距 32dp，滚动到底时最后一张卡片完全高于 FAB。
private val LIST_BOTTOM_CLEARANCE = 104.dp
private val RINGING_LIST_BOTTOM_CLEARANCE = 24.dp
private val RINGING_TOP_FADE_HEIGHT = 16.dp
