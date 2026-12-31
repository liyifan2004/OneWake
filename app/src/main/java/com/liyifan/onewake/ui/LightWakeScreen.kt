// [INPUT]: 依赖 Compose Foundation/Material3、ui.graphics.Color/lerp/luminance、R.string、R.drawable.ic_screen_up、OneWakeHoldPress 长按时序、OneWakeSecondaryButton、core 包 Alarm/LightRamp 与 ui/theme 语义色
// [OUTPUT]: 提供 LightWakeScreen（全屏浅色暖白背景从 #EADBC6 渐亮到 #FFF1DC，深色文字对比度 ≥ 4.5:1，内容垂直居中，显示阶段标识、剩余时间「还有 N 分钟响铃」/「即将响铃」、带图标的屏幕朝上提示、次按钮「回到闹钟」、长按 1 秒「停止光唤醒」与亮度失败提示）、lightBackgroundColor(progress)、lightContentColor()、lightSecondaryColor() 与 isBrightLightBackground(progress)
// [POS]: ui 包的光唤醒页纯展示组件。RingActivity 在光唤醒会话有效期间渲染它并传入剩余毫秒、亮度失败标记与回到闹钟回调；页面始终浅色底深色字，不发出任何声音；响铃页复用同一背景/内容/次级色函数保持连续。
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
import com.liyifan.onewake.core.rules.LightRamp
import com.liyifan.onewake.ui.components.HoldPressTimerEffect
import com.liyifan.onewake.ui.components.OneWakeSecondaryButton
import com.liyifan.onewake.ui.components.holdPressGesture
import com.liyifan.onewake.ui.components.rememberHoldPressState
import com.liyifan.onewake.ui.theme.rememberReducedMotion

private val LightWakeStartColor = Color(0xFFEADBC6)
private val LightWakeEndColor = Color(0xFFFFF1DC)
private val LightContentOnBright = Color(0xFF2A1F14)
private val LightSecondaryOnBright = Color(0xFF5A4735)
private val LightWarningOnBright = Color(0xFFB23A22)

/** 背景色：全程为浅色暖白，进度 0 为 #EADBC6，进度 1 为更亮的暖白 #FFF1DC。 */
fun lightBackgroundColor(progress: Float): Color = lerp(LightWakeStartColor, LightWakeEndColor, progress.coerceIn(0f, 1f))

internal fun isBrightLightBackground(progress: Float): Boolean = lightBackgroundColor(progress).luminance() > LIGHT_CONTENT_SWITCH_LUMINANCE

/** 主文字色：浅色背景上恒用深色文字。 */
fun lightContentColor(): Color = LightContentOnBright

/** 次级文字色：浅色背景上恒用深棕次级色，对比度 ≥ 4.5:1。 */
fun lightSecondaryColor(): Color = LightSecondaryOnBright

internal fun lightWarningColor(): Color = LightWarningOnBright

@Composable
fun LightWakeScreen(
    progress: Float,
    alarm: Alarm?,
    modifier: Modifier = Modifier,
    remainingMillis: Long = 0L,
    onStopLight: (() -> Unit)? = null,
    onBackToAlarm: (() -> Unit)? = null,
    brightnessFailed: Boolean = false,
) {
    val background = lightBackgroundColor(progress)
    val content = lightContentColor()
    val secondary = lightSecondaryColor()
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
            if (brightnessFailed) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.light_wake_brightness_failed),
                    color = lightWarningColor(),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (onBackToAlarm != null) {
                Spacer(modifier = Modifier.height(24.dp))
                OneWakeSecondaryButton(
                    text = stringResource(R.string.light_wake_back_to_alarm),
                    onClick = onBackToAlarm,
                    contentColor = content,
                    borderColor = secondary,
                )
            }
            if (onStopLight != null) {
                Spacer(modifier = Modifier.height(16.dp))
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
    return stringResource(R.string.light_wake_remaining, LightRamp.remainingMinutes(remainingMillis))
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
