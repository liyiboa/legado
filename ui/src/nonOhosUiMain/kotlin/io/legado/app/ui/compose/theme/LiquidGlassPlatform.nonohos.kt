package io.legado.app.ui.compose.theme

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInWindow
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
import io.legado.app.ui.compose.platform.rememberWindowScreenOffset

/**
 * 把同窗口真实采集的 [LiquidGlassBackdrop] 适配为库的 [Backdrop]:
 * 按屏幕坐标换算采集层与玻璃节点的偏移, lens/blur/vibrancy 直接采样真实页面内容。
 */
private class ScreenOffsetLayerBackdrop(
    private val source: LiquidGlassBackdrop,
    private val screenOffset: Offset,
) : Backdrop {

    override val isCoordinatesDependent: Boolean = true

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
    ) {
        val origin = source.originInScreen ?: return
        if (source.isRecording || !source.hasContent || coordinates == null) return
        val selfInScreen = coordinates.positionInWindow() + screenOffset
        val delta = origin - selfInScreen
        translate(delta.x, delta.y) {
            drawLayer(source.layer)
        }
    }
}

/**
 * 合成式玻璃采样底图 (无真实采集时的兜底, 例如弹窗/菜单/不支持跨窗口的背景):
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
    backdrop: LiquidGlassBackdrop?,
    refractionHeight: Dp?,
    refractionAmount: Dp?,
    blurRadius: Dp?,
    useVibrancy: Boolean,
    chromaticAberration: Float,
    buttonStyle: Boolean,
): Modifier {
    val base = color.copy(alpha = 1f)
    val screenOffset by rememberWindowScreenOffset()
    // 同窗口且由页面浮层 host 提供采集层时才走真实内容采样; 跨窗口/录制中自动退回合成底图
    val useCapturedBackdrop = backdrop != null && screenOffset == backdrop.captureWindowOffset
    val capturedBackdrop = remember(backdrop, screenOffset) {
        backdrop?.let { ScreenOffsetLayerBackdrop(it, screenOffset) }
    }
    // 背景底图透明度: 按钮对齐底栏的 40% 表面叠色 (更通透), 面板保持可读性
    val baseAlpha = if (buttonStyle) {
        (alpha * 0.72f).coerceIn(0.36f, 0.72f)
    } else {
        (alpha * 0.92f).coerceIn(0.42f, 0.92f)
    }
    val themedBackdrop = remember(base, dark, baseAlpha, buttonStyle) {
        ThemedGlassBackdrop {
            // 按钮底图加大明暗差, 让 10/14 透镜在按钮边缘能看到和底栏一致的弯折/色散
            val top = when {
                dark && buttonStyle -> lerp(base, Color.White, 0.18f)
                dark -> lerp(base, Color.White, 0.10f)
                buttonStyle -> lerp(base, Color.White, 0.42f)
                else -> lerp(base, Color.White, 0.30f)
            }
            val mid = if (dark) lerp(base, Color.Black, 0.05f) else base
            val bottom = when {
                dark && buttonStyle -> lerp(base, Color.Black, 0.30f)
                dark -> lerp(base, Color.Black, 0.22f)
                buttonStyle -> lerp(base, Color.Black, 0.12f)
                else -> lerp(base, Color.Black, 0.08f)
            }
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

    // 面板高光: 浅色 Default, 深色 Ambient 柔光; 按钮不走库的镜面高光, 改画底栏同款白边
    val highlight: Highlight = remember(dark) {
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
    val shadow = remember(dark, elevation, buttonStyle) {
        if (buttonStyle) {
            Shadow(
                radius = if (dark) 15.dp else 12.dp,
                offset = DpOffset(0.dp, 5.dp),
                color = Color.Black.copy(alpha = if (dark) 0.28f else 0.12f),
            )
        } else if (dark) {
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

    val blurDp = blurRadius ?: if (buttonStyle) 4.dp else 8.dp
    val lensHeightDp = refractionHeight ?: 24.dp
    val lensAmountDp = refractionAmount ?: 24.dp
    val surfaceTint = if (buttonStyle) 0.36f else (alpha * 0.35f).coerceIn(0f, 0.34f)

    // 按钮: 复刻悬浮底栏胶囊的 1dp 渐变描边 (顶部亮/底部淡), 深浅主题 alpha 与底栏一致
    val drawRim: (DrawScope.() -> Unit)? = if (buttonStyle) {
        {
            val outline = shape.createOutline(size, layoutDirection, this)
            val path = when (outline) {
                is Outline.Rectangle -> Path().apply { addRect(outline.rect) }
                is Outline.Rounded -> Path().apply { addRoundRect(outline.roundRect) }
                is Outline.Generic -> outline.path
            }
            drawPath(
                path = path,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (dark) 0.22f else 0.45f),
                        Color.White.copy(alpha = if (dark) 0.03f else 0.10f),
                    ),
                    startY = 0f,
                    endY = size.height,
                ),
                style = Stroke(width = 1.dp.toPx()),
            )
        }
    } else {
        null
    }

    val effectiveBackdrop: Backdrop = if (useCapturedBackdrop && capturedBackdrop != null) {
        capturedBackdrop
    } else {
        themedBackdrop
    }
    return this.drawBackdrop(
        backdrop = effectiveBackdrop,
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
        highlight = if (buttonStyle) null else { { highlight } },
        shadow = { shadow },
        innerShadow = if (buttonStyle) null else { { innerShadow } },
        onDrawSurface = {
            drawRect(color = base, alpha = surfaceTint)
        },
        onDrawFront = drawRim,
    )
}
