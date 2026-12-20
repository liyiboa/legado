package io.legado.app.ui.compose.theme

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.legado.app.ui.compose.platform.rememberWindowScreenOffset
import io.legado.app.ui.main.createLiquidGlassEffect
import io.legado.app.ui.main.isGlassLiquidSupported
import kotlin.math.ceil

/**
 * 自研液态玻璃绘制 (不再依赖 Kyant0/AndroidLiquidGlass):
 *
 * - 运行时着色器管线与悬浮底栏同源 (GlassLiquidEffect AGSL/SkSL):
 *   提高饱和 → 模糊 → 边缘透镜折射 + 景深 + 色散;
 * - 有真实采集层 [LiquidGlassBackdrop] 时直接采样真实页面内容;
 * - 无真实背景 (弹窗/菜单/未采集区域) 时用主题表面色渐变合成底图, 同样经过着色器折射;
 * - 表面叠色 + 1dp 渐变白边与底栏胶囊同款, 深浅色自适应。
 */
@Composable
internal fun Modifier.liquidGlassSurfaceEffect(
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
    depthEffect: Boolean = false,
    buttonStyle: Boolean = false,
): Modifier {
    val screenOffset by rememberWindowScreenOffset()
    val supported = isGlassLiquidSupported()
    val effectLayer = rememberGraphicsLayer()
    var selfTopLeftWindow by remember { mutableStateOf<Offset?>(null) }

    val base = color.copy(alpha = 1f)
    // 默认与悬浮底栏胶囊一致: 4dp 模糊 + 24dp/24dp 透镜
    val blurDp = blurRadius ?: 4.dp
    val lensHeightDp = refractionHeight ?: 24.dp
    val lensAmountDp = refractionAmount ?: 24.dp
    val saturation = if (useVibrancy) 1.5f else 1f
    val surfaceTint = if (buttonStyle) 0.40f else (alpha * 0.35f).coerceIn(0f, 0.34f)
    val baseAlpha = if (buttonStyle) {
        (alpha * 0.72f).coerceIn(0.36f, 0.72f)
    } else {
        (alpha * 0.92f).coerceIn(0.42f, 0.92f)
    }
    val topColor = when {
        dark && buttonStyle -> lerp(base, Color.White, 0.18f)
        dark -> lerp(base, Color.White, 0.10f)
        buttonStyle -> lerp(base, Color.White, 0.42f)
        else -> lerp(base, Color.White, 0.30f)
    }
    val midColor = if (dark) lerp(base, Color.Black, 0.05f) else base
    val bottomColor = when {
        dark && buttonStyle -> lerp(base, Color.Black, 0.30f)
        dark -> lerp(base, Color.Black, 0.22f)
        buttonStyle -> lerp(base, Color.Black, 0.12f)
        else -> lerp(base, Color.Black, 0.08f)
    }

    return this
        .onGloballyPositioned { selfTopLeftWindow = it.positionInWindow() }
        .shadow(
            elevation = elevation,
            shape = shape,
            clip = false,
            ambientColor = Color.Black.copy(alpha = if (dark) 0.28f else 0.16f),
            spotColor = Color.Black.copy(alpha = if (dark) 0.36f else 0.22f),
        )
        .clip(shape)
        .drawBehind {
            // 录制采集层期间跳过玻璃背景绘制, 消除采集层与玻璃效果层的 RenderNode 循环
            if (backdrop != null && backdrop.isRecording) return@drawBehind
            val elementSize = size
            val outline = shape.createOutline(elementSize, layoutDirection, this)
            val path = when (outline) {
                is Outline.Rectangle -> Path().apply { addRect(outline.rect) }
                is Outline.Rounded -> Path().apply { addRoundRect(outline.roundRect) }
                is Outline.Generic -> outline.path
            }

            val selfInScreen = selfTopLeftWindow?.plus(screenOffset)
            val canUseCaptured = supported &&
                backdrop != null &&
                !backdrop.isRecording &&
                backdrop.hasContent &&
                backdrop.originInScreen != null &&
                screenOffset == backdrop.captureWindowOffset &&
                selfInScreen != null

            val blurPx = blurDp.toPx()
            val lensHeightPx = lensHeightDp.toPx()
            val lensAmountPx = lensAmountDp.toPx()
            val maxR = elementSize.minDimension / 2f
            val radii = FloatArray(4) { maxR }
            if (shape is CornerBasedShape) {
                val s = Size(elementSize.width, elementSize.height)
                radii[0] = shape.topStart.toPx(s, this).coerceIn(0f, maxR)
                radii[1] = shape.topEnd.toPx(s, this).coerceIn(0f, maxR)
                radii[2] = shape.bottomEnd.toPx(s, this).coerceIn(0f, maxR)
                radii[3] = shape.bottomStart.toPx(s, this).coerceIn(0f, maxR)
            }

            if (supported) {
                val pad = ceil(maxOf(lensAmountPx, blurPx * 2f)).toInt().coerceAtLeast(10)
                val layerW = ceil(elementSize.width).toInt().coerceAtLeast(1) + pad * 2
                val layerH = ceil(elementSize.height).toInt().coerceAtLeast(1) + pad * 2
                val effect = createLiquidGlassEffect(
                    widthPx = elementSize.width,
                    heightPx = elementSize.height,
                    paddingPx = pad.toFloat(),
                    cornerRadiiPx = radii,
                    blurRadiusPx = blurPx,
                    saturation = saturation,
                    refractionHeightPx = lensHeightPx,
                    refractionAmountPx = lensAmountPx,
                    depthEffect = depthEffect,
                    chromaticAberration = chromaticAberration,
                )
                if (effect != null) {
                    effectLayer.renderEffect = effect
                    if (canUseCaptured && backdrop != null && selfInScreen != null) {
                        val delta = backdrop.originInScreen!! - selfInScreen
                        effectLayer.record(IntSize(layerW, layerH)) {
                            translate(pad + delta.x, pad + delta.y) {
                                drawLayer(backdrop.layer)
                            }
                        }
                    } else {
                        effectLayer.record(IntSize(layerW, layerH)) {
                            drawRect(
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        topColor.copy(alpha = baseAlpha),
                                        midColor.copy(alpha = baseAlpha),
                                        bottomColor.copy(alpha = baseAlpha),
                                    ),
                                    start = Offset(pad.toFloat(), pad.toFloat()),
                                    end = Offset(pad + elementSize.width, pad + elementSize.height),
                                ),
                                topLeft = Offset(pad.toFloat(), pad.toFloat()),
                                size = elementSize,
                            )
                        }
                    }
                    translate(-pad.toFloat(), -pad.toFloat()) {
                        drawLayer(effectLayer)
                    }
                }
            }

            // 表面染色
            drawPath(path = path, color = base, alpha = surfaceTint)
            // 1dp 渐变白边 (与悬浮底栏胶囊同一套)
            drawPath(
                path = path,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (dark) 0.22f else 0.45f),
                        Color.White.copy(alpha = if (dark) 0.03f else 0.10f),
                    ),
                    startY = 0f,
                    endY = elementSize.height,
                ),
                style = Stroke(width = 1.dp.toPx()),
            )
        }
}
