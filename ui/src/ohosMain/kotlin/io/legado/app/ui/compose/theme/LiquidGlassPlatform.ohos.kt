package io.legado.app.ui.compose.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp

/**
 * 鸿蒙无 AndroidLiquidGlass 发布变体: 保持安全的程序化玻璃兜底 (不录制 RenderNode)。
 */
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
): Modifier = proceduralLiquidGlass(shape, color, elevation, alpha, dark)
