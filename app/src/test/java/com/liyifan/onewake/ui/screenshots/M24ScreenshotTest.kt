// [INPUT]: 依赖 Compose UI Test（createComposeRule、onRoot、onNodeWithTag、performSemanticsAction）、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Roborazzi（captureRoboImage）、OneWakeTheme、AlarmEditScreen、AlarmListScreen、SettingsScreen、PermissionGuideScreen、EventLogScreen、BottomOverlayHost、UpdateBanner、LightWakeStatusBar、BedtimeStatusUi/NotificationBlocked/LightWakeActiveUi、AlarmListActions、EDIT_SCROLL_TAG、core 包 RecordedEvent 与 update 包 UpdateSnapshot/UpdateStatus
// [OUTPUT]: 导出 M24ScreenshotTest：记录更新横幅（AVAILABLE 主按钮下载/次按钮稍后/文字按钮忽略此版本）在编辑页与设置页底部队列、编辑页滚动到底末尾内边距、光唤醒页内状态条在设置页/编辑页/权限页/事件记录页、关键渠道关闭首页告警、权限页「系统通知已关闭」共 9 张合成截图（m24_*.png）
// [POS]: ui/screenshots 的 M24 证据截图测试。仅在 recordRoborazzi/verifyRoborazzi 任务下执行；图片输出到 app/src/test/screenshots。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui.screenshots

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.liyifan.onewake.R
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.core.storage.RecordedEvent
import com.liyifan.onewake.ui.AlarmEditScreen
import com.liyifan.onewake.ui.AlarmListActions
import com.liyifan.onewake.ui.AlarmListScreen
import com.liyifan.onewake.ui.BedtimeStatusUi
import com.liyifan.onewake.ui.BottomOverlayHost
import com.liyifan.onewake.ui.EDIT_SCROLL_TAG
import com.liyifan.onewake.ui.EventLogScreen
import com.liyifan.onewake.ui.LightWakeActiveUi
import com.liyifan.onewake.ui.LightWakeStatusBar
import com.liyifan.onewake.ui.NotificationBlocked
import com.liyifan.onewake.ui.PermissionGuideItem
import com.liyifan.onewake.ui.PermissionGuideScreen
import com.liyifan.onewake.ui.SettingsScreen
import com.liyifan.onewake.ui.UpdateBanner
import com.liyifan.onewake.ui.theme.OneWakeTheme
import com.liyifan.onewake.update.UpdateSnapshot
import com.liyifan.onewake.update.UpdateStatus
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private val m24Alarm = Alarm(
    id = "m24-a1",
    hour = 7,
    minute = 30,
    days = emptySet(),
    enabled = true,
    label = "该起床了",
    mode = Mode.FALLBACK,
    lightWakeEnabled = true,
    lightWakeLeadMinutes = 5,
)

private val m24Actions = AlarmListActions(
    onToggleEnabled = { _, _ -> },
    onAdd = {},
    onEdit = {},
    onOpenPermissions = {},
    onStartTrial = {},
)

private val m24AvailableSnapshot = UpdateSnapshot(
    status = UpdateStatus.AVAILABLE,
    availableVersion = "0.6.0",
    availableTag = "v0.6.0",
)

@Composable
private fun m24PermissionItems(): List<PermissionGuideItem> {
    val actionLabel = stringResource(R.string.permission_open_settings)
    return listOf(
        PermissionGuideItem(
            title = stringResource(R.string.permission_exact_title),
            description = stringResource(R.string.permission_exact_desc),
            granted = true,
            actionLabel = actionLabel,
            required = true,
        ),
        PermissionGuideItem(
            title = stringResource(R.string.permission_notification_title),
            description = stringResource(R.string.permission_notification_desc),
            granted = true,
            actionLabel = actionLabel,
            required = true,
        ),
        PermissionGuideItem(
            title = stringResource(R.string.permission_fullscreen_title),
            description = stringResource(R.string.permission_fullscreen_desc),
            granted = true,
            actionLabel = actionLabel,
            required = true,
        ),
        PermissionGuideItem(
            title = stringResource(R.string.permission_battery_title),
            description = stringResource(R.string.permission_battery_desc),
            granted = true,
            actionLabel = actionLabel,
            required = true,
        ),
        PermissionGuideItem(
            title = stringResource(R.string.permission_bluetooth_title),
            description = stringResource(R.string.permission_bluetooth_desc),
            granted = false,
            actionLabel = actionLabel,
            required = false,
        ),
    )
}

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
class M24ScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun m24_update_banner_available_edit() {
        composeRule.setContent {
            OneWakeTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                ) {
                    AlarmEditScreen(
                        initialAlarm = m24Alarm,
                        onBack = {},
                        onSave = {},
                        onDelete = {},
                    )
                    BottomOverlayHost(modifier = Modifier.align(Alignment.BottomCenter)) {
                        UpdateBanner(
                            snapshot = m24AvailableSnapshot,
                            showNotificationGuide = false,
                            canInstall = false,
                            onSnooze = {},
                            onIgnore = {},
                        )
                    }
                }
            }
        }
        composeRule.onRoot().captureRoboImage("m24_update_banner_available_edit.png")
    }

    @Test
    fun m24_update_banner_available_settings() {
        composeRule.setContent {
            OneWakeTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                ) {
                    SettingsScreen(
                        snapshot = m24AvailableSnapshot,
                        currentVersion = "0.5.2",
                        checking = false,
                        canInstall = false,
                        missingPermissionCount = 0,
                        onBack = {},
                    )
                    BottomOverlayHost(modifier = Modifier.align(Alignment.BottomCenter)) {
                        UpdateBanner(
                            snapshot = m24AvailableSnapshot,
                            showNotificationGuide = false,
                            canInstall = false,
                            onSnooze = {},
                            onIgnore = {},
                        )
                    }
                }
            }
        }
        composeRule.onRoot().captureRoboImage("m24_update_banner_available_settings.png")
    }

    @Test
    fun m24_light_wake_bar_settings() {
        composeRule.setContent {
            OneWakeTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                ) {
                    SettingsScreen(
                        snapshot = UpdateSnapshot(status = UpdateStatus.IDLE),
                        currentVersion = "0.5.2",
                        checking = false,
                        canInstall = false,
                        missingPermissionCount = 0,
                        onBack = {},
                    )
                    BottomOverlayHost(modifier = Modifier.align(Alignment.BottomCenter)) {
                        LightWakeStatusBar(
                            active = LightWakeActiveUi(remainingMillis = 240_000L, progress = 0.4f),
                            onStopLightWake = {},
                        )
                    }
                }
            }
        }
        composeRule.onRoot().captureRoboImage("m24_light_wake_bar_settings.png")
    }

    @Test
    fun m24_light_wake_bar_edit() {
        composeRule.setContent {
            OneWakeTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                ) {
                    AlarmEditScreen(
                        initialAlarm = m24Alarm,
                        onBack = {},
                        onSave = {},
                        onDelete = {},
                    )
                    BottomOverlayHost(modifier = Modifier.align(Alignment.BottomCenter)) {
                        LightWakeStatusBar(
                            active = LightWakeActiveUi(remainingMillis = 240_000L, progress = 0.4f),
                            onStopLightWake = {},
                        )
                    }
                }
            }
        }
        composeRule.onRoot().captureRoboImage("m24_light_wake_bar_edit.png")
    }

    @Test
    fun m24_update_banner_edit_scrolled_bottom() {
        composeRule.setContent {
            OneWakeTheme {
                val density = LocalDensity.current
                var bannerInset by remember { mutableStateOf(0.dp) }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                ) {
                    AlarmEditScreen(
                        initialAlarm = m24Alarm,
                        onBack = {},
                        onSave = {},
                        onDelete = {},
                        bottomContentInset = bannerInset,
                    )
                    BottomOverlayHost(modifier = Modifier.align(Alignment.BottomCenter)) {
                        UpdateBanner(
                            snapshot = m24AvailableSnapshot,
                            showNotificationGuide = false,
                            canInstall = false,
                            modifier = Modifier.onSizeChanged { bannerInset = with(density) { it.height.toDp() } },
                            onSnooze = {},
                            onIgnore = {},
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(EDIT_SCROLL_TAG).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 100_000f) }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("m24_update_banner_edit_scrolled_bottom.png")
    }

    @Test
    fun m24_light_wake_bar_permissions() {
        composeRule.setContent {
            OneWakeTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                ) {
                    PermissionGuideScreen(
                        items = m24PermissionItems(),
                        onBack = {},
                        onAction = {},
                    )
                    BottomOverlayHost(modifier = Modifier.align(Alignment.BottomCenter)) {
                        LightWakeStatusBar(
                            active = LightWakeActiveUi(remainingMillis = 240_000L, progress = 0.4f),
                            onStopLightWake = {},
                        )
                    }
                }
            }
        }
        composeRule.onRoot().captureRoboImage("m24_light_wake_bar_permissions.png")
    }

    @Test
    fun m24_light_wake_bar_events() {
        composeRule.setContent {
            OneWakeTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                ) {
                    EventLogScreen(
                        events = listOf(
                            RecordedEvent(timestampMillis = 1_767_225_660_000L, type = "LIGHT_WAKE_STARTED"),
                            RecordedEvent(timestampMillis = 1_767_225_600_000L, type = "ALARM_SAVED", alarmId = m24Alarm.id),
                            RecordedEvent(timestampMillis = 1_767_225_540_000L, type = "ALARM_ENABLED", alarmId = m24Alarm.id),
                        ),
                        alarms = listOf(m24Alarm),
                        onBack = {},
                        onClear = {},
                    )
                    BottomOverlayHost(modifier = Modifier.align(Alignment.BottomCenter)) {
                        LightWakeStatusBar(
                            active = LightWakeActiveUi(remainingMillis = 240_000L, progress = 0.4f),
                            onStopLightWake = {},
                        )
                    }
                }
            }
        }
        composeRule.onRoot().captureRoboImage("m24_light_wake_bar_events.png")
    }

    @Test
    fun m24_home_notification_off() {
        composeRule.setContent {
            OneWakeTheme {
                AlarmListScreen(
                    alarms = listOf(m24Alarm),
                    status = BedtimeStatusUi(
                        headphoneConnected = true,
                        nextAlarm = m24Alarm,
                        alarmVolumePercent = 60,
                        exactAlarmDegraded = false,
                        headphoneDeviceName = "AirPods",
                        notificationBlocked = NotificationBlocked.SYSTEM_DISABLED,
                    ),
                    actions = m24Actions,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("m24_home_notification_off.png")
    }

    @Test
    fun m24_permission_notification_off() {
        composeRule.setContent {
            OneWakeTheme {
                val actionLabel = stringResource(R.string.permission_open_settings)
                PermissionGuideScreen(
                    items = listOf(
                        PermissionGuideItem(
                            title = stringResource(R.string.permission_exact_title),
                            description = stringResource(R.string.permission_exact_desc),
                            granted = true,
                            actionLabel = actionLabel,
                            required = true,
                        ),
                        PermissionGuideItem(
                            title = stringResource(R.string.permission_notification_title),
                            description = stringResource(R.string.permission_notification_desc_system_off),
                            granted = false,
                            actionLabel = actionLabel,
                            required = true,
                        ),
                        PermissionGuideItem(
                            title = stringResource(R.string.permission_fullscreen_title),
                            description = stringResource(R.string.permission_fullscreen_desc),
                            granted = true,
                            actionLabel = actionLabel,
                            required = true,
                        ),
                        PermissionGuideItem(
                            title = stringResource(R.string.permission_battery_title),
                            description = stringResource(R.string.permission_battery_desc),
                            granted = true,
                            actionLabel = actionLabel,
                            required = true,
                        ),
                        PermissionGuideItem(
                            title = stringResource(R.string.permission_bluetooth_title),
                            description = stringResource(R.string.permission_bluetooth_desc),
                            granted = true,
                            actionLabel = actionLabel,
                            required = false,
                        ),
                    ),
                    onBack = {},
                    onAction = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("m24_permission_notification_off.png")
    }
}
