// [INPUT]: 依赖 Compose Foundation/Material3/animation、ui/theme 的 OneWakeTheme 与 OneWakeMotion、drawWithContent 与 derivedStateOf
// [OUTPUT]: 提供 OneWakeChip（视觉高 40dp、热区 48dp，选中实心 #3A2F20 + 琥珀字 / 未选中描边 + 文字次色，150ms 过渡）、OneWakeStatusChip（视觉高 40dp、无描边状态芯片）、OneWakeChipRow（横向滚动 + 右侧渐隐，间距 12dp）与 OneWakeChipSpacing = 12dp
// [POS]: ui/components 的芯片组件（10-设计改版规格 §3 与 §15.2）。选中态与开关 ON 共用琥珀选中语言；状态芯片按传入语义色显示，不使用描边。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.liyifan.onewake.ui.theme.OneWakeMotion
import com.liyifan.onewake.ui.theme.OneWakeTheme
import com.liyifan.onewake.ui.theme.rememberReducedMotion

val OneWakeChipSpacing = 12.dp
internal const val CHIP_VISUAL_TAG = "onewake_chip_visual"

@Composable
fun OneWakeChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = OneWakeTheme.colors
    val reducedMotion = rememberReducedMotion()
    val durationMillis = if (reducedMotion) 0 else OneWakeMotion.TOGGLE_MILLIS
    val containerColor by animateColorAsState(
        targetValue = if (selected) colors.selectionContainer else Color.Transparent,
        animationSpec = tween(durationMillis = durationMillis, easing = OneWakeMotion.StandardEasing),
        label = "chipContainer",
    )
    val contentColor by animateColorAsState(
        targetValue = when {
            !enabled -> colors.textTertiary
            selected -> colors.onSelectionContainer
            else -> colors.textSecondary
        },
        animationSpec = tween(durationMillis = durationMillis, easing = OneWakeMotion.StandardEasing),
        label = "chipContent",
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) Color.Transparent else colors.surfaceBorder,
        animationSpec = tween(durationMillis = durationMillis, easing = OneWakeMotion.StandardEasing),
        label = "chipBorder",
    )
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .sizeIn(minWidth = MIN_TOUCH_TARGET, minHeight = MIN_TOUCH_TARGET)
            .widthIn(min = MIN_TOUCH_TARGET)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Tab,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .height(CHIP_VISUAL_HEIGHT)
                .testTag(CHIP_VISUAL_TAG),
            shape = CircleShape,
            color = containerColor,
            border = BorderStroke(CHIP_BORDER_WIDTH, borderColor),
        ) {
            Box(
                modifier = Modifier.padding(horizontal = CHIP_HORIZONTAL_PADDING),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = text,
                    color = contentColor,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
fun OneWakeStatusChip(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .height(CHIP_VISUAL_HEIGHT)
            .testTag(CHIP_VISUAL_TAG),
        shape = CircleShape,
        color = OneWakeTheme.colors.surfaceControl,
    ) {
        Box(
            modifier = Modifier.padding(horizontal = CHIP_HORIZONTAL_PADDING),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                color = color,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
fun OneWakeChipRow(
    modifier: Modifier = Modifier,
    fadeColor: Color = OneWakeTheme.colors.surfaceBackground,
    content: @Composable RowScope.() -> Unit,
) {
    val scrollState = rememberScrollState()
    val canScrollForward by remember { derivedStateOf { scrollState.canScrollForward } }
    Box(
        modifier = modifier.drawWithContent {
            drawContent()
            if (canScrollForward) {
                val fadeWidth = CHIP_FADE_WIDTH.toPx()
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, fadeColor),
                        startX = size.width - fadeWidth,
                        endX = size.width,
                    ),
                    topLeft = Offset(size.width - fadeWidth, 0f),
                    size = Size(fadeWidth, size.height),
                )
            }
        },
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(scrollState)
                .padding(end = CHIP_FADE_WIDTH),
            horizontalArrangement = Arrangement.spacedBy(OneWakeChipSpacing),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

private val MIN_TOUCH_TARGET = 48.dp
internal val CHIP_VISUAL_HEIGHT = 40.dp
private val CHIP_HORIZONTAL_PADDING = 14.dp
private val CHIP_BORDER_WIDTH = 1.dp

private val CHIP_FADE_WIDTH = 24.dp
