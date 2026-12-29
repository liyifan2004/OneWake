// [INPUT]: 依赖 Compose Foundation/Material3、ui/theme 的 OneWakeTheme、oneWakePressScale 与 Compose runtime
// [OUTPUT]: 提供 OneWakeCard（圆角 20dp、内边距 16dp、内容间距 12dp，可选点击按压缩放）与 OneWakeSectionTitle（分组标题 13sp 文字次色）
// [POS]: ui/components 的卡片与分组基础组件（10-设计改版规格 §3）。卡片统一卡片层颜色，可点击卡片复用 100ms scale 0.98 按压反馈。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liyifan.onewake.ui.theme.OneWakeTheme
import com.liyifan.onewake.ui.theme.oneWakePressScale

@Composable
fun OneWakeCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(CARD_PADDING),
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(CARD_RADIUS)
    val interactionSource = remember { MutableInteractionSource() }
    var cardModifier = modifier
        .fillMaxWidth()
        .clip(shape)
        .background(OneWakeTheme.colors.surfaceCard)
    if (onClick != null) {
        cardModifier = cardModifier
            .oneWakePressScale(interactionSource = interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
    }
    Column(
        modifier = cardModifier.padding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(CARD_CONTENT_SPACING),
        content = content,
    )
}

@Composable
fun OneWakeSectionTitle(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = OneWakeTheme.colors.textSecondary,
) {
    Text(
        text = text,
        color = color,
        fontSize = SECTION_TITLE_FONT_SIZE,
        fontWeight = FontWeight.Bold,
        style = MaterialTheme.typography.labelLarge,
        modifier = modifier,
    )
}

private val CARD_RADIUS = 20.dp
private val CARD_PADDING = 16.dp
private val CARD_CONTENT_SPACING = 12.dp
private val SECTION_TITLE_FONT_SIZE = 13.sp
