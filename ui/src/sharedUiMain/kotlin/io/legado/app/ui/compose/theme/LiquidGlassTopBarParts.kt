package io.legado.app.ui.compose.theme

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/**
 * 液态玻璃顶栏用的独立圆形玻璃按钮 (44dp 触控)。
 * 玻璃参数与悬浮底栏胶囊一致, 按压缩放由 [liquidGlassButton] 统一处理 (放大而非缩小)。
 */
@Composable
fun LiquidGlassIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val cfg = GlassConfigStore.config.button
    if (LocalEInk.current) {
        Box(
            modifier = modifier
                .size(cfg.iconButtonSizeDp.dp)
                .clickable(role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
            content = content,
        )
        return
    }
    Box(
        modifier = modifier
            .size(cfg.iconButtonSizeDp.dp)
            .liquidGlassButton(shape = CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/**
 * 液态玻璃顶栏的独立胶囊选项 (tab): 每个 tab 一枚中性玻璃胶囊,
 * 按压缩放由 [liquidGlassButton] 统一处理 (触摸/长按放大)。
 */
@Composable
fun LiquidGlassCapsule(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val cfg = GlassConfigStore.config.button
    if (LocalEInk.current) {
        val clickModifier = if (onLongClick != null) {
            Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)
        } else {
            Modifier.clickable(onClick = onClick)
        }
        Box(
            modifier = modifier
                .heightIn(min = cfg.capsuleMinHeightDp.dp)
                .then(clickModifier)
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center,
            content = content,
        )
        return
    }
    val clickModifier = if (onLongClick != null) {
        Modifier.combinedClickable(
            interactionSource = interaction,
            indication = LocalIndication.current,
            onClick = onClick,
            onLongClick = onLongClick,
        )
    } else {
        Modifier.clickable(
            interactionSource = interaction,
            indication = LocalIndication.current,
            role = Role.Tab,
            onClick = onClick,
        )
    }
    Box(
        modifier = modifier
            .heightIn(min = cfg.capsuleMinHeightDp.dp)
            .liquidGlassButton(shape = RoundedCornerShape(percent = 50))
            .then(clickModifier)
            .padding(horizontal = cfg.capsuleHorizontalPaddingDp.dp),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/**
 * 顶栏右侧动作组: 包成独立中性玻璃胶囊 (单个动作时自然成圆片, 多个动作时成胶囊),
 * 空动作不绘制玻璃。按压时整组按 [liquidGlassButton] 统一规则放大回弹。
 */
@Composable
fun LiquidGlassTopBarActions(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    if (LocalEInk.current) {
        Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically, content = content)
        return
    }
    var nonEmpty by remember { mutableStateOf(false) }
    val glassModifier = if (nonEmpty) {
        Modifier.liquidGlassButton(shape = RoundedCornerShape(percent = 50))
    } else {
        Modifier
    }
    Row(
        modifier = modifier
            .onGloballyPositioned { nonEmpty = it.size.width > 0 }
            .then(glassModifier),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}
