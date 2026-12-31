// [INPUT]: 依赖 Compose UI Test（createComposeRule、onRoot）、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Roborazzi（captureRoboImage）、OneWakeTheme、LightWakeScreen、AlarmListScreen、BedtimeStatusUi/LightWakeActiveUi、AlarmListActions、SettingsScreen 与 update 包 UpdateSnapshot/UpdateStatus
// [OUTPUT]: 导出 M23ScreenshotTest：记录光唤醒页（浅色）、光唤醒进行中的首页状态卡、光唤醒进行中的设置页与锁屏光唤醒页共 4 张合成截图（m23_*.png）
// [POS]: ui/screenshots 的 M23 证据截图测试。仅在 recordRoborazzi/verifyRoborazzi 任务下执行；图片输出到 app/src/test/screenshots。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui.screenshots

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.ui.AlarmListActions
import com.liyifan.onewake.ui.AlarmListScreen
import com.liyifan.onewake.ui.BedtimeStatusUi
import com.liyifan.onewake.ui.LightWakeActiveUi
import com.liyifan.onewake.ui.LightWakeScreen
import com.liyifan.onewake.ui.SettingsScreen
import com.liyifan.onewake.ui.theme.OneWakeTheme
import com.liyifan.onewake.update.UpdateSnapshot
import com.liyifan.onewake.update.UpdateStatus
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private val m23Alarm = Alarm(
    id = "m23-a1",
    hour = 7,
    minute = 30,
    days = emptySet(),
    enabled = true,
    label = "该起床了",
    mode = Mode.FALLBACK,
    lightWakeEnabled = true,
    lightWakeLeadMinutes = 5,
)

private val m23Actions = AlarmListActions(
    onToggleEnabled = { _, _ -> },
    onAdd = {},
    onEdit = {},
    onOpenPermissions = {},
    onStartTrial = {},
)

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
class M23ScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun m23_light_wake_light() {
        composeRule.setContent {
            OneWakeTheme {
                LightWakeScreen(
                    progress = 0.45f,
                    alarm = m23Alarm,
                    remainingMillis = 330_000L,
                    onStopLight = {},
                    onBackToAlarm = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("m23_light_wake_light.png")
    }

    @Test
    fun m23_home_light_wake_active() {
        composeRule.setContent {
            OneWakeTheme {
                AlarmListScreen(
                    alarms = listOf(m23Alarm),
                    status = BedtimeStatusUi(
                        headphoneConnected = true,
                        nextAlarm = m23Alarm,
                        alarmVolumePercent = 60,
                        exactAlarmDegraded = false,
                        headphoneDeviceName = "AirPods",
                        lightWakeActive = LightWakeActiveUi(remainingMillis = 240_000L, progress = 0.4f),
                    ),
                    actions = m23Actions,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("m23_home_light_wake_active.png")
    }

    @Test
    fun m23_settings_light_wake_active() {
        composeRule.setContent {
            OneWakeTheme {
                SettingsScreen(
                    snapshot = UpdateSnapshot(status = UpdateStatus.IDLE),
                    currentVersion = "0.5.1",
                    checking = false,
                    canInstall = false,
                    missingPermissionCount = 0,
                    onBack = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("m23_settings_light_wake_active.png")
    }

    @Test
    fun m23_light_wake_lockscreen() {
        composeRule.setContent {
            OneWakeTheme {
                LightWakeScreen(
                    progress = 0.45f,
                    alarm = m23Alarm,
                    remainingMillis = 330_000L,
                    onStopLight = {},
                    onBackToAlarm = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("m23_light_wake_lockscreen.png")
    }
}
