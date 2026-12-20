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
 * 鸿蒙无 AndroidLiquidGlass 发布变体, 保留自研运行时着色器实现
 * (与升级前 Android/桌面/iOS 的绘制逻辑一致)。
 */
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
    val effectLayer = rememberGraphicsLayer()
    val screenOffset by rememberWindowScreenOffset()
    var selfTopLeftWindow by remember { mutableStateOf<Offset?>(null) }

    val opaqueBase = color.copy(alpha = 1f)
    val glassBase = if (dark) lerp(opaqueBase, Color.White, 0.09f) else lerp(opaqueBase, Color.White, 0.58f)
    val topHighlight = Color.White.copy(alpha = if (dark) 0.18f else 0.36f)
    val topHighlightSoft = Color.White.copy(alpha = if (dark) 0.05f else 0.08f)
    val bottomShade = Color.Black.copy(alpha = if (dark) 0.20f else 0.06f)
    val rimTop = Color.White.copy(alpha = if (dark) 0.54f else 0.86f)
    val rimBottom = Color.White.copy(alpha = if (dark) 0.10f else 0.22f)
    val innerGlow = Color.White.copy(alpha = if (dark) 0.18f else 0.30f)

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
            val selfInScreen = selfTopLeftWindow?.plus(screenOffset)
            val backdropReady = isGlassLiquidSupported() &&
                !backdrop.isRecording &&
                backdrop.hasContent &&
                backdrop.originInScreen != null &&
                selfInScreen != null
            var shaderActive = false
            if (backdropReady && selfInScreen != null) {
                val maxR = size.minDimension / 2f
                val radii = FloatArray(4)
                if (shape is CornerBasedShape) {
                    val s = Size(size.width, size.height)
                    radii[0] = shape.topStart.toPx(s, this).coerceIn(0f, maxR)
                    radii[1] = shape.topEnd.toPx(s, this).coerceIn(0f, maxR)
                    radii[2] = shape.bottomEnd.toPx(s, this).coerceIn(0f, maxR)
                    radii[3] = shape.bottomStart.toPx(s, this).coerceIn(0f, maxR)
                }
                val band = size.minDimension * 0.42f
                val refractionHeightPx = minOf((refractionHeight ?: 20.dp).toPx(), band)
                val refractionAmountPx = minOf((refractionAmount ?: 18.dp).toPx(), band)
                val blurPx = (blurRadius ?: 4.dp).toPx()
                val pad = ceil(refractionAmountPx + blurPx * 2f).toInt().coerceAtLeast(10)
                val layerW = ceil(size.width).toInt().coerceAtLeast(1) + pad * 2
                val layerH = ceil(size.height).toInt().coerceAtLeast(1) + pad * 2
                val delta = backdrop.originInScreen!! - selfInScreen
                val effect = createLiquidGlassEffect(
                    widthPx = size.width,
                    heightPx = size.height,
                    paddingPx = pad.toFloat(),
                    cornerRadiiPx = radii,
                    blurRadiusPx = blurPx,
                    saturation = if (useVibrancy) 1.45f else 1f,
                    refractionHeightPx = refractionHeightPx,
                    refractionAmountPx = refractionAmountPx,
                    depthEffect = true,
                    chromaticAberration = chromaticAberration,
                )
                if (effect != null) {
                    effectLayer.renderEffect = effect
                    effectLayer.record(IntSize(layerW, layerH)) {
                        translate(pad + delta.x, pad + delta.y) {
                            drawLayer(backdrop.layer)
                        }
                    }
                    translate(-pad.toFloat(), -pad.toFloat()) {
                        drawLayer(effectLayer)
                    }
                    shaderActive = true
                }
            }

            val outline = shape.createOutline(size, layoutDirection, this)
            val path = when (outline) {
                is Outline.Rectangle -> Path().apply { addRect(outline.rect) }
                is Outline.Rounded -> Path().apply { addRoundRect(outline.roundRect) }
                is Outline.Generic -> outline.path
            }
            val w = size.width.coerceAtLeast(1f)
            val h = size.height.coerceAtLeast(1f)
            val topAlpha = if (shaderActive) minOf(alpha, 0.42f) else (alpha + 0.06f).coerceIn(0f, 0.96f)
            val bottomAlpha = if (shaderActive) minOf(alpha, 0.32f) else (alpha - 0.05f).coerceIn(0f, 0.96f)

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
            drawPath(
                path = path,
                brush = Brush.verticalGradient(
                    0.55f to Color.Transparent,
                    1f to bottomShade,
                    startY = 0f,
                    endY = h,
                ),
            )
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
