package io.legado.app.ui.compose.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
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
import io.legado.app.ui.compose.platform.platformStatusBarPadding
import io.legado.app.ui.compose.platform.rememberWindowScreenOffset
import io.legado.app.ui.main.createLiquidGlassEffect
import io.legado.app.ui.main.isGlassLiquidSupported
import kotlin.math.ceil

/**
 * iOS 26 风格液态玻璃材质:
 *
 * - 有可用 [LiquidGlassBackdrop] 时走与悬浮底栏同款的运行时着色器光学管线:
 *   提高饱和 → 4dp 模糊 → 边缘透镜折射 + 景深 + 0.5 色散, 让玻璃下方的真实页面内容在边缘发生弯折;
 * - 无背景源 (E-Ink / 不支持的平台 / 无消费背景的页面内条) 退化为程序化高光+渐变描边兜底。
 */

private fun Modifier.proceduralLiquidGlass(
    shape: Shape,
    color: Color,
    elevation: Dp,
    alpha: Float,
    dark: Boolean,
): Modifier {
    val opaqueBase = color.copy(alpha = 1f)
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

/**
 * 液态玻璃修饰符: 优先使用运行时着色器采样 [LocalLiquidGlassBackdrop] 或显式传入的背景层,
 * 无可用背景/不支持着色器时自动退化为程序化玻璃。
 *
 * @param useLocalBackdrop 是否读取当前组合的 [LocalLiquidGlassBackdrop];
 *   页面内不覆盖内容的结构性条 (顶栏/侧栏/多选栏) 传 false, 避免采样到自身录制层。
 */
@Composable
fun Modifier.liquidGlass(
    shape: Shape,
    color: Color = AppTheme.colors.bottomBackground,
    elevation: Dp = 12.dp,
    alpha: Float = 0.78f,
    /** null = 跟随当前主题; 深色玻璃 (如深色 Toast) 可显式传 true */
    isDarkGlass: Boolean? = null,
    useLocalBackdrop: Boolean = true,
): Modifier {
    val eInk = LocalEInk.current
    if (eInk) return this.background(color, shape)
    val dark = isDarkGlass ?: AppTheme.colors.isDark
    val shaderSupported = isGlassLiquidSupported()
    val localBackdrop = if (useLocalBackdrop && shaderSupported) LocalLiquidGlassBackdrop.current else null

    if (localBackdrop != null) {
        DisposableEffect(localBackdrop) {
            localBackdrop.acquire()
            onDispose { localBackdrop.release() }
        }
    }

    if (localBackdrop == null) {
        return this.proceduralLiquidGlass(shape, color, elevation, alpha, dark)
    }

    // 有真实背景层: 录制放大 + 折射/色散着色器 + 玻璃染色/高光/描边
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
            val backdropReady = shaderSupported &&
                !localBackdrop.isRecording &&
                localBackdrop.hasContent &&
                localBackdrop.originInScreen != null &&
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
                val refractionHeightPx = minOf(20.dp.toPx(), band)
                val refractionAmountPx = minOf(18.dp.toPx(), band)
                val blurPx = 4.dp.toPx()
                val pad = ceil(refractionAmountPx + blurPx * 2f).toInt().coerceAtLeast(10)
                val layerW = ceil(size.width).toInt().coerceAtLeast(1) + pad * 2
                val layerH = ceil(size.height).toInt().coerceAtLeast(1) + pad * 2
                val delta = localBackdrop.originInScreen!! - selfInScreen
                val effect = createLiquidGlassEffect(
                    widthPx = size.width,
                    heightPx = size.height,
                    paddingPx = pad.toFloat(),
                    cornerRadiiPx = radii,
                    blurRadiusPx = blurPx,
                    saturation = 1.45f,
                    refractionHeightPx = refractionHeightPx,
                    refractionAmountPx = refractionAmountPx,
                    depthEffect = true,
                    chromaticAberration = 0.5f,
                )
                if (effect != null) {
                    effectLayer.renderEffect = effect
                    effectLayer.record(IntSize(layerW, layerH)) {
                        translate(pad + delta.x, pad + delta.y) {
                            drawLayer(localBackdrop.layer)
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
            // 着色器生效时降低染色不透明度, 让折射/色散背景透出来;
            // 兜底路径保持原不透明度确保文字可读。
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
    useLocalBackdrop: Boolean = true,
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
                useLocalBackdrop = useLocalBackdrop,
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
                        useLocalBackdrop = false,
                    ),
                content = content,
            )
        }
    }
}
