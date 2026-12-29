// [INPUT]: 依赖 Compose Foundation/Material3、ui.graphics.Color/lerp/luminance、R.string、R.drawable.ic_screen_up、OneWakeHoldPress 长按时序、core 包 Alarm 与 ui/theme 语义色
// [OUTPUT]: 提供 LightWakeScreen（背景从 #12100E 渐变到暖白 #FFF1DC，内容垂直居中，显示阶段标识、剩余时间「还有 N 分钟响铃」/「即将响铃」、带图标的文字次色屏幕朝上提示、长按 1 秒低权重「停止光唤醒」）、lightBackgroundColor(progress)、lightContentColor(progress)、lightSecondaryColor(progress) 与 isBrightLightBackground(progress)
// [POS]: ui 包的光唤醒页纯展示组件。RingActivity 在 T_start − L 到 T_start 之间渲染它并传入剩余毫秒；只显示时间、备注、阶段与提示，不发出任何声音；响铃页复用同一背景/内容/次级色函数保持连续。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liyifan.onewake.R
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.ui.components.HoldPressTimerEffect
import com.liyifan.onewake.ui.components.holdPressGesture
import com.liyifan.onewake.ui.components.rememberHoldPressState
import com.liyifan.onewake.ui.theme.rememberReducedMotion

private val LightWakeStartColor = Color(0xFF12100E)
private val LightWakeEndColor = Color(0xFFFFF1DC)
private val LightContentOnDark = Color(0xFFEDE3D6)
private val LightContentOnBright = Color(0xFF2A1F14)
private val LightSecondaryOnDark = Color(0xFFA39B90)
private val LightSecondaryOnBright = Color(0xFF5A4735)

/** 背景色：进度 0 为 #12100E，进度 1 为暖白 #FFF1DC。 */
fun lightBackgroundColor(progress: Float): Color = lerp(LightWakeStartColor, LightWakeEndColor, progress.coerceIn(0f, 1f))

internal fun isBrightLightBackground(progress: Float): Boolean = lightBackgroundColor(progress).luminance() > LIGHT_CONTENT_SWITCH_LUMINANCE

/** 主文字色：按背景亮度选取深色或浅色，保证渐变中间段仍可读。 */
fun lightContentColor(progress: Float): Color = if (isBrightLightBackground(progress)) LightContentOnBright else LightContentOnDark

/** 次级文字色：暗底用文字次色，亮底用深棕次级色，渐变中段用主文字降透明度保持可读。 */
fun lightSecondaryColor(progress: Float): Color {
    val background = lightBackgroundColor(progress)
    val luminance = background.luminance()
    return when {
        luminance > LIGHT_CONTENT_SWITCH_LUMINANCE -> LightSecondaryOnBright
        luminance > MID_SECONDARY_LUMINANCE -> lightContentColor(progress).copy(alpha = MID_SECONDARY_ALPHA)
        else -> LightSecondaryOnDark
    }
}

@Composable
fun LightWakeScreen(
    progress: Float,
    alarm: Alarm?,
    modifier: Modifier = Modifier,
    remainingMillis: Long = 0L,
    onStopLight: (() -> Unit)? = null,
) {
    val background = lightBackgroundColor(progress)
    val content = lightContentColor(progress)
    val secondary = lightSecondaryColor(progress)
    val remainingText = lightRemainingText(progress = progress, remainingMillis = remainingMillis)
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(background)
            .safeDrawingPadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            LightWakeHeader(
                alarm = alarm,
                remainingText = remainingText,
                content = content,
                secondary = secondary,
            )
            Spacer(modifier = Modifier.height(24.dp))
            LightWakeHint(secondary = secondary)
            if (onStopLight != null) {
                Spacer(modifier = Modifier.height(32.dp))
                StopLightButton(
                    textColor = secondary,
                    hintColor = secondary,
                    progressColor = content,
                    onStop = onStopLight,
                )
            }
        }
    }
}

@Composable
private fun LightWakeHeader(
    alarm: Alarm?,
    remainingText: String,
    content: Color,
    secondary: Color,
) {
    Text(
        text = stringResource(R.string.light_wake_stage),
        color = secondary,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
    )
    Text(
        text = formatAlarmTimeOrPlaceholder(alarm),
        color = content,
        fontSize = 88.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
    )
    Text(
        text = alarm?.label?.takeIf { it.isNotBlank() } ?: stringResource(R.string.ring_label_default),
        color = content,
        style = MaterialTheme.typography.titleLarge,
    )
    Text(
        text = remainingText,
        color = content,
        style = MaterialTheme.typography.titleMedium,
    )
}

@Composable
private fun LightWakeHint(secondary: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_screen_up),
            contentDescription = null,
            tint = secondary,
            modifier = Modifier.size(HINT_ICON_SIZE),
        )
        Text(
            text = stringResource(R.string.light_wake_place_hint),
            color = secondary,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun lightRemainingText(progress: Float, remainingMillis: Long): String {
    if (progress >= 1f || remainingMillis <= 0L) {
        return stringResource(R.string.light_wake_imminent)
    }
    val minutes = ((remainingMillis + MILLIS_PER_MINUTE - 1L) / MILLIS_PER_MINUTE)
        .coerceAtLeast(1L)
        .toInt()
    return stringResource(R.string.light_wake_remaining, minutes)
}

@Composable
private fun StopLightButton(
    textColor: Color,
    hintColor: Color,
    progressColor: Color,
    onStop: () -> Unit,
) {
    val holdState = rememberHoldPressState()
    val reducedMotion = rememberReducedMotion()
    HoldPressTimerEffect(state = holdState, onCompleted = onStop)
    val progress = if (reducedMotion) {
        if (holdState.pressed) 1f else 0f
    } else {
        holdState.progress
    }
    val label = stringResource(R.string.light_wake_stop)
    Column(
        modifier = Modifier
            .sizeIn(minWidth = MIN_TOUCH_TARGET, minHeight = MIN_TOUCH_TARGET)
            .clip(CircleShape)
            .semantics {
                role = Role.Button
                contentDescription = label
                onClick(label = label) {
                    holdState.begin()
                    true
                }
            }
            .holdPressGesture(
                onPressStart = holdState::begin,
                onPressEnd = holdState::cancel,
            )
            .padding(horizontal = STOP_HORIZONTAL_PADDING, vertical = STOP_VERTICAL_PADDING),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = label,
            color = textColor,
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = stringResource(R.string.ring_confirm_hint),
            color = hintColor,
            style = MaterialTheme.typography.bodySmall,
        )
        StopLightProgress(
            progress = progress,
            progressColor = progressColor,
            trackColor = hintColor.copy(alpha = STOP_TRACK_ALPHA),
        )
    }
}

@Composable
private fun StopLightProgress(
    progress: Float,
    progressColor: Color,
    trackColor: Color,
) {
    Canvas(
        modifier = Modifier.size(width = STOP_PROGRESS_WIDTH, height = STOP_PROGRESS_HEIGHT),
    ) {
        val centerY = size.height / 2f
        drawLine(
            color = trackColor,
            start = Offset(0f, centerY),
            end = Offset(size.width, centerY),
            strokeWidth = size.height,
            cap = StrokeCap.Round,
        )
        if (progress > 0f) {
            drawLine(
                color = progressColor,
                start = Offset(0f, centerY),
                end = Offset(size.width * progress, centerY),
                strokeWidth = size.height,
                cap = StrokeCap.Round,
            )
        }
    }
}

private val HINT_ICON_SIZE = 20.dp
private val MIN_TOUCH_TARGET = 48.dp
private val STOP_HORIZONTAL_PADDING = 16.dp
private val STOP_VERTICAL_PADDING = 10.dp
private val STOP_PROGRESS_WIDTH = 96.dp
private val STOP_PROGRESS_HEIGHT = 3.dp
private const val STOP_TRACK_ALPHA = 0.35f
private const val LIGHT_CONTENT_SWITCH_LUMINANCE = 0.2f
private const val MID_SECONDARY_LUMINANCE = 0.05f
private const val MID_SECONDARY_ALPHA = 0.78f
private const val MILLIS_PER_MINUTE = 60_000L
