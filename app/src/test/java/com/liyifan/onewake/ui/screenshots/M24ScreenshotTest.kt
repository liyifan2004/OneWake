// [INPUT]: 依赖 Compose UI Test（createComposeRule、onRoot）、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Roborazzi（captureRoboImage）、OneWakeTheme、AlarmEditScreen、AlarmListScreen、SettingsScreen、PermissionGuideScreen、BottomOverlayHost、UpdateBanner、LightWakeStatusBar、BedtimeStatusUi/NotificationBlocked/LightWakeActiveUi、AlarmListActions 与 update 包 UpdateSnapshot/UpdateStatus
// [OUTPUT]: 导出 M24ScreenshotTest：记录更新横幅（AVAILABLE 含稍后/忽略）在编辑页与设置页底部队列、光唤醒页内状态条在设置页与编辑页、关键渠道关闭首页告警、权限页「系统通知已关闭」共 6 张合成截图（m24_*.png）
// [POS]: ui/screenshots 的 M24 证据截图测试。仅在 recordRoborazzi/verifyRoborazzi 任务下执行；图片输出到 app/src/test/screenshots。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui.screenshots

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.liyifan.onewake.R
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.ui.AlarmEditScreen
import com.liyifan.onewake.ui.AlarmListActions
import com.liyifan.onewake.ui.AlarmListScreen
import com.liyifan.onewake.ui.BedtimeStatusUi
import com.liyifan.onewake.ui.BottomOverlayHost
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
