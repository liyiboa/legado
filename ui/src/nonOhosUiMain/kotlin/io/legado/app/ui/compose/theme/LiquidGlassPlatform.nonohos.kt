package io.legado.app.ui.compose.theme

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow

/**
 * 合成式玻璃采样底图:
 *
 * 不再把主窗口内容录制进共享 GraphicsLayer 再回采 (主窗口内容 ↔ 玻璃节点会形成 RenderNode
 * 循环, RenderThread prepareTreeImpl 递归栈溢出); 改为按主题表面色绘制细微明暗渐变作为库
 * 着色器的采样内容, lens/blur/vibrancy 会在渐变上产生可见的折射、色散和边缘弯折。
 */
private class ThemedGlassBackdrop(
    private val drawBase: DrawScope.() -> Unit,
) : Backdrop {

    override val isCoordinatesDependent: Boolean = false

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
    ) {
        drawBase()
    }
}

@Composable
internal actual fun Modifier.liquidGlassSurfaceEffect(
    shape: Shape,
    color: Color,
    elevation: Dp,
    alpha: Float,
    dark: Boolean,
    refractionHeight: Dp?,
    refractionAmount: Dp?,
    blurRadius: Dp?,
    useVibrancy: Boolean,
    chromaticAberration: Float,
): Modifier {
    val base = color.copy(alpha = 1f)
    // 背景底图透明度跟随玻璃 alpha, 既保留玻璃通透感又保证正文可读
    val baseAlpha = (alpha * 0.92f).coerceIn(0.42f, 0.92f)
    val backdrop = remember(base, dark, baseAlpha) {
        ThemedGlassBackdrop {
            val top = if (dark) lerp(base, Color.White, 0.10f) else lerp(base, Color.White, 0.30f)
            val mid = if (dark) lerp(base, Color.Black, 0.05f) else base
            val bottom = if (dark) lerp(base, Color.Black, 0.22f) else lerp(base, Color.Black, 0.08f)
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        top.copy(alpha = baseAlpha),
                        mid.copy(alpha = baseAlpha),
                        bottom.copy(alpha = baseAlpha),
                    ),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height),
                ),
            )
        }
    }

    // 深色模式适配: 不用库默认的白色 50% Plus 镜面高光 (暗底上突兀),
    // 改用低强度 Ambient 柔光 + 更深的环境阴影; 浅色保留 Default 高光。
    val highlight = remember(dark) {
        if (dark) {
            Highlight(
                width = 0.5.dp,
                blurRadius = 0.75.dp,
                alpha = 0.42f,
                style = HighlightStyle.Ambient(intensity = 0.16f),
            )
        } else {
            Highlight.Default.copy(
                alpha = 0.80f,
                width = 0.5.dp,
                blurRadius = 0.5.dp,
                style = HighlightStyle.Default(
                    color = Color.White.copy(alpha = 0.38f),
                    blendMode = BlendMode.Plus,
                    angle = 45f,
                    falloff = 1f,
                ),
            )
        }
    }
    val shadow = remember(dark, elevation) {
        if (dark) {
            Shadow(
                radius = 16.dp,
                offset = DpOffset(0.dp, 6.dp),
                color = Color.Black.copy(alpha = 0.28f),
            )
        } else {
            Shadow(
                radius = minOf(elevation, 22.dp),
                offset = DpOffset(0.dp, 6.dp),
                color = Color.Black.copy(alpha = 0.10f),
            )
        }
    }
    val innerShadow = remember(dark) {
        if (dark) {
            InnerShadow(
                radius = 14.dp,
                offset = DpOffset(0.dp, 4.dp),
                color = Color.Black.copy(alpha = 0.18f),
                alpha = 0.65f,
            )
        } else {
            InnerShadow(
                radius = 10.dp,
                offset = DpOffset(0.dp, 3.dp),
                color = Color.Black.copy(alpha = 0.05f),
                alpha = 0.55f,
            )
        }
    }

    val blurDp = blurRadius ?: 8.dp
    val lensHeightDp = refractionHeight ?: 24.dp
    val lensAmountDp = refractionAmount ?: 24.dp
    val surfaceTint = (alpha * 0.35f).coerceIn(0f, 0.34f)

    return this.drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            if (useVibrancy) vibrancy()
            if (blurDp > 0.dp) blur(blurDp.toPx())
            if (shape is CornerBasedShape && lensHeightDp > 0.dp && lensAmountDp > 0.dp) {
                lens(
                    refractionHeight = lensHeightDp.toPx(),
                    refractionAmount = lensAmountDp.toPx(),
                    depthEffect = true,
                    chromaticAberration = chromaticAberration > 0f,
                )
            }
        },
        highlight = { highlight },
        shadow = { shadow },
        innerShadow = { innerShadow },
        onDrawSurface = {
            drawRect(color = base, alpha = surfaceTint)
        },
    )
}
