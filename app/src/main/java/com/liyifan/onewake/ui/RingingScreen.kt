// [INPUT]: 依赖 Compose Foundation/Material3、ui.semantics、ui.graphics.Color/luminance、R.string、R.drawable 图标、core 包 Alarm/OutputChannel/ConfirmPolicy、LightWakeScreen 的配色函数、OneWakeHoldPress 长按时序、OneWakeButtons、AlarmSummaryText.repeatSummary 与 ui/theme 语义色
// [OUTPUT]: 提供 RingingScreen（安全状态三级同位置同字号：耳机安全色+耳机图标、震动文字次色+震动图标、兜底警戒色+喇叭图标+已外放秒数，兜底时状态呼吸；多闹钟同时响铃时合并列出附加闹钟与长按 1 秒「全部确认」）、RingingScreenBackground 与 ringingBackdropColor（独立背景层不参与转场淡入）、RingingAlarmSummary、WakeConfirmButton（实心琥珀圆+深色字，圆形边界对页底 ≥3:1，长按 1 秒线性进度环，语义与触摸共用门槛）、动作区三档（主「我醒了」、次「再睡 N 分钟（剩 M 次）」、危险「停用这个闹钟」二次确认）、备注与重复规则上下文，亮暗共享同一信息结构
// [POS]: ui 包的响铃页纯展示组件。RingActivity 渲染它；ringingPalette 是暗/亮两套配色的唯一来源，供主题对比度测试引用；光唤醒开启时以 lightProgress 延续浅色渐亮背景；不能绕过 R6 长按门槛；兜底外放呼吸只在该通道循环；多闹钟合并展示以最早开始的会话为主闹钟。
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liyifan.onewake.R
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.core.rules.ConfirmPolicy
import com.liyifan.onewake.ui.components.HoldPressTimerEffect
import com.liyifan.onewake.ui.components.OneWakeDangerButton
import com.liyifan.onewake.ui.components.OneWakeDangerConfirm
import com.liyifan.onewake.ui.components.OneWakeHoldButton
import com.liyifan.onewake.ui.components.OneWakeSecondaryButton
import com.liyifan.onewake.ui.components.holdPressGesture
import com.liyifan.onewake.ui.components.rememberHoldPressState
import com.liyifan.onewake.ui.theme.OneWakeDefaultColors
import com.liyifan.onewake.ui.theme.OneWakeTheme
import com.liyifan.onewake.ui.theme.rememberFallbackBreathAlpha
import com.liyifan.onewake.ui.theme.rememberReducedMotion

data class RingingAlarmSummary(
    val alarm: Alarm,
    val channel: OutputChannel,
)

/** 响铃页背景层：亮色光唤醒背景或深色响铃底色，不参与转场透明度动画。 */
@Composable
fun RingingScreenBackground(
    lightProgress: Float?,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize().background(ringingPalette(lightProgress).background))
}

/** 响铃页背景色单一来源：光唤醒转场时背景层常驻并保持亮色。 */
fun ringingBackdropColor(lightProgress: Float?): Color = ringingPalette(lightProgress).background

@Composable
fun RingingScreen(
    alarm: Alarm?,
    channel: OutputChannel,
    onConfirmed: () -> Unit,
    onDisarm: () -> Unit,
    modifier: Modifier = Modifier,
    headphoneDeviceName: String? = null,
    lightProgress: Float? = null,
    snoozeMinutes: Int = 0,
    snoozeRemaining: Int = 0,
    canSnooze: Boolean = false,
    onSnooze: (() -> Unit)? = null,
    speakerElapsedSeconds: Int = 0,
    additionalAlarms: List<RingingAlarmSummary> = emptyList(),
    onConfirmedAll: (() -> Unit)? = null,
) {
    val palette = ringingPalette(lightProgress)
    val status = ringingStatus(channel, palette)
    val statusSecondary = ringingStatusSecondary(
        channel = channel,
        headphoneDeviceName = headphoneDeviceName,
        speakerElapsedSeconds = speakerElapsedSeconds,
    )
    val breathAlpha = if (channel == OutputChannel.SPEAKER) rememberFallbackBreathAlpha() else 1f
    val snoozeUi = RingingSnoozeUi(
        minutes = snoozeMinutes,
        remaining = snoozeRemaining,
        canSnooze = canSnooze,
        onSnooze = onSnooze,
    )
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .safeDrawingPadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            RingingHeaderSection(alarm = alarm, palette = palette)
            Spacer(modifier = Modifier.height(12.dp))
            RingingStatusBlock(
                iconRes = status.iconRes,
                text = stringResource(status.textRes),
                color = status.color,
                secondaryText = statusSecondary,
                secondaryColor = palette.secondary,
                modifier = Modifier.graphicsLayer { alpha = breathAlpha },
            )
            Spacer(modifier = Modifier.height(24.dp))
            RingingActionsSection(
                palette = palette,
                onConfirmed = onConfirmed,
                onDisarm = onDisarm,
                snoozeUi = snoozeUi,
                additionalUi = AdditionalRingingUi(additionalAlarms, onConfirmedAll),
            )
        }
    }
}

@Composable
internal fun ringingAlarmSummaryLine(summary: RingingAlarmSummary): String {
    val time = formatAlarmTime(summary.alarm.hour, summary.alarm.minute)
    val label = summary.alarm.label.takeIf { it.isNotBlank() } ?: stringResource(R.string.ring_label_default)
    return "$time · $label · ${stringResource(ringingChannelTextRes(summary.channel))}"
}

private fun ringingChannelTextRes(channel: OutputChannel): Int = when (channel) {
    OutputChannel.HEADPHONE -> R.string.ring_text_headphone
    OutputChannel.VIBRATE -> R.string.ring_text_vibrate
    OutputChannel.SPEAKER -> R.string.ring_text_speaker
    OutputChannel.NONE -> R.string.ring_text_unknown
}

private data class RingingSnoozeUi(
    val minutes: Int,
    val remaining: Int,
    val canSnooze: Boolean,
    val onSnooze: (() -> Unit)?,
)

@Composable
private fun RingingHeaderSection(alarm: Alarm?, palette: RingingPalette) {
    Text(
        text = formatAlarmTimeOrPlaceholder(alarm),
        color = palette.onBackground,
        fontSize = 88.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
    )
    Text(
        text = alarm?.label?.takeIf { it.isNotBlank() } ?: stringResource(R.string.ring_label_default),
        color = palette.onBackground,
        style = MaterialTheme.typography.titleLarge,
    )
    if (alarm != null) {
        Text(
            text = repeatSummary(alarm),
            color = palette.secondary,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

private data class AdditionalRingingUi(
    val alarms: List<RingingAlarmSummary>,
    val onConfirmedAll: (() -> Unit)?,
)

@Composable
private fun RingingActionsSection(
    palette: RingingPalette,
    onConfirmed: () -> Unit,
    onDisarm: () -> Unit,
    snoozeUi: RingingSnoozeUi,
    additionalUi: AdditionalRingingUi,
) {
    val snoozeAction = snoozeUi.onSnooze
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        RingingConfirmControl(palette = palette, onConfirmed = onConfirmed)
        if (additionalUi.alarms.isNotEmpty()) {
            AdditionalRingingSection(palette = palette, additionalUi = additionalUi)
        }
        if (snoozeUi.canSnooze && snoozeAction != null && snoozeUi.minutes > 0) {
            OneWakeSecondaryButton(
                text = stringResource(R.string.ring_snooze_button, snoozeUi.minutes, snoozeUi.remaining),
                onClick = snoozeAction,
                contentColor = palette.onBackground,
                borderColor = palette.secondaryButtonBorder,
            )
        }
        OneWakeDangerButton(
            text = stringResource(R.string.action_disarm_and_disable),
            confirm = OneWakeDangerConfirm(
                title = stringResource(R.string.ring_disarm_confirm_title),
                text = stringResource(R.string.ring_disarm_confirm_text),
                confirmLabel = stringResource(R.string.ring_disarm_confirm_ok),
                dismissLabel = stringResource(R.string.ring_disarm_confirm_cancel),
            ),
            onConfirmed = onDisarm,
            buttonColor = palette.dangerButton,
        )
    }
}

@Composable
private fun RingingConfirmControl(palette: RingingPalette, onConfirmed: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        WakeConfirmButton(
            onConfirmed = onConfirmed,
            fillColor = palette.confirmFill,
            textColor = palette.confirmText,
            boundaryColor = palette.confirmBoundary,
            ringTrackColor = palette.ringTrack,
            ringProgressColor = palette.ringProgress,
        )
        Text(
            text = stringResource(R.string.ring_confirm_hint),
            color = palette.secondary,
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

@Composable
private fun AdditionalRingingSection(palette: RingingPalette, additionalUi: AdditionalRingingUi) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.ring_also_ringing_title, additionalUi.alarms.size),
            color = palette.onBackground,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Medium,
        )
        additionalUi.alarms.forEach { summary ->
            Text(
                text = ringingAlarmSummaryLine(summary),
                color = palette.secondary,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
        }
        if (additionalUi.onConfirmedAll != null) {
            OneWakeHoldButton(
                text = stringResource(R.string.action_confirm_all),
                onConfirmed = additionalUi.onConfirmedAll,
                contentColor = palette.onBackground,
                borderColor = palette.secondaryButtonBorder,
            )
        }
    }
}

@Composable
private fun RingingStatusBlock(
    iconRes: Int?,
    text: String,
    color: Color,
    secondaryText: String?,
    secondaryColor: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (iconRes != null) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(STATUS_ICON_SIZE),
                )
            }
            Text(
                text = text,
                color = color,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
            )
        }
        Box(
            modifier = Modifier.height(STATUS_SECONDARY_HEIGHT),
            contentAlignment = Alignment.Center,
        ) {
            if (secondaryText != null) {
                Text(
                    text = secondaryText,
                    color = secondaryColor,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
fun WakeConfirmButton(
    onConfirmed: () -> Unit,
    modifier: Modifier = Modifier,
    holdMillis: Long = ConfirmPolicy.REQUIRED_HOLD_MILLIS,
    buttonSize: Dp = CONFIRM_BUTTON_SIZE,
    fillColor: Color = OneWakeTheme.colors.brand,
    textColor: Color = OneWakeTheme.colors.onBrand,
    boundaryColor: Color = OneWakeTheme.colors.brand,
    ringTrackColor: Color = OneWakeTheme.colors.textTertiary,
    ringProgressColor: Color = OneWakeTheme.colors.brand,
) {
    val holdState = rememberHoldPressState()
    val reducedMotion = rememberReducedMotion()
    val confirmLabel = stringResource(R.string.action_confirm)
    HoldPressTimerEffect(
        state = holdState,
        holdMillis = holdMillis,
        onCompleted = onConfirmed,
    )
    val visualProgress = if (reducedMotion) {
        if (holdState.pressed) 1f else 0f
    } else {
        holdState.progress
    }
    Box(
        modifier = modifier
            .size(buttonSize)
            .clip(CircleShape)
            .semantics {
                role = Role.Button
                contentDescription = confirmLabel
                onClick(label = confirmLabel) {
                    holdState.begin()
                    true
                }
            }
            .holdPressGesture(
                onPressStart = holdState::begin,
                onPressEnd = holdState::cancel,
            ),
        contentAlignment = Alignment.Center,
    ) {
        ConfirmButtonVisual(
            progress = visualProgress,
            label = confirmLabel,
            colors = WakeConfirmColors(
                fill = fillColor,
                text = textColor,
                boundary = boundaryColor,
                ringTrack = ringTrackColor,
                ringProgress = ringProgressColor,
            ),
        )
    }
}

private data class WakeConfirmColors(
    val fill: Color,
    val text: Color,
    val boundary: Color,
    val ringTrack: Color,
    val ringProgress: Color,
)

@Composable
private fun ConfirmButtonVisual(
    progress: Float,
    label: String,
    colors: WakeConfirmColors,
) {
    Box(contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val ringStroke = WAKE_RING_STROKE.toPx()
            val ringGap = WAKE_RING_GAP.toPx()
            val boundaryWidth = CONFIRM_BOUNDARY_WIDTH.toPx()
            val center = Offset(size.width / 2f, size.height / 2f)
            val ringRadius = size.minDimension / 2f - ringStroke / 2f
            val fillRadius = ringRadius - ringStroke / 2f - ringGap - boundaryWidth / 2f
            drawCircle(color = colors.fill, radius = fillRadius, center = center)
            drawCircle(
                color = colors.boundary,
                radius = fillRadius,
                center = center,
                style = Stroke(width = boundaryWidth),
            )
            drawCircle(
                color = colors.ringTrack,
                radius = ringRadius,
                center = center,
                style = Stroke(width = ringStroke),
            )
            if (progress > 0f) {
                drawArc(
                    color = colors.ringProgress,
                    startAngle = START_ANGLE,
                    sweepAngle = FULL_CIRCLE_DEGREES * progress,
                    useCenter = false,
                    topLeft = Offset(center.x - ringRadius, center.y - ringRadius),
                    size = Size(ringRadius * 2f, ringRadius * 2f),
                    style = Stroke(width = ringStroke, cap = StrokeCap.Round),
                )
            }
        }
        Text(
            text = label,
            color = colors.text,
            fontSize = 28.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

private data class RingingStatus(
    val iconRes: Int?,
    val textRes: Int,
    val color: Color,
)

private fun ringingStatus(channel: OutputChannel, palette: RingingPalette): RingingStatus = when (channel) {
    OutputChannel.HEADPHONE -> RingingStatus(R.drawable.ic_headphone, R.string.ring_text_headphone, palette.safe)
    OutputChannel.VIBRATE -> RingingStatus(R.drawable.ic_vibrate, R.string.ring_text_vibrate, palette.vibrate)
    OutputChannel.SPEAKER -> RingingStatus(R.drawable.ic_speaker, R.string.ring_text_speaker, palette.warning)
    OutputChannel.NONE -> RingingStatus(null, R.string.ring_text_none, palette.secondary)
}

@Composable
private fun ringingStatusSecondary(
    channel: OutputChannel,
    headphoneDeviceName: String?,
    speakerElapsedSeconds: Int,
): String? = when (channel) {
    OutputChannel.HEADPHONE -> headphoneDeviceName?.takeIf { it.isNotBlank() }
    OutputChannel.SPEAKER -> stringResource(R.string.ring_text_speaker_elapsed, speakerElapsedSeconds)
    OutputChannel.VIBRATE, OutputChannel.NONE -> null
}

internal data class RingingPalette(
    val background: Color,
    val onBackground: Color,
    val secondary: Color,
    val confirmFill: Color,
    val confirmText: Color,
    val confirmBoundary: Color,
    val ringTrack: Color,
    val ringProgress: Color,
    val safe: Color,
    val warning: Color,
    val vibrate: Color,
    val secondaryButtonBorder: Color,
    val dangerButton: Color,
)

internal fun ringingPalette(lightProgress: Float?): RingingPalette {
    if (lightProgress == null) {
        val colors = OneWakeDefaultColors
        return RingingPalette(
            background = colors.surfaceBackground,
            onBackground = colors.textPrimary,
            secondary = colors.textSecondary,
            confirmFill = colors.brand,
            confirmText = colors.onBrand,
            confirmBoundary = colors.brand,
            ringTrack = colors.textTertiary,
            ringProgress = colors.brand,
            safe = colors.safe,
            warning = colors.warning,
            vibrate = colors.textSecondary,
            secondaryButtonBorder = colors.surfaceBorder,
            dangerButton = colors.warning,
        )
    }
    val background = lightBackgroundColor(lightProgress)
    val bright = isBrightLightBackground(lightProgress)
    val onBackground = lightContentColor()
    val secondary = lightSecondaryColor()
    return RingingPalette(
        background = background,
        onBackground = onBackground,
        secondary = secondary,
        confirmFill = OneWakeDefaultColors.brand,
        confirmText = OneWakeDefaultColors.onBrand,
        confirmBoundary = onBackground,
        ringTrack = if (bright) RING_TRACK_ON_LIGHT else OneWakeDefaultColors.textTertiary,
        ringProgress = onBackground,
        safe = if (bright) SAFE_ON_LIGHT else OneWakeDefaultColors.safe,
        warning = if (bright) WARNING_ON_LIGHT else OneWakeDefaultColors.warning,
        vibrate = secondary,
        secondaryButtonBorder = if (bright) SECONDARY_ON_LIGHT else OneWakeDefaultColors.surfaceBorder,
        dangerButton = if (bright) WARNING_ON_LIGHT else OneWakeDefaultColors.warning,
    )
}

private val CONFIRM_BUTTON_SIZE = 200.dp
private val CONFIRM_BOUNDARY_WIDTH = 4.dp
private val WAKE_RING_STROKE = 8.dp
private val WAKE_RING_GAP = 4.dp
private val STATUS_ICON_SIZE = 22.dp
private val STATUS_SECONDARY_HEIGHT = 24.dp
private val SAFE_ON_LIGHT = Color(0xFF256B42)
private val WARNING_ON_LIGHT = Color(0xFFB23A22)
private val SECONDARY_ON_LIGHT = Color(0xFF5A4735)
private val RING_TRACK_ON_LIGHT = Color(0xFF9C876D)
private const val START_ANGLE = -90f
private const val FULL_CIRCLE_DEGREES = 360f
