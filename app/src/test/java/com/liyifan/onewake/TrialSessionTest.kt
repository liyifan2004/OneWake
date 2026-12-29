// [INPUT]: 依赖 TrialSession、core 包 Alarm/Mode/OutputChannel、platform 包 AlarmOutput、appContainer()、Robolectric 与 TrialPhase
// [OUTPUT]: 提供试跑生命周期测试：模拟输出、结束与进入后台即停止并恢复被调高的音量
// [POS]: app 测试的试跑会话测试。用假 AlarmOutput 验证停止与恢复调用，不触碰真实音频设备。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.core.model.RouteState
import com.liyifan.onewake.platform.AlarmOutput
import com.liyifan.onewake.ui.TrialPhase
import com.liyifan.onewake.ui.trialPredictedChannel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class TrialSessionTest {
    private val application: Application = ApplicationProvider.getApplicationContext()
    private val container = application.appContainer()

    private class FakeAlarmOutput : AlarmOutput {
        val started = mutableListOf<Pair<OutputChannel, Alarm>>()
        var stopAllCount = 0
        var restoreVolumeCount = 0
        var vibrateCount = 0

        override fun start(channel: OutputChannel, alarm: Alarm) {
            started += channel to alarm
        }

        override fun stopAll() {
            stopAllCount++
        }

        override fun vibrateOnce() {
            vibrateCount++
        }

        override fun restoreRaisedVolume() {
            restoreVolumeCount++
        }
    }

    private fun alarm(id: String): Alarm = Alarm(
        id = id,
        hour = 7,
        minute = 30,
        days = emptySet(),
        enabled = true,
        label = "试跑",
        mode = Mode.FALLBACK,
    )

    private fun session(alarm: Alarm, output: FakeAlarmOutput): TrialSession = TrialSession(container = container, alarm = alarm, context = application, output = output)

    @Test
    fun r3_trial_simulation_uses_strict_silent_and_vibrates_without_headphone() {
        val output = FakeAlarmOutput()
        val alarm = alarm("trial-start")
        val trial = session(alarm, output)

        trial.startSimulation()

        assertEquals(TrialPhase.SIMULATING, trial.phase)
        assertEquals(OutputChannel.VIBRATE, trial.channel)
        assertEquals(1, output.started.size)
        assertEquals(OutputChannel.VIBRATE, output.started.single().first)
        assertEquals(Mode.STRICT_SILENT, output.started.single().second.mode)
        assertTrue(container.eventLog.readAll().any { it.type == "TRIAL_STARTED" && it.alarmId == alarm.id })
    }

    @Test
    fun finish_stops_output_and_restores_raised_volume() {
        val output = FakeAlarmOutput()
        val alarm = alarm("trial-finish")
        val trial = session(alarm, output)
        trial.startSimulation()

        trial.finishSimulation()

        assertEquals(TrialPhase.FINISHED, trial.phase)
        assertTrue(output.stopAllCount >= 1)
        assertEquals(1, output.restoreVolumeCount)
        assertTrue(container.eventLog.readAll().any { it.type == "TRIAL_FINISHED" && it.alarmId == alarm.id })
    }

    @Test
    fun stop_from_background_during_simulation_stops_output_restores_volume_and_finishes() {
        val output = FakeAlarmOutput()
        val alarm = alarm("trial-bg-sim")
        val trial = session(alarm, output)
        trial.startSimulation()

        trial.stopFromBackground()

        assertEquals(TrialPhase.FINISHED, trial.phase)
        assertEquals(OutputChannel.NONE, trial.channel)
        assertTrue(output.stopAllCount >= 1)
        assertEquals(1, output.restoreVolumeCount)
        assertTrue(container.eventLog.readAll().any { it.type == "TRIAL_STOPPED" && it.alarmId == alarm.id })
    }

    @Test
    fun stop_from_background_during_countdown_restores_volume_and_finishes() {
        val output = FakeAlarmOutput()
        val alarm = alarm("trial-bg-countdown")
        val trial = session(alarm, output)

        trial.stopFromBackground()

        assertEquals(TrialPhase.FINISHED, trial.phase)
        assertEquals(1, output.restoreVolumeCount)
        assertTrue(output.started.isEmpty())
        assertTrue(container.eventLog.readAll().any { it.type == "TRIAL_STOPPED" && it.alarmId == alarm.id })
    }

    @Test
    fun predicted_channel_matches_trial_strict_silent_route_rule() {
        assertEquals(OutputChannel.HEADPHONE, trialPredictedChannel(RouteState.HEADPHONE))
        assertEquals(OutputChannel.VIBRATE, trialPredictedChannel(RouteState.SPEAKER))
    }

    @Test
    fun stop_from_background_after_finished_is_noop() {
        val output = FakeAlarmOutput()
        val trial = session(alarm("trial-bg-done"), output)
        trial.startSimulation()
        trial.finishSimulation()
        val restoreCountAfterFinish = output.restoreVolumeCount

        trial.stopFromBackground()

        assertEquals(restoreCountAfterFinish, output.restoreVolumeCount)
        assertFalse(container.eventLog.readAll().any { it.type == "TRIAL_STOPPED" && it.alarmId == "trial-bg-done" })
    }
}
