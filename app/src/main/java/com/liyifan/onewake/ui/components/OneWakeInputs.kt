// [INPUT]: 依赖 Compose Foundation/Material3/animation、ui/theme 的 OneWakeTheme/OneWakeMotion/rememberReducedMotion、pointerInput 手势与语义 API
// [OUTPUT]: 提供 OneWakeSlider（去刻度点、4dp 轨道、24dp 圆形 thumb、当前值显示在右侧标签，禁用态整条置灰）、OneWakeSwitch（视觉 52x32、触控热区 52x48、150ms 过渡；ON 为选中态琥珀轨 + 深色球，OFF 轨 #3A3530 + 球 #A39B90，禁用态置灰；导出 switchTrackColor/switchThumbColor 纯函数）与 OneWakeTextField（无描边填充式输入框，可传入容器色以适配卡片内）
// [POS]: ui/components 的表单控件（10-设计改版规格 §3 与 §15.1 D）。滑杆最小位置保持品牌色 thumb 避免看似禁用；开关 ON 与芯片选中态共用琥珀语言，OFF 不再使用禁用色 #6F675E；开关与输入框遵守 48dp 热区与语义角色。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.liyifan.onewake.ui.theme.OneWakeColors
import com.liyifan.onewake.ui.theme.OneWakeMotion
import com.liyifan.onewake.ui.theme.OneWakeTheme
import com.liyifan.onewake.ui.theme.rememberReducedMotion
import kotlin.math.roundToInt

@Composable
fun OneWakeSlider(
    title: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    step: Float = 0f,
    contentDescription: String? = null,
) {
    val clampedValue = value.coerceIn(valueRange.start, valueRange.endInclusive)
    val steps = sliderSteps(valueRange, step)
    Column(modifier = modifier.fillMaxWidth()) {
        SliderHeader(title = title, valueText = valueText, enabled = enabled)
        SliderBody(
            SliderBodyState(
                value = clampedValue,
                valueRange = valueRange,
                step = step,
                steps = steps,
                enabled = enabled,
                contentDescription = contentDescription,
                onValueChange = onValueChange,
            ),
        )
    }
}

@Composable
private fun SliderHeader(title: String, valueText: String, enabled: Boolean) {
    val colors = OneWakeTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            color = if (enabled) colors.textPrimary else colors.textTertiary,
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            text = valueText,
            color = if (enabled) colors.textPrimary else colors.textTertiary,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
        )
    }
}

private data class SliderBodyState(
    val value: Float,
    val valueRange: ClosedFloatingPointRange<Float>,
    val step: Float,
    val steps: Int,
    val enabled: Boolean,
    val contentDescription: String?,
    val onValueChange: (Float) -> Unit,
)

@Composable
private fun SliderBody(state: SliderBodyState) {
    val value = state.value
    val valueRange = state.valueRange
    val step = state.step
    val steps = state.steps
    val enabled = state.enabled
    val contentDescription = state.contentDescription
    val onValueChange = state.onValueChange
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(SLIDER_TOUCH_HEIGHT)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(value, valueRange, steps)
                setProgress { target ->
                    currentOnValueChange(snapSliderValue(target, valueRange, step))
                    true
                }
                if (contentDescription != null) {
                    this.contentDescription = contentDescription
                }
                if (!enabled) {
                    disabled()
                }
            }
            .pointerInput(enabled, valueRange, step) {
                if (!enabled) {
                    return@pointerInput
                }
                val thumbRadius = SLIDER_THUMB_SIZE.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown()
                    currentOnValueChange(sliderValueAt(down.position.x, size.width.toFloat(), thumbRadius, valueRange, step))
                    down.consume()
                    var active = true
                    while (active) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        active = change != null && change.pressed
                        if (active && change != null) {
                            currentOnValueChange(
                                sliderValueAt(change.position.x, size.width.toFloat(), thumbRadius, valueRange, step),
                            )
                            change.consume()
                        }
                    }
                }
            },
    ) {
        SliderTrack(value = value, valueRange = valueRange, enabled = enabled)
    }
}

@Composable
private fun SliderTrack(value: Float, valueRange: ClosedFloatingPointRange<Float>, enabled: Boolean) {
    val colors = OneWakeTheme.colors
    Canvas(modifier = Modifier.fillMaxSize()) {
        val centerY = size.height / 2f
        val thumbRadius = SLIDER_THUMB_SIZE.toPx()
        val trackHeight = SLIDER_TRACK_HEIGHT.toPx()
        val startX = thumbRadius
        val endX = size.width - thumbRadius
        val fraction = sliderFraction(value, valueRange)
        val thumbX = startX + (endX - startX) * fraction
        val inactiveColor = if (enabled) colors.surfaceBorder else colors.surfaceControl
        val activeColor = if (enabled) colors.brand else colors.textTertiary
        drawLine(
            color = inactiveColor,
            start = Offset(startX, centerY),
            end = Offset(endX, centerY),
            strokeWidth = trackHeight,
            cap = StrokeCap.Round,
        )
        if (fraction > 0f) {
            drawLine(
                color = activeColor,
                start = Offset(startX, centerY),
                end = Offset(thumbX, centerY),
                strokeWidth = trackHeight,
                cap = StrokeCap.Round,
            )
        }
        drawCircle(
            color = activeColor,
            radius = thumbRadius,
            center = Offset(thumbX, centerY),
        )
    }
}

@Composable
fun OneWakeSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = OneWakeTheme.colors
    val reducedMotion = rememberReducedMotion()
    val progress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (reducedMotion) 0 else OneWakeMotion.TOGGLE_MILLIS,
            easing = OneWakeMotion.StandardEasing,
        ),
        label = "switchProgress",
    )
    Box(
        modifier = modifier
            .size(SWITCH_WIDTH, SWITCH_TOUCH_HEIGHT)
            .toggleable(
                value = checked,
                onValueChange = onCheckedChange,
                enabled = enabled,
                role = Role.Switch,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(SWITCH_WIDTH, SWITCH_HEIGHT)) {
            val trackColor = if (!enabled) {
                colors.surfaceControl
            } else {
                lerp(colors.surfaceBorder, colors.brand, progress)
            }
            drawRoundRect(
                color = trackColor,
                cornerRadius = CornerRadius(size.height / 2f),
                size = size,
            )
            val minRadius = SWITCH_MIN_THUMB_RADIUS.toPx()
            val maxRadius = SWITCH_MAX_THUMB_RADIUS.toPx()
            val thumbRadius = lerpFloat(minRadius, maxRadius, progress)
            val margin = SWITCH_MARGIN.toPx()
            val startCenterX = margin + minRadius
            val endCenterX = size.width - margin - maxRadius
            val centerX = lerpFloat(startCenterX, endCenterX, progress)
            val thumbColor = if (!enabled) {
                colors.textTertiary
            } else {
                lerp(colors.textSecondary, colors.onBrand, progress)
            }
            drawCircle(
                color = thumbColor,
                radius = thumbRadius,
                center = Offset(centerX, size.height / 2f),
            )
        }
    }
}

@Composable
fun OneWakeTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    containerColor: Color = OneWakeTheme.colors.surfaceCard,
) {
    val colors = OneWakeTheme.colors
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FIELD_LABEL_SPACING)) {
        if (label != null) {
            Text(
                text = label,
                color = colors.textSecondary,
                style = MaterialTheme.typography.labelLarge,
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = singleLine,
            textStyle = MaterialTheme.typography.bodyLarge.copy(
                color = if (enabled) colors.textPrimary else colors.textTertiary,
            ),
            cursorBrush = SolidColor(colors.brand),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = FIELD_MIN_HEIGHT)
                .clip(RoundedCornerShape(FIELD_RADIUS))
                .background(containerColor)
                .padding(horizontal = FIELD_HORIZONTAL_PADDING),
            decorationBox = { innerTextField ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = FIELD_MIN_HEIGHT),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (value.isEmpty() && placeholder != null) {
                        Text(
                            text = placeholder,
                            color = colors.textTertiary,
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    innerTextField()
                }
            },
        )
    }
}

private fun lerpFloat(start: Float, stop: Float, fraction: Float): Float = start + (stop - start) * fraction

internal fun switchTrackColor(checked: Boolean, enabled: Boolean, colors: OneWakeColors): Color = when {
    !enabled -> colors.surfaceControl
    checked -> colors.brand
    else -> colors.surfaceBorder
}

internal fun switchThumbColor(checked: Boolean, enabled: Boolean, colors: OneWakeColors): Color = when {
    !enabled -> colors.textTertiary
    checked -> colors.onBrand
    else -> colors.textSecondary
}

private fun sliderSteps(range: ClosedFloatingPointRange<Float>, step: Float): Int {
    if (step <= 0f) {
        return 0
    }
    return ((range.endInclusive - range.start) / step).roundToInt().coerceAtLeast(1) - 1
}

private fun sliderFraction(value: Float, range: ClosedFloatingPointRange<Float>): Float {
    val span = range.endInclusive - range.start
    if (span <= 0f) {
        return 0f
    }
    return ((value - range.start) / span).coerceIn(0f, 1f)
}

private fun sliderValueAt(
    x: Float,
    width: Float,
    thumbRadius: Float,
    range: ClosedFloatingPointRange<Float>,
    step: Float,
): Float {
    val startX = thumbRadius
    val endX = (width - thumbRadius).coerceAtLeast(startX)
    val fraction = if (endX > startX) ((x - startX) / (endX - startX)).coerceIn(0f, 1f) else 0f
    val raw = range.start + fraction * (range.endInclusive - range.start)
    return snapSliderValue(raw, range, step)
}

private fun snapSliderValue(
    raw: Float,
    range: ClosedFloatingPointRange<Float>,
    step: Float,
): Float {
    val clamped = raw.coerceIn(range.start, range.endInclusive)
    if (step <= 0f) {
        return clamped
    }
    val stepsCount = ((clamped - range.start) / step).roundToInt()
    return (range.start + stepsCount * step).coerceIn(range.start, range.endInclusive)
}

private val SLIDER_TOUCH_HEIGHT = 48.dp
private val SLIDER_TRACK_HEIGHT = 4.dp
private val SLIDER_THUMB_SIZE = 12.dp
private val SWITCH_WIDTH = 52.dp
private val SWITCH_HEIGHT = 32.dp
private val SWITCH_TOUCH_HEIGHT = 48.dp
private val SWITCH_MIN_THUMB_RADIUS = 8.dp
private val SWITCH_MAX_THUMB_RADIUS = 12.dp
private val SWITCH_MARGIN = 4.dp
private val FIELD_MIN_HEIGHT = 56.dp
private val FIELD_RADIUS = 16.dp
private val FIELD_HORIZONTAL_PADDING = 16.dp
private val FIELD_LABEL_SPACING = 6.dp
