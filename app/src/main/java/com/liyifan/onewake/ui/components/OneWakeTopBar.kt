// [INPUT]: 依赖 Compose Foundation/Canvas、androidx.compose.material3.Icon、androidx.compose.ui.res.painterResource、ui/theme 的 OneWakeTheme 与 OneWakePrimaryButton
// [OUTPUT]: 提供 OneWakeTopBar（返回箭头图标 + 标题 + 右侧最多一个动作，动作可为 40dp 主按钮、48dp 图标按钮或调用方提供的自定义动作内容）
// [POS]: ui/components 的顶栏组件（10-设计改版规格 §3 与 §15.1 C）。返回按钮与图标动作热区均为 48dp；非图标动作统一渲染为主按钮（保存 = 实心琥珀 40dp，热区 48dp），右侧动作通过单个 OneWakeTopBarAction 限制最多一个。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.liyifan.onewake.ui.theme.OneWakeTheme

@Composable
fun OneWakeTopBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    action: OneWakeTopBarAction? = null,
    backContentDescription: String = DEFAULT_BACK_DESCRIPTION,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    val colors = OneWakeTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = TOP_BAR_MIN_HEIGHT)
            .padding(start = if (onBack == null) TOP_BAR_SIDE_PADDING else 0.dp, end = TOP_BAR_END_PADDING),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            BackArrowButton(onClick = onBack, contentDescription = backContentDescription)
        }
        Text(
            text = title,
            color = colors.textPrimary,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        if (trailingContent != null) {
            trailingContent()
        } else if (action != null) {
            if (action.iconRes != null) {
                TopBarIconAction(action = action)
            } else {
                OneWakePrimaryButton(
                    text = action.label,
                    onClick = action.onClick,
                    height = TOP_BAR_PRIMARY_HEIGHT,
                )
            }
        }
    }
}

@Composable
private fun TopBarIconAction(action: OneWakeTopBarAction) {
    val interactionSource = remember { MutableInteractionSource() }
    val iconRes = action.iconRes ?: return
    Box(
        modifier = Modifier
            .size(MIN_TOUCH_TARGET)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = action.onClick,
            )
            .semantics { contentDescription = action.label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = OneWakeTheme.colors.textPrimary,
            modifier = Modifier.size(ACTION_ICON_SIZE),
        )
    }
}

@Composable
private fun BackArrowButton(onClick: () -> Unit, contentDescription: String) {
    val interactionSource = remember { MutableInteractionSource() }
    val color = OneWakeTheme.colors.textPrimary
    Box(
        modifier = Modifier
            .size(MIN_TOUCH_TARGET)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(BACK_ICON_SIZE)) {
            val strokeWidth = size.minDimension * BACK_ICON_STROKE_FRACTION
            val centerY = size.height / 2f
            val leftX = size.width * BACK_ICON_LEFT_FRACTION
            val rightX = size.width * BACK_ICON_RIGHT_FRACTION
            val tipHalfHeight = size.height * BACK_ICON_TIP_FRACTION
            drawLine(
                color = color,
                start = Offset(leftX, centerY),
                end = Offset(rightX, centerY),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = color,
                start = Offset(leftX + size.width * BACK_ICON_HEAD_FRACTION, centerY - tipHalfHeight),
                end = Offset(leftX, centerY),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = color,
                start = Offset(leftX + size.width * BACK_ICON_HEAD_FRACTION, centerY + tipHalfHeight),
                end = Offset(leftX, centerY),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round,
            )
        }
    }
}

private const val DEFAULT_BACK_DESCRIPTION = "返回"
private const val BACK_ICON_STROKE_FRACTION = 2f / 24f
private const val BACK_ICON_LEFT_FRACTION = 4f / 24f
private const val BACK_ICON_RIGHT_FRACTION = 20f / 24f
private const val BACK_ICON_HEAD_FRACTION = 6f / 24f
private const val BACK_ICON_TIP_FRACTION = 6f / 24f
private val MIN_TOUCH_TARGET = 48.dp
private val TOP_BAR_MIN_HEIGHT = 56.dp
private val TOP_BAR_SIDE_PADDING = 16.dp
private val TOP_BAR_END_PADDING = 8.dp
private val BACK_ICON_SIZE = 24.dp
private val ACTION_ICON_SIZE = 24.dp
private val TOP_BAR_PRIMARY_HEIGHT = 40.dp
