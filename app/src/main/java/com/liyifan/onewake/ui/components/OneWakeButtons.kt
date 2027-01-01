// [INPUT]: 依赖 Compose Foundation/Material3/gestures/pointerInput、ui/theme 的 OneWakeTheme 与 oneWakePressScale、Compose runtime 状态、core 包 ConfirmPolicy 与 HoldPressState 长按时序
// [OUTPUT]: 提供按钮四档组件：OneWakePrimaryButton（实心琥珀，默认视觉高 56dp、可缩至 40dp，热区仍 ≥48dp；胶囊带 BUTTON_CAPSULE_TAG 供实测）、OneWakeSecondaryButton（描边 48dp，可传入亮底配色）、OneWakeTextButton（无描边无填充的文字按钮，文字次色，最低权重，48dp 热区）、OneWakeDangerButton（警戒色描边 48dp，可传亮底触发色，始终经 OneWakeDangerConfirm 二次确认对话框；确认按钮为危险描边、取消为次按钮描边）、OneWakeHoldButton（描边长按 1 秒确认，语义与触摸共用门槛，用于「全部确认」）
// [POS]: ui/components 的唯一可点动作实现（10-设计改版规格 §15.1 C 与 §18.1）。裸文字不做动作，最低权重动作用 OneWakeTextButton；所有按钮统一 48dp 最小热区，按压反馈 100ms scale 0.98；危险动作与长按确认动作都必须过确认门槛后才调用回调。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liyifan.onewake.core.rules.ConfirmPolicy
import com.liyifan.onewake.ui.theme.OneWakeTheme
import com.liyifan.onewake.ui.theme.oneWakePressScale

@Composable
fun OneWakePrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Dp = PRIMARY_BUTTON_HEIGHT,
) {
    val colors = OneWakeTheme.colors
    OneWakeActionButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        style = ActionButtonStyle(
            containerColor = if (enabled) colors.brand else colors.surfaceControl,
            contentColor = if (enabled) colors.onBrand else colors.textTertiary,
            borderColor = null,
            height = height,
            horizontalPadding = BUTTON_HORIZONTAL_PADDING,
            fontWeight = FontWeight.Bold,
        ),
    )
}

@Composable
fun OneWakeSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentColor: Color = OneWakeTheme.colors.textPrimary,
    borderColor: Color = OneWakeTheme.colors.surfaceBorder,
) {
    val colors = OneWakeTheme.colors
    OneWakeActionButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        style = ActionButtonStyle(
            containerColor = Color.Transparent,
            contentColor = if (enabled) contentColor else colors.textTertiary,
            borderColor = if (enabled) borderColor else colors.surfaceBorder,
            height = SECONDARY_BUTTON_HEIGHT,
            horizontalPadding = BUTTON_HORIZONTAL_PADDING,
        ),
    )
}

data class OneWakeDangerConfirm(
    val title: String,
    val text: String,
    val confirmLabel: String,
    val dismissLabel: String,
)

@Composable
fun OneWakeTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = OneWakeTheme.colors
    OneWakeActionButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        style = ActionButtonStyle(
            containerColor = Color.Transparent,
            contentColor = if (enabled) colors.textSecondary else colors.textTertiary,
            borderColor = null,
            height = SECONDARY_BUTTON_HEIGHT,
            horizontalPadding = TEXT_BUTTON_HORIZONTAL_PADDING,
        ),
    )
}

@Composable
fun OneWakeDangerButton(
    text: String,
    confirm: OneWakeDangerConfirm,
    onConfirmed: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    buttonColor: Color = OneWakeTheme.colors.warning,
) {
    var showConfirm by remember { mutableStateOf(false) }
    val colors = OneWakeTheme.colors
    OneWakeActionButton(
        text = text,
        onClick = { showConfirm = true },
        modifier = modifier,
        enabled = enabled,
        style = ActionButtonStyle(
            containerColor = Color.Transparent,
            contentColor = if (enabled) buttonColor else colors.textTertiary,
            borderColor = if (enabled) buttonColor else colors.surfaceBorder,
            height = SECONDARY_BUTTON_HEIGHT,
            horizontalPadding = BUTTON_HORIZONTAL_PADDING,
        ),
    )
    if (showConfirm) {
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            title = { Text(text = confirm.title) },
            text = { Text(text = confirm.text) },
            confirmButton = {
                OneWakeActionButton(
                    text = confirm.confirmLabel,
                    onClick = {
                        showConfirm = false
                        onConfirmed()
                    },
                    style = ActionButtonStyle(
                        containerColor = Color.Transparent,
                        contentColor = colors.warning,
                        borderColor = colors.warning,
                        height = SECONDARY_BUTTON_HEIGHT,
                        horizontalPadding = BUTTON_HORIZONTAL_PADDING,
                    ),
                )
            },
            dismissButton = {
                OneWakeActionButton(
                    text = confirm.dismissLabel,
                    onClick = { showConfirm = false },
                    style = ActionButtonStyle(
                        containerColor = Color.Transparent,
                        contentColor = colors.textPrimary,
                        borderColor = colors.surfaceBorder,
                        height = SECONDARY_BUTTON_HEIGHT,
                        horizontalPadding = BUTTON_HORIZONTAL_PADDING,
                    ),
                )
            },
        )
    }
}

@Composable
fun OneWakeHoldButton(
    text: String,
    onConfirmed: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    holdMillis: Long = ConfirmPolicy.REQUIRED_HOLD_MILLIS,
    contentColor: Color = OneWakeTheme.colors.textPrimary,
    borderColor: Color = OneWakeTheme.colors.surfaceBorder,
) {
    val holdState = rememberHoldPressState()
    val interactionSource = remember { MutableInteractionSource() }
    HoldPressTimerEffect(state = holdState, holdMillis = holdMillis, onCompleted = onConfirmed)
    val gestureModifier = if (enabled) {
        Modifier.holdPressGesture(onPressStart = holdState::begin, onPressEnd = holdState::cancel)
    } else {
        Modifier
    }
    Box(
        modifier = modifier
            .height(MIN_TOUCH_TARGET)
            .widthIn(min = MIN_TOUCH_TARGET)
            .oneWakePressScale(interactionSource = interactionSource, enabled = enabled)
            .semantics {
                role = Role.Button
                contentDescription = text
                onClick(label = text) {
                    if (enabled) {
                        holdState.begin()
                    }
                    true
                }
            }
            .then(gestureModifier),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .height(SECONDARY_BUTTON_HEIGHT)
                .testTag(BUTTON_CAPSULE_TAG)
                .clip(CircleShape)
                .background(contentColor.copy(alpha = HOLD_PROGRESS_ALPHA * holdState.progress))
                .border(BorderStroke(BUTTON_BORDER_WIDTH, if (enabled) borderColor else OneWakeTheme.colors.surfaceBorder), CircleShape)
                .padding(horizontal = BUTTON_HORIZONTAL_PADDING),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                color = if (enabled) contentColor else OneWakeTheme.colors.textTertiary,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private data class ActionButtonStyle(
    val containerColor: Color,
    val contentColor: Color,
    val borderColor: Color?,
    val height: Dp,
    val horizontalPadding: Dp,
    val fontWeight: FontWeight = FontWeight.Medium,
)

@Composable
private fun OneWakeActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    style: ActionButtonStyle,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val touchHeight = maxOf(style.height, MIN_TOUCH_TARGET)
    Box(
        modifier = modifier
            .height(touchHeight)
            .widthIn(min = MIN_TOUCH_TARGET)
            .oneWakePressScale(interactionSource = interactionSource, enabled = enabled)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        var capsuleModifier = Modifier
            .height(style.height)
            .testTag(BUTTON_CAPSULE_TAG)
            .clip(CircleShape)
            .background(style.containerColor)
        if (style.borderColor != null) {
            capsuleModifier = capsuleModifier.border(BorderStroke(BUTTON_BORDER_WIDTH, style.borderColor), CircleShape)
        }
        Box(
            modifier = capsuleModifier.padding(horizontal = style.horizontalPadding),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                color = style.contentColor,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = style.fontWeight,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private val PRIMARY_BUTTON_HEIGHT = 56.dp
private val SECONDARY_BUTTON_HEIGHT = 48.dp
private val MIN_TOUCH_TARGET = 48.dp
private const val HOLD_PROGRESS_ALPHA = 0.18f

internal const val BUTTON_CAPSULE_TAG = "onewake_button_capsule"
private val BUTTON_HORIZONTAL_PADDING = 24.dp
private val TEXT_BUTTON_HORIZONTAL_PADDING = 12.dp
private val BUTTON_BORDER_WIDTH = 1.dp
