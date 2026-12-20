package io.legado.app.ui.compose.theme

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/**
 * 液态玻璃顶栏用的独立圆形玻璃按钮 (44dp 触控)。
 * 玻璃参数统一为底栏选中透镜同一套 (见 [liquidGlassButton]), 不叠加强调色;
 * 按压缩放 + 低阻尼弹簧回弹, 与悬浮底栏的按压反馈一致。
 */
@Composable
fun LiquidGlassIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    if (LocalEInk.current) {
        Box(
            modifier = modifier
                .size(44.dp)
                .clickable(role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
            content = content,
        )
        return
    }
    Box(
        modifier = modifier
            .size(44.dp)
            .pressBounce(interaction)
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
 * 不随选中叠加强调色, 选中态只由文字样式表达; 按压同样带 Q 弹弹簧反馈。
 */
@Composable
fun LiquidGlassCapsule(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    if (LocalEInk.current) {
        val clickModifier = if (onLongClick != null) {
            Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)
        } else {
            Modifier.clickable(onClick = onClick)
        }
        Box(
            modifier = modifier
                .heightIn(min = 48.dp)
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
            .heightIn(min = 40.dp)
            .pressBounce(interaction, pressedScale = 0.92f)
            .liquidGlassButton(shape = RoundedCornerShape(percent = 50))
            .then(clickModifier)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/**
 * 顶栏右侧动作组: 包成独立中性玻璃胶囊 (单个动作时自然成圆片, 多个动作时成胶囊),
 * 空动作不绘制玻璃。按压时整组做底栏同款 Q 弹缩放。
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
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(
            dampingRatio = 0.42f,
            stiffness = 650f,
            visibilityThreshold = 0.001f,
        ),
        label = "liquidGlassActionsBounce",
    )
    val glassModifier = if (nonEmpty) {
        Modifier.liquidGlassButton(shape = RoundedCornerShape(percent = 50))
    } else {
        Modifier
    }
    Row(
        modifier = modifier
            .onGloballyPositioned { nonEmpty = it.size.width > 0 }
            .then(glassModifier)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    try {
                        do {
                            val event = awaitPointerEvent()
                        } while (event.changes.any { it.pressed })
                    } finally {
                        pressed = false
                    }
                }
            },
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}
