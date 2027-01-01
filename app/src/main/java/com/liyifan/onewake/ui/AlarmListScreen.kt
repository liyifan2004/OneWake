// [INPUT]: 依赖 Compose Material3/Foundation、R.string、core 包 Alarm/OutputChannel、AlarmSummaryText、BedtimeStatusCard、ui/components 的 OneWakeCard/OneWakePrimaryButton/OneWakeDangerButton/OneWakeDangerConfirm/OneWakeSwitch/OneWakeTopBar/OneWakeTopBarAction 与 ui/theme 语义色
// [OUTPUT]: 提供 AlarmListScreen 纯展示组件：顶栏只留标题「独醒」与设置图标按钮（响铃中保持可点）；非响铃态状态卡展示光唤醒进行中状态与「回到光唤醒」「停止光唤醒」入口，并透传通知不可用告警的修复入口；响铃态只保留滚动列表首项「正在响铃」卡（状态词颜色随通道分级、通道状态含兜底外放「正在外放」、多闹钟时合并列出附加响铃闹钟与「全部确认」、含贪睡与危险操作）、全部响铃闹钟不再在下方列表重复出现、隐藏睡前状态卡与试跑、隐藏新建按钮、滚动裁切顶部加渐隐；非响铃态无启用闹钟时隐藏状态卡，空列表只留「新建闹钟」主按钮（无 FAB），存储错误由错误卡接管页面（隐藏状态卡、空状态、列表与新建入口，唯一动作是危险「重置数据」+ 二次确认），否则显示状态卡（时间 40sp 琥珀 + 备注）、三行闹钟列表（时间 24sp 文字主色、备注文字主色、第三行重复 · 模式；关闭态整卡 50% 不透明度、底部留白 104dp 清开右下新建按钮）；参数 bottomContentInset 追加到列表末尾内边距（横幅可见时等于横幅高度，响铃列表同时补 88dp）
// [POS]: ui 包的首页。MainActivity 提供数据与回调；无状态、无存储依赖；事件记录与权限入口位于设置页，仅权限降级提示保留直达回调。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.compose.foundation.background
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
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liyifan.onewake.R
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.ui.components.OneWakeCard
import com.liyifan.onewake.ui.components.OneWakeDangerButton
import com.liyifan.onewake.ui.components.OneWakeDangerConfirm
import com.liyifan.onewake.ui.components.OneWakePrimaryButton
import com.liyifan.onewake.ui.components.OneWakeSwitch
import com.liyifan.onewake.ui.components.OneWakeTopBar
import com.liyifan.onewake.ui.components.OneWakeTopBarAction
import com.liyifan.onewake.ui.theme.OneWakeTheme

@Composable
fun AlarmListScreen(
    alarms: List<Alarm>,
    status: BedtimeStatusUi,
    actions: AlarmListActions,
    modifier: Modifier = Modifier,
    storageError: String? = null,
    ringingAlarm: Alarm? = null,
    ringingChannel: OutputChannel = OutputChannel.NONE,
    onConfirmRinging: () -> Unit = {},
    ringingSnoozeRemaining: Int = 0,
    onSnoozeRinging: () -> Unit = {},
    onDisarmRinging: () -> Unit = {},
    bottomContentInset: Dp = 0.dp,
    ringingAdditionalAlarms: List<RingingAlarmSummary> = emptyList(),
    onConfirmAllRinging: (() -> Unit)? = null,
) {
    val ringingHome = ringingAlarm?.let { alarm ->
        RingingHomeUi(
            alarm = alarm,
            channel = ringingChannel,
            snoozeRemaining = ringingSnoozeRemaining,
            onConfirm = onConfirmRinging,
            onSnooze = onSnoozeRinging,
            onDisarm = onDisarmRinging,
            additionalAlarms = ringingAdditionalAlarms,
            onConfirmAll = onConfirmAllRinging,
        )
    }
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            if (ringingHome == null && alarms.isNotEmpty() && storageError == null) {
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
            bottomContentInset = bottomContentInset,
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
    bottomContentInset: Dp = 0.dp,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        HomeHeader(onOpenSettings = actions.onOpenSettings)
        when {
            ringingHome != null -> {
                if (storageError != null) {
                    StorageErrorCard(storageError = storageError, onReset = actions.onResetStorage)
                }
                RingingHomeList(
                    alarms = alarms.filterNot { alarm ->
                        alarm.id == ringingHome.alarm.id ||
                            ringingHome.additionalAlarms.any { summary -> summary.alarm.id == alarm.id }
                    },
                    actions = actions,
                    ringingHome = ringingHome,
                    bottomContentInset = bottomContentInset,
                    modifier = Modifier.weight(1f),
                )
            }
            storageError != null -> {
                StorageErrorCard(storageError = storageError, onReset = actions.onResetStorage)
            }
            else -> {
                if (status.nextAlarm != null || status.lightWakeActive != null) {
                    BedtimeStatusCard(
                        status = status,
                        onOpenPermissions = actions.onOpenPermissions,
                        onStartTrial = actions.onStartTrial,
                        onOpenLightWake = actions.onOpenLightWake,
                        onStopLightWake = actions.onStopLightWake,
                        onOpenNotificationSettings = actions.onOpenNotificationSettings,
                    )
                }
                if (alarms.isEmpty()) {
                    EmptyAlarms(
                        onAdd = actions.onAdd,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    AlarmList(
                        alarms = alarms,
                        actions = actions,
                        bottomContentInset = bottomContentInset,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

private data class RingingHomeUi(
    val alarm: Alarm,
    val channel: OutputChannel,
    val snoozeRemaining: Int,
    val onConfirm: () -> Unit,
    val onSnooze: () -> Unit,
    val onDisarm: () -> Unit,
    val additionalAlarms: List<RingingAlarmSummary> = emptyList(),
    val onConfirmAll: (() -> Unit)? = null,
)

@Composable
private fun RingingHomeList(
    alarms: List<Alarm>,
    actions: AlarmListActions,
    ringingHome: RingingHomeUi,
    bottomContentInset: Dp,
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
                bottom = RINGING_LIST_BOTTOM_CLEARANCE + bottomContentInset +
                    if (bottomContentInset > 0.dp) RINGING_BANNER_CLEARANCE else 0.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "ringing-now") {
                RingingNowCard(
                    alarm = ringingHome.alarm,
                    onConfirm = ringingHome.onConfirm,
                    channel = ringingHome.channel,
                    snoozeMinutes = ringingHome.alarm.snoozeMinutes,
                    snoozeRemaining = ringingHome.snoozeRemaining,
                    canSnooze = ringingHome.snoozeRemaining > 0,
                    onSnooze = ringingHome.onSnooze,
                    onDisarm = ringingHome.onDisarm,
                    additionalAlarms = ringingHome.additionalAlarms,
                    onConfirmAll = ringingHome.onConfirmAll,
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
private fun StorageErrorCard(storageError: String, onReset: () -> Unit) {
    OneWakeCard(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        Text(
            text = storageError,
            color = OneWakeTheme.colors.warning,
            style = MaterialTheme.typography.bodyMedium,
        )
        OneWakeDangerButton(
            text = stringResource(R.string.home_storage_reset_action),
            confirm = OneWakeDangerConfirm(
                title = stringResource(R.string.home_storage_reset_confirm_title),
                text = stringResource(R.string.home_storage_reset_confirm_text),
                confirmLabel = stringResource(R.string.home_storage_reset_confirm_ok),
                dismissLabel = stringResource(R.string.home_storage_reset_confirm_cancel),
            ),
            onConfirmed = onReset,
            modifier = Modifier.align(Alignment.Start),
        )
    }
}

@Composable
private fun HomeHeader(onOpenSettings: () -> Unit) {
    OneWakeTopBar(
        title = stringResource(R.string.home_title),
        action = OneWakeTopBarAction(
            label = stringResource(R.string.home_settings_entry),
            onClick = onOpenSettings,
            iconRes = R.drawable.ic_settings,
        ),
    )
}

@Composable
private fun EmptyAlarms(onAdd: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(24.dp),
        ) {
            Text(
                text = stringResource(R.string.home_empty_title),
                color = MaterialTheme.colorScheme.onBackground,
                style = MaterialTheme.typography.titleLarge,
            )
            OneWakePrimaryButton(
                text = stringResource(R.string.home_add_alarm),
                onClick = onAdd,
            )
        }
    }
}

@Composable
private fun AlarmList(
    alarms: List<Alarm>,
    actions: AlarmListActions,
    bottomContentInset: Dp,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 8.dp,
            bottom = LIST_BOTTOM_CLEARANCE + bottomContentInset,
        ),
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
    OneWakeCard(
        modifier = Modifier.alpha(if (alarm.enabled) ENABLED_ALARM_CARD_ALPHA else DISABLED_ALARM_CARD_ALPHA),
        onClick = { actions.onEdit(alarm) },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = formatAlarmTime(alarm.hour, alarm.minute),
                    color = OneWakeTheme.colors.textPrimary,
                    fontSize = ALARM_CARD_TIME_FONT_SIZE,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = alarm.label.ifBlank { stringResource(R.string.ring_label_default) },
                    color = OneWakeTheme.colors.textPrimary,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = alarmListSummary(alarm),
                    color = OneWakeTheme.colors.textSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val toggleLabel = stringResource(R.string.home_alarm_enabled_desc)
            OneWakeSwitch(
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
private val RINGING_BANNER_CLEARANCE = 88.dp
private val RINGING_TOP_FADE_HEIGHT = 16.dp
private const val ENABLED_ALARM_CARD_ALPHA = 1f
private const val DISABLED_ALARM_CARD_ALPHA = 0.5f
internal val ALARM_CARD_TIME_FONT_SIZE = 24.sp
