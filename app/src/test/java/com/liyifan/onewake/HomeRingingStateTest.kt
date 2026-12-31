// [INPUT]: 依赖 Compose UI Test（createEmptyComposeRule）、Robolectric、ActivityScenario、MainActivity、appContainer()、WakeSessionStore、core 包 Alarm/Mode/OutputChannel 与 ui 包 textLayoutResult
// [OUTPUT]: 提供首页响铃状态色真源测试：广播未达、Activity 重建（进程重建后恢复）与旧会话通道未知三种场景下，状态色与真实输出通道一致且不静默显示安全色
// [POS]: app 测试的首页响铃状态回归测试。不发送 ACTION_RING_STATE_CHANGED 广播，直接由会话存储驱动首页渲染并实测文字颜色。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake

import android.app.Application
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.core.storage.WakeSessionStore
import com.liyifan.onewake.ui.textLayoutResult
import com.liyifan.onewake.ui.theme.OneWakeDefaultColors
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
class HomeRingingStateTest {
    @get:Rule
    val composeRule = createEmptyComposeRule()

    private val application: Application = ApplicationProvider.getApplicationContext()
    private val container = application.appContainer()

    private fun ringingAlarm(): Alarm = Alarm(
        id = "home-ring-channel",
        hour = 7,
        minute = 30,
        days = emptySet(),
        enabled = true,
        label = "起床",
        mode = Mode.FALLBACK,
    )

    private fun assertTitleColor(expected: androidx.compose.ui.graphics.Color) {
        val color = composeRule.onNodeWithText("正在响铃").fetchSemanticsNode()
            .textLayoutResult().layoutInput.style.color
        assertEquals(expected, color)
    }

    @Test
    fun missing_broadcast_reports_true_speaker_warning_state() {
        val alarm = ringingAlarm()
        container.alarmRepository.saveAll(listOf(alarm))
        container.sessionStore.startRingingSession(
            alarmId = alarm.id,
            startAtMillis = System.currentTimeMillis(),
            activeChannel = OutputChannel.SPEAKER,
        )

        ActivityScenario.launch(MainActivity::class.java).use {
            composeRule.waitForIdle()
            composeRule.onNodeWithText("正在外放").assertIsDisplayed()
            composeRule.onAllNodesWithText("只震动，不出声").assertCountEquals(0)
            composeRule.onAllNodesWithText("只在耳机里响").assertCountEquals(0)
            assertTitleColor(OneWakeDefaultColors.warning)
        }
    }

    @Test
    fun missing_broadcast_reports_true_headphone_safe_and_vibrate_primary_states() {
        val alarm = ringingAlarm()
        container.alarmRepository.saveAll(listOf(alarm))

        container.sessionStore.startRingingSession(
            alarmId = alarm.id,
            startAtMillis = System.currentTimeMillis(),
            activeChannel = OutputChannel.HEADPHONE,
        )
        ActivityScenario.launch(MainActivity::class.java).use {
            composeRule.waitForIdle()
            composeRule.onNodeWithText("只在耳机里响").assertIsDisplayed()
            assertTitleColor(OneWakeDefaultColors.safe)
        }

        container.sessionStore.startRingingSession(
            alarmId = alarm.id,
            startAtMillis = System.currentTimeMillis(),
            activeChannel = OutputChannel.VIBRATE,
        )
        ActivityScenario.launch(MainActivity::class.java).use {
            composeRule.waitForIdle()
            composeRule.onNodeWithText("只震动，不出声").assertIsDisplayed()
            assertTitleColor(OneWakeDefaultColors.textPrimary)
        }
    }

    @Test
    fun activity_recreation_without_broadcast_restores_true_speaker_state() {
        val alarm = ringingAlarm()
        container.alarmRepository.saveAll(listOf(alarm))

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            composeRule.waitForIdle()
            container.sessionStore.startRingingSession(
                alarmId = alarm.id,
                startAtMillis = System.currentTimeMillis(),
                activeChannel = OutputChannel.SPEAKER,
            )

            scenario.recreate()
            composeRule.waitForIdle()

            composeRule.onNodeWithText("正在外放").assertIsDisplayed()
            composeRule.onAllNodesWithText("只震动，不出声").assertCountEquals(0)
            assertTitleColor(OneWakeDefaultColors.warning)
        }
    }

    @Test
    fun process_recreation_restores_session_channel_from_persisted_file() {
        val alarm = ringingAlarm()
        container.alarmRepository.saveAll(listOf(alarm))
        val sessionFile = File(application.filesDir, AppContainer.SESSION_FILE_NAME)
        WakeSessionStore(sessionFile).startRingingSession(
            alarmId = alarm.id,
            startAtMillis = System.currentTimeMillis(),
            activeChannel = OutputChannel.SPEAKER,
        )

        ActivityScenario.launch(MainActivity::class.java).use {
            composeRule.waitForIdle()
            composeRule.onNodeWithText("正在外放").assertIsDisplayed()
            assertTitleColor(OneWakeDefaultColors.warning)
        }
    }

    @Test
    fun unknown_session_channel_is_presented_as_conservative_warning() {
        val alarm = ringingAlarm()
        container.alarmRepository.saveAll(listOf(alarm))
        container.sessionStore.startRingingSession(
            alarmId = alarm.id,
            startAtMillis = System.currentTimeMillis(),
        )

        ActivityScenario.launch(MainActivity::class.java).use {
            composeRule.waitForIdle()
            composeRule.onNodeWithText("无法确认是否外放").assertIsDisplayed()
            composeRule.onAllNodesWithText("只震动，不出声").assertCountEquals(0)
            composeRule.onAllNodesWithText("只在耳机里响").assertCountEquals(0)
            assertTitleColor(OneWakeDefaultColors.warning)
        }
    }
}
