package io.legado.app.ui.compose.theme

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
 * 液态玻璃顶栏用的独立圆形玻璃按钮 (44dp 触控, iOS 26 floating control 观感)。
 * 与整条大玻璃顶栏不同, 每个动作都是独立悬浮的玻璃圆片。
 */
@Composable
fun LiquidGlassIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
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
            .liquidGlass(
                shape = CircleShape,
                color = AppTheme.colors.bottomBackground,
                elevation = 5.dp,
                alpha = 0.58f,
                useLocalBackdrop = false,
            )
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/**
 * 液态玻璃顶栏的独立胶囊选项 (tab): 每个 tab 一枚玻璃胶囊, 选中项带强调色玻璃染色。
 */
@Composable
fun LiquidGlassCapsule(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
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
    val colors = AppTheme.colors
    val clickModifier = if (onLongClick != null) {
        Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)
    } else {
        Modifier.clickable(onClick = onClick)
    }
    Box(
        modifier = modifier
            .heightIn(min = 40.dp)
            .liquidGlass(
                shape = RoundedCornerShape(percent = 50),
                color = if (selected) colors.accent else colors.bottomBackground,
                elevation = if (selected) 8.dp else 5.dp,
                alpha = if (selected) 0.62f else 0.50f,
                useLocalBackdrop = false,
            )
            .then(clickModifier)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/**
 * 顶栏右侧动作组: 包成独立玻璃胶囊 (单个动作时自然成圆片, 多个动作时成胶囊),
 * 空动作不绘制玻璃。常规按钮保持原 Material IconButton 语义。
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
        Modifier.liquidGlass(
            shape = RoundedCornerShape(percent = 50),
            color = AppTheme.colors.bottomBackground,
            elevation = 5.dp,
            alpha = 0.58f,
            useLocalBackdrop = false,
        )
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
