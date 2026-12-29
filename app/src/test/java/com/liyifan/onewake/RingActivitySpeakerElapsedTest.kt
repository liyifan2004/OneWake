// [INPUT]: 依赖 Compose UI Test（createEmptyComposeRule）、Robolectric、ActivityScenario、RingActivity、appContainer()、AlarmIntents 与 core 包 Alarm
// [OUTPUT]: 提供响铃页已外放秒数读取服务层首次外放时间戳的测试
// [POS]: app 测试的响铃页外放计时测试。服务层已记录首次外放时间戳时，页面打开即显示正确秒数，不从页面打开时刻起算。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake

import android.app.Application
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.platform.AlarmIntents
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class RingActivitySpeakerElapsedTest {
    @get:Rule
    val composeRule = createEmptyComposeRule()

    @Test
    fun speaker_elapsed_seconds_are_read_from_service_first_speaker_timestamp() {
        val application: Application = ApplicationProvider.getApplicationContext()
        val container = application.appContainer()
        val alarm = Alarm(
            id = "ring-speaker-ts",
            hour = 7,
            minute = 30,
            days = emptySet(),
            enabled = true,
            label = "起床",
            mode = Mode.FALLBACK,
        )
        container.alarmRepository.saveAll(listOf(alarm))
        val now = System.currentTimeMillis()
        container.sessionStore.startRingingSession(alarm.id, now - 60_000L)
        container.sessionStore.recordSpeakerStarted(alarm.id, now - 12_000L)
        val intent = Intent(application, RingActivity::class.java).apply {
            putExtra(AlarmIntents.EXTRA_ALARM_ID, alarm.id)
            putExtra(AlarmIntents.EXTRA_CHANNEL, OutputChannel.SPEAKER.name)
        }

        ActivityScenario.launch<RingActivity>(intent).use {
            composeRule.waitForIdle()
            composeRule.onNodeWithText("已外放 12 秒").assertIsDisplayed()
        }
    }
}
