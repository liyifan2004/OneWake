// [INPUT]: 依赖 Compose UI Test（createEmptyComposeRule、mainClock）、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、ActivityScenario、RingActivity、appContainer()、AlarmIntents、core 包 Alarm/Mode/OutputChannel 与 android.graphics.Bitmap/Canvas
// [OUTPUT]: 提供 M26 光唤醒转响铃逐帧亮度测试：光唤醒 100% 背景切换到响铃页 200ms 淡入期间逐帧采样背景亮度，最低亮度不低于转场前 90%（不得出现深色帧），并打印 M26TRANSITION 采样行
// [POS]: app 测试的 M26 F-09 转场黑闪契约。用真实 RingActivity 从光唤醒页切到响铃页，在深色窗口底模拟之上逐帧采样背景像素亮度。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.platform.AlarmIntents
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.DayOfWeek
import kotlin.math.pow

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
class M26RingingTransitionTest {
    @get:Rule
    val composeRule = createEmptyComposeRule()

    private val application: Application = ApplicationProvider.getApplicationContext()
    private val container = application.appContainer()

    private val alarm = Alarm(
        id = "m26-transition",
        hour = 7,
        minute = 30,
        days = setOf(DayOfWeek.MONDAY),
        enabled = true,
        label = "起床",
        mode = Mode.FALLBACK,
        lightWakeEnabled = true,
        lightWakeLeadMinutes = 10,
    )

    private fun lightIntent(startMillis: Long, totalMillis: Long): Intent = Intent(application, RingActivity::class.java).apply {
        action = AlarmIntents.ACTION_OPEN_LIGHT_WAKE
        putExtra(AlarmIntents.EXTRA_ALARM_ID, alarm.id)
        putExtra(AlarmIntents.EXTRA_LIGHT_START_MILLIS, startMillis)
        putExtra(AlarmIntents.EXTRA_LIGHT_TOTAL_MILLIS, totalMillis)
    }

    private fun broadcastRingingStarted(channel: OutputChannel) {
        application.sendBroadcast(
            Intent(AlarmIntents.ACTION_RING_STATE_CHANGED).apply {
                setPackage(application.packageName)
                putExtra(AlarmIntents.EXTRA_ALARM_ID, alarm.id)
                putExtra(AlarmIntents.EXTRA_CHANNEL, channel.name)
                putExtra(AlarmIntents.EXTRA_RINGING, true)
            },
        )
    }

    private fun backgroundLuminance(scenario: ActivityScenario<RingActivity>): Double {
        var minimum = 1.0
        scenario.onActivity { activity ->
            val view = activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            val points = listOf(
                BACKGROUND_MARGIN to BACKGROUND_MARGIN,
                bitmap.width - BACKGROUND_MARGIN - 1 to BACKGROUND_MARGIN,
                BACKGROUND_MARGIN to bitmap.height - BACKGROUND_MARGIN - 1,
                bitmap.width - BACKGROUND_MARGIN - 1 to bitmap.height - BACKGROUND_MARGIN - 1,
                BACKGROUND_MARGIN to bitmap.height / 2,
                bitmap.width - BACKGROUND_MARGIN - 1 to bitmap.height / 2,
            )
            minimum = points.minOf { (x, y) -> relativeLuminance(bitmap.getPixel(x, y)) }
        }
        return minimum
    }

    private fun relativeLuminance(pixel: Int): Double {
        fun channel(value: Int): Double {
            val normalized = value / MAX_CHANNEL_VALUE
            return if (normalized <= LINEAR_THRESHOLD) {
                normalized / LINEAR_DIVISOR
            } else {
                ((normalized + GAMMA_OFFSET) / GAMMA_SCALE).pow(GAMMA_EXPONENT)
            }
        }
        val red = android.graphics.Color.red(pixel)
        val green = android.graphics.Color.green(pixel)
        val blue = android.graphics.Color.blue(pixel)
        return RED_WEIGHT * channel(red) + GREEN_WEIGHT * channel(green) + BLUE_WEIGHT * channel(blue)
    }

    @Test
    fun light_wake_to_ringing_fade_never_draws_a_dark_frame() {
        container.alarmRepository.saveAll(listOf(alarm))
        val now = System.currentTimeMillis()
        val totalMillis = 5 * 60_000L
        val startMillis = now - totalMillis
        container.lightWake.start(alarm, startMillis, totalMillis)

        ActivityScenario.launch<RingActivity>(lightIntent(startMillis, totalMillis)).use { scenario ->
            composeRule.waitForIdle()
            composeRule.mainClock.autoAdvance = false
            composeRule.mainClock.advanceTimeByFrame()
            val before = backgroundLuminance(scenario)

            container.sessionStore.startRingingSession(alarm.id, System.currentTimeMillis(), OutputChannel.VIBRATE)
            broadcastRingingStarted(OutputChannel.VIBRATE)
            composeRule.waitForIdle()

            val samples = mutableListOf<Double>()
            repeat(TRANSITION_FRAMES) {
                composeRule.mainClock.advanceTimeByFrame()
                samples += backgroundLuminance(scenario)
            }
            composeRule.mainClock.autoAdvance = true
            composeRule.waitForIdle()

            val minimum = samples.minOrNull() ?: 0.0
            val minimumRatio = minimum / before
            println(
                "M26TRANSITION|before=${"%.3f".format(before)}" +
                    "|frames=${samples.joinToString(",") { "%.3f".format(it) }}" +
                    "|min=${"%.3f".format(minimum)}|minRatio=${"%.3f".format(minimumRatio)}",
            )
            assertTrue(
                "光唤醒转响铃逐帧背景亮度不得低于转场前 90%：before=$before min=$minimum ratio=$minimumRatio samples=$samples",
                minimumRatio >= MIN_BRIGHTNESS_RATIO,
            )
        }
    }

    private companion object {
        const val TRANSITION_FRAMES = 16
        const val BACKGROUND_MARGIN = 4
        const val MIN_BRIGHTNESS_RATIO = 0.90
        const val MAX_CHANNEL_VALUE = 255.0
        const val LINEAR_THRESHOLD = 0.03928
        const val LINEAR_DIVISOR = 12.92
        const val GAMMA_OFFSET = 0.055
        const val GAMMA_SCALE = 1.055
        const val GAMMA_EXPONENT = 2.4
        const val RED_WEIGHT = 0.2126
        const val GREEN_WEIGHT = 0.7152
        const val BLUE_WEIGHT = 0.0722
    }
}
