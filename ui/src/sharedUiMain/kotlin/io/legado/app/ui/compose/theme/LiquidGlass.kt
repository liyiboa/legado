package io.legado.app.ui.compose.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.legado.app.ui.compose.platform.platformStatusBarPadding

/**
 * iOS 26 风格液态玻璃材质 (程序化版本: 半透明着色 + 顶部高光 + 底部回光 + 镜面边缘描边 + 柔和投影)。
 *
 * 用于弹窗、底部弹层、菜单、Toast、顶栏、阅读菜单和悬浮按钮等 "其他部件",
 * 与主界面底栏的 AGSL/SkSL 实时背景折射形成统一的液态玻璃视觉语言。
 *
 * - E-Ink 模式退化为原样式: 不透明底色、无高光/阴影;
 * - Android 12+ 的弹窗/弹层窗口另有系统级背景模糊 ([io.legado.app.ui.compose.platform.PlatformDialogDim]
 *   / [PlatformSheetWindowStyle] 设置窗口 blur radius), 让半透明玻璃后面是真实虚化内容。
 */
@Composable
fun Modifier.liquidGlass(
    shape: Shape,
    color: Color = AppTheme.colors.bottomBackground,
    elevation: Dp = 12.dp,
    alpha: Float = 0.78f,
    /** null = 跟随当前主题; 深色玻璃 (如深色 Toast) 可显式传 true */
    isDarkGlass: Boolean? = null,
): Modifier {
    val eInk = LocalEInk.current
    val dark = isDarkGlass ?: AppTheme.colors.isDark
    if (eInk) {
        return this.background(color, shape)
    }
    val opaqueBase = color.copy(alpha = 1f)
    // 玻璃本体: 浅色向白提亮, 深色向白微提亮 (避免死黑)
    val glassBase = if (dark) lerp(opaqueBase, Color.White, 0.09f) else lerp(opaqueBase, Color.White, 0.58f)
    val topAlpha = (alpha + 0.06f).coerceIn(0f, 0.96f)
    val bottomAlpha = (alpha - 0.05f).coerceIn(0f, 0.96f)
    val topHighlight = Color.White.copy(alpha = if (dark) 0.18f else 0.36f)
    val topHighlightSoft = Color.White.copy(alpha = if (dark) 0.05f else 0.08f)
    val bottomShade = Color.Black.copy(alpha = if (dark) 0.20f else 0.06f)
    val rimTop = Color.White.copy(alpha = if (dark) 0.46f else 0.78f)
    val rimBottom = Color.White.copy(alpha = if (dark) 0.08f else 0.18f)
    val innerGlow = Color.White.copy(alpha = if (dark) 0.16f else 0.26f)

    return this
        .shadow(
            elevation = elevation,
            shape = shape,
            clip = false,
            ambientColor = Color.Black.copy(alpha = if (dark) 0.28f else 0.16f),
            spotColor = Color.Black.copy(alpha = if (dark) 0.36f else 0.22f),
        )
        .clip(shape)
        .drawBehind {
            val outline = shape.createOutline(size, layoutDirection, this)
            val path = when (outline) {
                is Outline.Rectangle -> Path().apply { addRect(outline.rect) }
                is Outline.Rounded -> Path().apply { addRoundRect(outline.roundRect) }
                is Outline.Generic -> outline.path
            }
            val w = size.width.coerceAtLeast(1f)
            val h = size.height.coerceAtLeast(1f)

            // 1) 半透明磨砂底: 上亮下略沉
            drawPath(
                path = path,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        glassBase.copy(alpha = topAlpha),
                        glassBase.copy(alpha = bottomAlpha),
                    ),
                    startY = 0f,
                    endY = h,
                ),
            )

            // 2) 顶部镜面高光: 模拟光线从左上掠过玻璃表面
            drawPath(
                path = path,
                brush = Brush.verticalGradient(
                    0f to topHighlight,
                    0.28f to topHighlightSoft,
                    0.52f to Color.Transparent,
                    startY = 0f,
                    endY = h,
                ),
            )

            // 3) 左上角柔和径向高光
            drawPath(
                path = path,
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (dark) 0.12f else 0.22f),
                        Color.Transparent,
                    ),
                    center = Offset(w * 0.18f, 0f),
                    radius = maxOf(w, h) * 0.85f,
                ),
            )

            // 4) 底部玻璃回光/内阴影: 让底部边缘有厚度
            drawPath(
                path = path,
                brush = Brush.verticalGradient(
                    0.55f to Color.Transparent,
                    1f to bottomShade,
                    startY = 0f,
                    endY = h,
                ),
            )

            // 5) 液态玻璃边缘: 1dp 镜面渐变描边 (上亮下淡) + 内侧柔和回光
            val rimWidth = 1.dp.toPx()
            drawPath(
                path = path,
                brush = Brush.verticalGradient(
                    colors = listOf(rimTop, rimBottom),
                    startY = 0f,
                    endY = h,
                ),
                style = Stroke(width = rimWidth),
            )
            if (w > 8.dp.toPx() && h > 8.dp.toPx()) {
                drawPath(
                    path = path,
                    brush = Brush.verticalGradient(
                        0f to innerGlow,
                        0.35f to Color.Transparent,
                        0.88f to Color.Transparent,
                        1f to Color.White.copy(alpha = if (dark) 0.10f else 0.16f),
                        startY = 0f,
                        endY = h,
                    ),
                    style = Stroke(width = 0.6.dp.toPx()),
                )
            }
        }
}

/**
 * 液态玻璃容器: 代替普通 Surface 作为弹窗/菜单/面板背景。
 * 保留内容色 (LocalContentColor) 与 E-Ink 纯色兜底。
 */
@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    color: Color = AppTheme.colors.fillet,
    elevation: Dp = 14.dp,
    alpha: Float = 0.72f,
    isDarkGlass: Boolean? = null,
    contentColor: Color = AppTheme.colors.primaryText,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalContentColor provides contentColor) {
        Box(
            modifier = modifier.liquidGlass(
                shape = shape,
                color = color,
                elevation = elevation,
                alpha = alpha,
                isDarkGlass = isDarkGlass,
            ),
            propagateMinConstraints = true,
        ) {
            content()
        }
    }
}

/**
 * 液态玻璃顶部栏容器 (iOS 26 风格: 安全区下方悬浮圆角玻璃条)。
 * E-Ink 保持原有平直无背景/状态栏不避让的布局。
 */
@Composable
fun LiquidGlassTopBar(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    if (LocalEInk.current) {
        Box(modifier = modifier.fillMaxWidth(), content = content)
    } else {
        Box(modifier = modifier.fillMaxWidth().platformStatusBarPadding()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .liquidGlass(
                        shape = RoundedCornerShape(24.dp),
                        color = AppTheme.colors.bottomBackground,
                        elevation = 10.dp,
                        alpha = 0.86f,
                    ),
                content = content,
            )
        }
    }
}
