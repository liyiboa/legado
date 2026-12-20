package io.legado.app.ui.compose.theme

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import io.legado.app.ui.compose.platform.rememberWindowScreenOffset

/**
 * 把项目内跨窗口录制的 [LiquidGlassBackdrop] 适配为 AndroidLiquidGlass 的 [Backdrop]。
 *
 * 库自带 LayerBackdrop 只做同窗口坐标换算, Dialog / BottomSheet / Popup 等独立窗口会错位;
 * 这里按屏幕坐标换算录制层相对玻璃元素的偏移, 复用现有 WindowScreenOffset 修正跨窗口对齐。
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

@Composable
internal actual fun Modifier.liquidGlassSurfaceEffect(
    shape: Shape,
    color: Color,
    elevation: Dp,
    alpha: Float,
    dark: Boolean,
    backdrop: LiquidGlassBackdrop,
    refractionHeight: Dp?,
    refractionAmount: Dp?,
    blurRadius: Dp?,
    useVibrancy: Boolean,
    chromaticAberration: Float,
): Modifier {
    val screenOffset by rememberWindowScreenOffset()
    // 跨窗口 (Dialog / Popup / BottomSheet 独立窗口) 不采样主窗口 RenderNode:
    // 把另一窗口的 GraphicsLayer 画进当前窗口在硬件渲染下可能直接 native 崩溃, 退化为程序化玻璃兜底。
    if (screenOffset != backdrop.captureWindowOffset) {
        return this.proceduralLiquidGlass(shape, color, elevation, alpha, dark)
    }
    val libraryBackdrop = remember(backdrop, screenOffset) {
        ScreenOffsetLayerBackdrop(backdrop, screenOffset)
    }
    val opaqueBase = color.copy(alpha = 1f)
    val glassBase = if (dark) lerp(opaqueBase, Color.White, 0.09f) else lerp(opaqueBase, Color.White, 0.58f)
    // 着色器生效时降低染色不透明度, 让折射/色散背景透出来 (与自研实现保持一致)
    val topAlpha = minOf(alpha, 0.42f)
    val bottomAlpha = minOf(alpha, 0.32f)
    val blurDp = blurRadius ?: 8.dp
    val lensHeightDp = refractionHeight ?: 24.dp
    val lensAmountDp = refractionAmount ?: 24.dp

    return this.drawBackdrop(
        backdrop = libraryBackdrop,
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
        onDrawSurface = {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        glassBase.copy(alpha = topAlpha),
                        glassBase.copy(alpha = bottomAlpha),
                    ),
                    startY = 0f,
                    endY = size.height,
                ),
            )
        },
    )
}
