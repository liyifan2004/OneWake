// [INPUT]: 依赖 Compose UI Test（createComposeRule、onRoot、mainClock）、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Roborazzi（captureRoboImage）、OneWakeTheme、RingingScreen、RingingScreenFade、LightWakeScreen、AlarmEditScreen、SettingsScreen、BottomOverlayHost、RingingStatusBar、core 包 Alarm/Mode/OutputChannel 与 update 包 UpdateSnapshot/UpdateStatus
// [OUTPUT]: 导出 M26ScreenshotTest：记录响铃页三态（耳机/只震动/兜底外放）、响铃中的设置页与编辑页状态条、光唤醒转响铃 100ms 中间帧共 6 张合成截图（m26_*.png）
// [POS]: ui/screenshots 的 M26 证据截图测试。仅在 recordRoborazzi/verifyRoborazzi 任务下执行；图片输出到 app/src/test/screenshots。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui.screenshots

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.liyifan.onewake.RingingScreenFade
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.ui.AlarmEditScreen
import com.liyifan.onewake.ui.BottomOverlayHost
import com.liyifan.onewake.ui.LightWakeScreen
import com.liyifan.onewake.ui.RingingScreen
import com.liyifan.onewake.ui.RingingStatusBar
import com.liyifan.onewake.ui.SettingsScreen
import com.liyifan.onewake.ui.theme.OneWakeTheme
import com.liyifan.onewake.update.UpdateSnapshot
import com.liyifan.onewake.update.UpdateStatus
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.DayOfWeek

private val m26Alarm = Alarm(
    id = "m26-a1",
    hour = 7,
    minute = 30,
    days = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY),
    enabled = true,
    label = "该起床了",
    mode = Mode.FALLBACK,
)

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
class M26ScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun m26_ringing_headphone() {
        composeRule.setContent {
            OneWakeTheme {
                RingingScreen(
                    alarm = m26Alarm,
                    channel = OutputChannel.HEADPHONE,
                    headphoneDeviceName = "AirPods",
                    onConfirmed = {},
                    onDisarm = {},
                    snoozeMinutes = 5,
                    snoozeRemaining = 3,
                    canSnooze = true,
                    onSnooze = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("m26_ringing_headphone.png")
    }

    @Test
    fun m26_ringing_vibrate() {
        composeRule.setContent {
            OneWakeTheme {
                RingingScreen(
                    alarm = m26Alarm,
                    channel = OutputChannel.VIBRATE,
                    onConfirmed = {},
                    onDisarm = {},
                    snoozeMinutes = 5,
                    snoozeRemaining = 3,
                    canSnooze = true,
                    onSnooze = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("m26_ringing_vibrate.png")
    }

    @Test
    fun m26_ringing_speaker() {
        composeRule.setContent {
            OneWakeTheme {
                RingingScreen(
                    alarm = m26Alarm,
                    channel = OutputChannel.SPEAKER,
                    speakerElapsedSeconds = 12,
                    onConfirmed = {},
                    onDisarm = {},
                    snoozeMinutes = 5,
                    snoozeRemaining = 3,
                    canSnooze = true,
                    onSnooze = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("m26_ringing_speaker.png")
    }

    @Test
    fun m26_ringing_bar_settings() {
        composeRule.setContent {
            OneWakeTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                ) {
                    SettingsScreen(
                        snapshot = UpdateSnapshot(status = UpdateStatus.IDLE),
                        currentVersion = "0.5.4",
                        checking = false,
                        canInstall = false,
                        missingPermissionCount = 0,
                        onBack = {},
                    )
                    BottomOverlayHost(modifier = Modifier.align(Alignment.BottomCenter)) {
                        RingingStatusBar(
                            channel = OutputChannel.HEADPHONE,
                            onConfirmed = {},
                        )
                    }
                }
            }
        }
        composeRule.onRoot().captureRoboImage("m26_ringing_bar_settings.png")
    }

    @Test
    fun m26_ringing_bar_edit() {
        composeRule.setContent {
            OneWakeTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                ) {
                    AlarmEditScreen(
                        initialAlarm = m26Alarm,
                        onBack = {},
                        onSave = {},
                        onDelete = {},
                    )
                    BottomOverlayHost(modifier = Modifier.align(Alignment.BottomCenter)) {
                        RingingStatusBar(
                            channel = OutputChannel.SPEAKER,
                            onConfirmed = {},
                        )
                    }
                }
            }
        }
        composeRule.onRoot().captureRoboImage("m26_ringing_bar_edit.png")
    }

    @Test
    fun m26_ringing_transition_mid() {
        var showRinging by mutableStateOf(false)
        composeRule.setContent {
            OneWakeTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black),
                ) {
                    if (showRinging) {
                        RingingScreenFade(ringing = true, lightProgress = 1f) {
                            RingingScreen(
                                alarm = m26Alarm,
                                channel = OutputChannel.VIBRATE,
                                lightProgress = 1f,
                                onConfirmed = {},
                                onDisarm = {},
                                snoozeMinutes = 5,
                                snoozeRemaining = 3,
                                canSnooze = true,
                                onSnooze = {},
                            )
                        }
                    } else {
                        LightWakeScreen(
                            progress = 1f,
                            alarm = m26Alarm,
                            remainingMillis = 0L,
                            onStopLight = {},
                            onBackToAlarm = {},
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.mainClock.autoAdvance = false
        composeRule.runOnUiThread { showRinging = true }
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(MID_FRAME_MILLIS)
        composeRule.onRoot().captureRoboImage("m26_ringing_transition_mid.png")
        composeRule.mainClock.autoAdvance = true
    }

    private companion object {
        const val MID_FRAME_MILLIS = 100L
    }
}
