// [INPUT]: 依赖 Compose UI Test、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Roborazzi（captureRoboImage）、OneWakeTheme、RingingScreen、LightWakeScreen、R 字符串与图标资源
// [OUTPUT]: 导出 M21ScreenshotTest：记录熄屏响铃页、熄屏光唤醒页与后台点亮 heads-up 横幅兜底态共 3 张深色合成截图（m21_*.png）
// [POS]: ui/screenshots 的 M21 证据截图测试。仅在 recordRoborazzi/verifyRoborazzi 任务下执行；图片输出到 app/src/test/screenshots。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui.screenshots

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.liyifan.onewake.R
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.ui.LightWakeScreen
import com.liyifan.onewake.ui.RingingScreen
import com.liyifan.onewake.ui.theme.OneWakeTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.DayOfWeek

private val m21Alarm = Alarm(
    id = "m21-a1",
    hour = 7,
    minute = 30,
    days = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY),
    enabled = true,
    label = "起床",
    mode = Mode.FALLBACK,
    snoozeMinutes = 5,
    snoozeMaxCount = 3,
)

@Composable
private fun HeadsUpFallbackPreview() {
    val colors = OneWakeTheme.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.surfaceBackground),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, top = 24.dp)
                .align(Alignment.TopCenter),
            shape = RoundedCornerShape(24.dp),
            color = colors.surfaceCard,
            border = BorderStroke(1.dp, colors.surfaceBorder),
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painter = painterResource(R.drawable.ic_stat_onewake),
                        contentDescription = null,
                        tint = colors.brand,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.ring_notification_title),
                        color = colors.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.ring_text_vibrate),
                    color = colors.textSecondary,
                    fontSize = 14.sp,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    Text(
                        text = stringResource(R.string.action_confirm),
                        color = colors.brand,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
class M21ScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun m21_ringing_lockscreen_dark() {
        composeRule.setContent {
            OneWakeTheme {
                RingingScreen(
                    alarm = m21Alarm,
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
        composeRule.onRoot().captureRoboImage("m21_ringing_lockscreen_dark.png")
    }

    @Test
    fun m21_light_wake_lockscreen_dark() {
        composeRule.setContent {
            OneWakeTheme {
                LightWakeScreen(
                    progress = 0.45f,
                    alarm = m21Alarm,
                    remainingMillis = 330_000L,
                    onStopLight = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("m21_light_wake_lockscreen_dark.png")
    }

    @Test
    fun m21_background_heads_up_fallback_dark() {
        composeRule.setContent {
            OneWakeTheme {
                HeadsUpFallbackPreview()
            }
        }
        composeRule.onRoot().captureRoboImage("m21_background_heads_up_fallback_dark.png")
    }
}
