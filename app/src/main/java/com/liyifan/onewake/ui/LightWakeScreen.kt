// [INPUT]: 依赖 Compose Foundation/Material3、ui.graphics.Color/lerp/luminance、R.string 与 core 包 Alarm
// [OUTPUT]: 提供 LightWakeScreen、lightBackgroundColor(progress) 与 lightContentColor(progress)
// [POS]: ui 包的光唤醒页纯展示组件。RingActivity 在 T_start − L 到 T_start 之间渲染它；背景从 #000000 渐变到暖白 #FFF1DC，只显示时间、备注与「请将手机屏幕朝上放置」，不发出任何声音。响铃页复用同一背景函数保持连续。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liyifan.onewake.R
import com.liyifan.onewake.core.model.Alarm

private val LightWakeStartColor = Color(0xFF000000)
private val LightWakeEndColor = Color(0xFFFFF1DC)
private val LightContentOnDark = Color(0xFFEDE3D6)
private val LightContentOnBright = Color(0xFF2A1F14)

/** 背景色：进度 0 为 #000000，进度 1 为暖白 #FFF1DC。 */
fun lightBackgroundColor(progress: Float): Color = lerp(LightWakeStartColor, LightWakeEndColor, progress.coerceIn(0f, 1f))

/** 文字色：按背景亮度选取深色或浅色，保证渐变中间段仍可读。 */
fun lightContentColor(progress: Float): Color {
    val background = lightBackgroundColor(progress)
    return if (background.luminance() > LIGHT_CONTENT_SWITCH_LUMINANCE) LightContentOnBright else LightContentOnDark
}

@Composable
fun LightWakeScreen(
    progress: Float,
    alarm: Alarm?,
    modifier: Modifier = Modifier,
) {
    val background = lightBackgroundColor(progress)
    val content = lightContentColor(progress)
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(background)
            .safeDrawingPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = formatAlarmTimeOrPlaceholder(alarm),
                color = content,
                fontSize = 88.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
            )
            Text(
                text = alarm?.label?.takeIf { it.isNotBlank() } ?: stringResource(R.string.ring_label_default),
                color = content.copy(alpha = 0.78f),
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = stringResource(R.string.light_wake_place_hint),
                color = content.copy(alpha = 0.78f),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 24.dp),
            )
        }
    }
}

private const val LIGHT_CONTENT_SWITCH_LUMINANCE = 0.2f
