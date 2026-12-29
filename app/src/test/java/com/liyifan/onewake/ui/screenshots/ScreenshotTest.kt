// [INPUT]: 依赖 Compose UI Test（createComposeRule、onRoot、hasScrollAction、performScrollToIndex）、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Roborazzi（captureRoboImage）、OneWakeTheme、ui/components 全部基础组件、AlarmListScreen、AlarmEditScreen、PermissionGuideScreen、RingingScreen、LightWakeScreen、TrialScreen、EventLogScreen、UpdateBanner、SettingsScreen 与样例数据
// [OUTPUT]: 导出 ScreenshotTest：记录首页（耳机已连含设备名/未连/降级提示/存储错误重置/响铃态正在响铃卡含贪睡与停用/带响铃卡滚动到底）、编辑页（折叠/进阶含蓝牙音箱开关/光唤醒开启含提前量选项/铃声与断连重复）、权限引导（五项）、响铃页（耳机含设备名/只震动/兜底外放含已外放秒数/贪睡与停用/暗亮两套长按半程进度环/光唤醒亮底/光唤醒亮底含贪睡与停用/光唤醒亮底兜底外放）、光唤醒页（早期/中期/满亮）、试跑（倒计时/试跑中）、事件记录页（筛选与清空）、更新横幅（发现/下载中/等待 Wi-Fi/错误/就绪）、设置页软件更新卡共 31 张深色页面截图，以及组件总览 1 张
// [POS]: ui/screenshots 的 Roborazzi 截图测试。仅在 recordRoborazzi/verifyRoborazzi 任务下执行；图片输出到 app/src/test/screenshots。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui.screenshots

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.core.storage.RecordedEvent
import com.liyifan.onewake.ui.AlarmEditScreen
import com.liyifan.onewake.ui.AlarmListActions
import com.liyifan.onewake.ui.AlarmListScreen
import com.liyifan.onewake.ui.BedtimeStatusUi
import com.liyifan.onewake.ui.EventLogScreen
import com.liyifan.onewake.ui.LightWakeScreen
import com.liyifan.onewake.ui.PermissionGuideItem
import com.liyifan.onewake.ui.PermissionGuideScreen
import com.liyifan.onewake.ui.RingingScreen
import com.liyifan.onewake.ui.SettingsScreen
import com.liyifan.onewake.ui.TrialPhase
import com.liyifan.onewake.ui.TrialScreen
import com.liyifan.onewake.ui.UpdateBanner
import com.liyifan.onewake.ui.theme.OneWakeTheme
import com.liyifan.onewake.update.UpdateErrorKind
import com.liyifan.onewake.update.UpdateReadyMarker
import com.liyifan.onewake.update.UpdateSnapshot
import com.liyifan.onewake.update.UpdateStatus
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.DayOfWeek

private val weekdays = setOf(
    DayOfWeek.MONDAY,
    DayOfWeek.TUESDAY,
    DayOfWeek.WEDNESDAY,
    DayOfWeek.THURSDAY,
    DayOfWeek.FRIDAY,
)

private val sampleAlarms = listOf(
    Alarm(
        id = "a1",
        hour = 7,
        minute = 30,
        days = weekdays,
        enabled = true,
        label = "起床",
        mode = Mode.FALLBACK,
    ),
    Alarm(
        id = "a2",
        hour = 8,
        minute = 0,
        days = emptySet(),
        enabled = true,
        label = "开会",
        mode = Mode.CUSTOM,
        deadlineMinutes = 0,
    ),
    Alarm(
        id = "a3",
        hour = 6,
        minute = 45,
        days = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
        enabled = false,
        label = "晨跑",
        mode = Mode.STRICT_SILENT,
    ),
)

private val noOpActions = AlarmListActions(
    onToggleEnabled = { _, _ -> },
    onAdd = {},
    onEdit = {},
    onOpenPermissions = {},
    onOpenEvents = {},
    onStartTrial = {},
)

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
class ScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun alarm_list_headphone_dark() {
        composeRule.setContent {
            OneWakeTheme {
                AlarmListScreen(
                    alarms = sampleAlarms,
                    status = BedtimeStatusUi(
                        headphoneConnected = true,
                        nextAlarm = sampleAlarms.first(),
                        alarmVolumePercent = 40,
                        exactAlarmDegraded = false,
                        headphoneDeviceName = "AirPods",
                    ),
                    actions = noOpActions,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("alarm_list_headphone_dark.png")
    }

    @Test
    fun alarm_list_no_headphone_dark() {
        composeRule.setContent {
            OneWakeTheme {
                AlarmListScreen(
                    alarms = sampleAlarms,
                    status = BedtimeStatusUi(
                        headphoneConnected = false,
                        nextAlarm = sampleAlarms.first(),
                        alarmVolumePercent = 80,
                        exactAlarmDegraded = false,
                    ),
                    actions = noOpActions,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("alarm_list_no_headphone_dark.png")
    }

    @Test
    fun alarm_list_degraded_dark() {
        composeRule.setContent {
            OneWakeTheme {
                AlarmListScreen(
                    alarms = sampleAlarms,
                    status = BedtimeStatusUi(
                        headphoneConnected = true,
                        nextAlarm = sampleAlarms.first(),
                        alarmVolumePercent = 80,
                        exactAlarmDegraded = true,
                    ),
                    actions = noOpActions,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("alarm_list_degraded_dark.png")
    }

    @Test
    fun alarm_list_storage_error_dark() {
        composeRule.setContent {
            OneWakeTheme {
                AlarmListScreen(
                    alarms = emptyList(),
                    status = BedtimeStatusUi(
                        headphoneConnected = false,
                        nextAlarm = null,
                        alarmVolumePercent = 80,
                        exactAlarmDegraded = false,
                    ),
                    actions = noOpActions,
                    storageError = "读取闹钟数据失败，已隔离损坏文件",
                )
            }
        }
        composeRule.onRoot().captureRoboImage("alarm_list_storage_error_dark.png")
    }

    @Test
    fun alarm_list_ringing_dark() {
        val ringingAlarm = sampleAlarms.first()
        composeRule.setContent {
            OneWakeTheme {
                AlarmListScreen(
                    alarms = sampleAlarms,
                    status = BedtimeStatusUi(
                        headphoneConnected = true,
                        nextAlarm = ringingAlarm,
                        alarmVolumePercent = 40,
                        exactAlarmDegraded = false,
                        headphoneDeviceName = "AirPods",
                    ),
                    actions = noOpActions,
                    ringingAlarm = ringingAlarm,
                    onConfirmRinging = {},
                    ringingSnoozeRemaining = 3,
                    onSnoozeRinging = {},
                    onDisarmRinging = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("alarm_list_ringing_dark.png")
    }

    @Test
    fun alarm_list_ringing_scrolled_bottom_dark() {
        val ringingAlarm = sampleAlarms.first()
        composeRule.setContent {
            OneWakeTheme {
                AlarmListScreen(
                    alarms = sampleAlarms,
                    status = BedtimeStatusUi(
                        headphoneConnected = true,
                        nextAlarm = ringingAlarm,
                        alarmVolumePercent = 40,
                        exactAlarmDegraded = false,
                        headphoneDeviceName = "AirPods",
                    ),
                    actions = noOpActions,
                    ringingAlarm = ringingAlarm,
                    onConfirmRinging = {},
                    ringingSnoozeRemaining = 3,
                    onSnoozeRinging = {},
                    onDisarmRinging = {},
                )
            }
        }
        composeRule.onNode(hasScrollAction()).performScrollToIndex(sampleAlarms.size)
        composeRule.onRoot().captureRoboImage("alarm_list_ringing_scrolled_bottom_dark.png")
    }

    @Test
    fun alarm_edit_new_dark() {
        composeRule.setContent {
            OneWakeTheme {
                AlarmEditScreen(
                    initialAlarm = null,
                    onBack = {},
                    onSave = {},
                    onDelete = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("alarm_edit_new_dark.png")
    }

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h1600dp-xhdpi")
    fun alarm_edit_advanced_dark() {
        val alarm = Alarm(
            id = "a1",
            hour = 7,
            minute = 30,
            days = weekdays,
            enabled = true,
            label = "起床",
            mode = Mode.CUSTOM,
            deadlineMinutes = 15,
        )
        composeRule.setContent {
            OneWakeTheme {
                AlarmEditScreen(
                    initialAlarm = alarm,
                    onBack = {},
                    onSave = {},
                    onDelete = {},
                    initiallyAdvancedExpanded = true,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("alarm_edit_advanced_dark.png")
    }

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h1600dp-xhdpi")
    fun alarm_edit_light_wake_dark() {
        val alarm = sampleAlarms.first().copy(
            lightWakeEnabled = true,
            lightWakeLeadMinutes = 10,
            snoozeMinutes = 5,
            snoozeMaxCount = 0,
        )
        composeRule.setContent {
            OneWakeTheme {
                AlarmEditScreen(
                    initialAlarm = alarm,
                    onBack = {},
                    onSave = {},
                    onDelete = {},
                    initiallyAdvancedExpanded = true,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("alarm_edit_light_wake_dark.png")
    }

    @Test
    fun permission_guide_dark() {
        val items = listOf(
            PermissionGuideItem("精确闹钟", "准点响铃", true, "去设置"),
            PermissionGuideItem("通知", "响铃与提醒", false, "去设置"),
            PermissionGuideItem("全屏通知", "锁屏弹窗 · 未授予不弹", false, "去设置"),
            PermissionGuideItem("蓝牙耳机", "识别耳机", true, "去设置"),
            PermissionGuideItem("后台运行（电池优化）", "不被系统杀掉", false, "去设置"),
        )
        composeRule.setContent {
            OneWakeTheme {
                PermissionGuideScreen(items = items, onBack = {}, onAction = {})
            }
        }
        composeRule.onRoot().captureRoboImage("permission_guide_dark.png")
    }

    @Test
    fun ringing_headphone_dark() {
        composeRule.setContent {
            OneWakeTheme {
                RingingScreen(
                    alarm = sampleAlarms.first(),
                    channel = OutputChannel.HEADPHONE,
                    onConfirmed = {},
                    onDisarm = {},
                    headphoneDeviceName = "AirPods",
                )
            }
        }
        composeRule.onRoot().captureRoboImage("ringing_headphone_dark.png")
    }

    @Test
    fun ringing_vibrate_dark() {
        composeRule.setContent {
            OneWakeTheme {
                RingingScreen(
                    alarm = sampleAlarms.first(),
                    channel = OutputChannel.VIBRATE,
                    onConfirmed = {},
                    onDisarm = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("ringing_vibrate_dark.png")
    }

    @Test
    fun ringing_speaker_dark() {
        composeRule.setContent {
            OneWakeTheme {
                RingingScreen(
                    alarm = sampleAlarms.first(),
                    channel = OutputChannel.SPEAKER,
                    onConfirmed = {},
                    onDisarm = {},
                    speakerElapsedSeconds = 12,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("ringing_speaker_dark.png")
    }

    @Test
    fun ringing_snooze_dark() {
        composeRule.setContent {
            OneWakeTheme {
                RingingScreen(
                    alarm = sampleAlarms.first(),
                    channel = OutputChannel.HEADPHONE,
                    onConfirmed = {},
                    onDisarm = {},
                    headphoneDeviceName = "AirPods",
                    snoozeMinutes = 5,
                    snoozeRemaining = 3,
                    canSnooze = true,
                    onSnooze = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("ringing_snooze_dark.png")
    }

    @Test
    fun ringing_light_wake_bright_dark() {
        composeRule.setContent {
            OneWakeTheme {
                RingingScreen(
                    alarm = sampleAlarms.first(),
                    channel = OutputChannel.HEADPHONE,
                    onConfirmed = {},
                    onDisarm = {},
                    headphoneDeviceName = "AirPods",
                    lightProgress = 1f,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("ringing_light_wake_bright_dark.png")
    }

    @Test
    fun ringing_light_wake_speaker_dark() {
        composeRule.setContent {
            OneWakeTheme {
                RingingScreen(
                    alarm = sampleAlarms.first(),
                    channel = OutputChannel.SPEAKER,
                    onConfirmed = {},
                    onDisarm = {},
                    lightProgress = 1f,
                    speakerElapsedSeconds = 12,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("ringing_light_wake_speaker_dark.png")
    }

    @Test
    fun ringing_light_wake_snooze_dark() {
        composeRule.setContent {
            OneWakeTheme {
                RingingScreen(
                    alarm = sampleAlarms.first(),
                    channel = OutputChannel.HEADPHONE,
                    onConfirmed = {},
                    onDisarm = {},
                    headphoneDeviceName = "AirPods",
                    lightProgress = 1f,
                    snoozeMinutes = 5,
                    snoozeRemaining = 2,
                    canSnooze = true,
                    onSnooze = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("ringing_light_wake_snooze_dark.png")
    }

    @Test
    fun ringing_hold_progress_dark() {
        composeRule.setContent {
            OneWakeTheme {
                RingingScreen(
                    alarm = sampleAlarms.first(),
                    channel = OutputChannel.HEADPHONE,
                    onConfirmed = {},
                    onDisarm = {},
                    headphoneDeviceName = "AirPods",
                )
            }
        }
        captureHalfHoldProgress("ringing_hold_progress_dark.png")
    }

    @Test
    fun ringing_light_wake_hold_progress_dark() {
        composeRule.setContent {
            OneWakeTheme {
                RingingScreen(
                    alarm = sampleAlarms.first(),
                    channel = OutputChannel.HEADPHONE,
                    onConfirmed = {},
                    onDisarm = {},
                    headphoneDeviceName = "AirPods",
                    lightProgress = 1f,
                )
            }
        }
        captureHalfHoldProgress("ringing_light_wake_hold_progress_dark.png")
    }

    private fun captureHalfHoldProgress(file: String) {
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithContentDescription("我醒了").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(500)
        composeRule.onRoot().captureRoboImage(file)
    }

    @Test
    fun light_wake_early_dark() {
        composeRule.setContent {
            OneWakeTheme {
                LightWakeScreen(
                    progress = 0.02f,
                    alarm = sampleAlarms.first(),
                    remainingMillis = 588_000L,
                    onStopLight = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("light_wake_early_dark.png")
    }

    @Test
    fun light_wake_mid_dark() {
        composeRule.setContent {
            OneWakeTheme {
                LightWakeScreen(
                    progress = 0.35f,
                    alarm = sampleAlarms.first(),
                    remainingMillis = 390_000L,
                    onStopLight = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("light_wake_mid_dark.png")
    }

    @Test
    fun light_wake_full_dark() {
        composeRule.setContent {
            OneWakeTheme {
                LightWakeScreen(
                    progress = 1f,
                    alarm = sampleAlarms.first(),
                    remainingMillis = 0L,
                    onStopLight = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("light_wake_full_dark.png")
    }

    @Test
    fun trial_countdown_dark() {
        composeRule.setContent {
            OneWakeTheme {
                TrialScreen(
                    phase = TrialPhase.COUNTDOWN,
                    secondsLeft = 10,
                    channel = OutputChannel.NONE,
                    alarm = sampleAlarms.first(),
                    onExit = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("trial_countdown_dark.png")
    }

    @Test
    fun trial_simulating_dark() {
        composeRule.setContent {
            OneWakeTheme {
                TrialScreen(
                    phase = TrialPhase.SIMULATING,
                    secondsLeft = 0,
                    channel = OutputChannel.VIBRATE,
                    alarm = sampleAlarms.first(),
                    onExit = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("trial_simulating_dark.png")
    }

    @Test
    fun event_log_dark() {
        val events = listOf(
            RecordedEvent(1_766_380_800_000L, "TRIAL_FINISHED", "a1"),
            RecordedEvent(1_766_380_790_000L, "TRIAL_STARTED", "a1"),
            RecordedEvent(1_766_380_600_000L, "CONFIRMED", "a1"),
            RecordedEvent(1_766_380_560_000L, "DEADLINE_ESCALATED", "a1"),
            RecordedEvent(1_766_380_500_000L, "ROUTE_OUTPUT_STOPPED", "a1"),
            RecordedEvent(1_766_380_500_000L, "VOLUME_RAISED", "a1", "to=60"),
        )
        composeRule.setContent {
            OneWakeTheme {
                EventLogScreen(events = events, onBack = {}, alarms = sampleAlarms, onClear = {})
            }
        }
        composeRule.onRoot().captureRoboImage("event_log_dark.png")
    }

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h220dp-xhdpi")
    fun update_banner_available_dark() {
        captureBanner(
            file = "update_banner_available_dark.png",
            snapshot = UpdateSnapshot(status = UpdateStatus.AVAILABLE, availableVersion = "0.3.0"),
        )
    }

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h220dp-xhdpi")
    fun update_banner_downloading_dark() {
        captureBanner(
            file = "update_banner_downloading_dark.png",
            snapshot = UpdateSnapshot(
                status = UpdateStatus.DOWNLOADING,
                availableVersion = "0.3.0",
                downloadedBytes = 42,
                totalBytes = 100,
            ),
        )
    }

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h220dp-xhdpi")
    fun update_banner_waiting_wifi_dark() {
        captureBanner(
            file = "update_banner_waiting_wifi_dark.png",
            snapshot = UpdateSnapshot(status = UpdateStatus.WAITING_WIFI, availableVersion = "0.3.0"),
        )
    }

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h220dp-xhdpi")
    fun update_banner_error_dark() {
        captureBanner(
            file = "update_banner_error_dark.png",
            snapshot = UpdateSnapshot(
                status = UpdateStatus.ERROR,
                availableVersion = "0.3.0",
                errorKind = UpdateErrorKind.DOWNLOAD_FAILED,
            ),
        )
    }

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h220dp-xhdpi")
    fun update_banner_ready_dark() {
        captureBanner(
            file = "update_banner_ready_dark.png",
            snapshot = UpdateSnapshot(
                status = UpdateStatus.READY,
                availableVersion = "0.3.0",
                ready = UpdateReadyMarker("VERIFIED", "0.3.0", "v0.3.0", "app-release.apk", 100, 200),
            ),
            canInstall = true,
        )
    }

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h360dp-xhdpi")
    fun update_settings_card_dark() {
        composeRule.setContent {
            OneWakeTheme {
                SettingsScreen(
                    snapshot = UpdateSnapshot(status = UpdateStatus.AVAILABLE, availableVersion = "0.3.0"),
                    currentVersion = "0.2.0",
                    checking = false,
                    canInstall = false,
                    onBack = {},
                    onCheckUpdate = {},
                    onInstall = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("update_settings_card_dark.png")
    }

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h1000dp-xhdpi")
    fun component_overview_dark() {
        composeRule.setContent {
            OneWakeTheme {
                ComponentOverviewContent()
            }
        }
        composeRule.onRoot().captureRoboImage("component_overview_dark.png")
    }

    private fun captureBanner(
        file: String,
        snapshot: UpdateSnapshot,
        canInstall: Boolean = false,
    ) {
        composeRule.setContent {
            OneWakeTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(16.dp),
                ) {
                    UpdateBanner(
                        snapshot = snapshot,
                        showNotificationGuide = false,
                        canInstall = canInstall,
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage(file)
    }
}
