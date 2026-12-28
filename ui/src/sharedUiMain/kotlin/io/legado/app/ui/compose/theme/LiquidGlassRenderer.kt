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
 *
 * 所有默认值、染色、阴影、白边与着色器参数均读取 [GlassConfigStore.config] 对应分组
 * ([ButtonGlassParams] / [PanelGlassParams])。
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
    val cfg = GlassConfigStore.config
    val globalCfg = cfg.global
    val buttonCfg = cfg.button
    val panelCfg = cfg.panel
    val controlLensCfg = cfg.controlLens
    val doubleLayer = controlLensCfg.enabled
    val overlayBlurDp = if (controlLensCfg.followBottomBarLens) {
        cfg.bottomBar.lensBlurRadiusDp.dp
    } else {
        controlLensCfg.blurRadiusDp.dp
    }
    val overlaySaturation = if (controlLensCfg.followBottomBarLens) {
        cfg.bottomBar.lensSaturation
    } else {
        controlLensCfg.saturation
    }
    val overlayHeightDp = if (controlLensCfg.followBottomBarLens) {
        cfg.bottomBar.lensRefractionHeightDp.dp
    } else {
        controlLensCfg.refractionHeightDp.dp
    }
    val overlayAmountDp = if (controlLensCfg.followBottomBarLens) {
        cfg.bottomBar.lensRefractionAmountDp.dp
    } else {
        controlLensCfg.refractionAmountDp.dp
    }
    val overlayDepth = if (controlLensCfg.followBottomBarLens) {
        cfg.bottomBar.lensDepthEffect
    } else {
        controlLensCfg.depthEffect
    }
    val overlayChromatic = if (controlLensCfg.followBottomBarLens) {
        cfg.bottomBar.lensChromaticAberration
    } else {
        controlLensCfg.chromaticAberration
    }
    val screenOffset by rememberWindowScreenOffset()
    val bitmapBackdrop = LocalGlassBitmapBackdrop.current
    val supported = isGlassLiquidSupported()
    val baseLayer = rememberGraphicsLayer()
    val lensLayer = rememberGraphicsLayer()
    var selfTopLeftWindow by remember { mutableStateOf<Offset?>(null) }

    val base = color.copy(alpha = 1f)
    // 默认与悬浮底栏胶囊一致: 4dp 模糊 + 24dp/24dp 透镜 (按分组读取可配置默认值)
    val blurDp = blurRadius ?: if (buttonStyle) {
        buttonCfg.blurRadiusDp.dp
    } else {
        panelCfg.blurRadiusDp.dp
    }
    val lensHeightDp = refractionHeight ?: if (buttonStyle) {
        buttonCfg.refractionHeightDp.dp
    } else {
        panelCfg.refractionHeightDp.dp
    }
    val lensAmountDp = refractionAmount ?: if (buttonStyle) {
        buttonCfg.refractionAmountDp.dp
    } else {
        panelCfg.refractionAmountDp.dp
    }
    val saturation = when {
        buttonStyle -> buttonCfg.saturation
        useVibrancy -> panelCfg.saturation
        else -> 1f
    }
    val surfaceTint = if (buttonStyle) {
        buttonCfg.surfaceTintAlpha
    } else {
        (alpha * panelCfg.surfaceTintScale).coerceIn(0f, panelCfg.surfaceTintMax)
    }
    val baseAlpha = if (buttonStyle) {
        (alpha * buttonCfg.baseAlphaScale).coerceIn(buttonCfg.baseAlphaMin, buttonCfg.baseAlphaMax)
    } else {
        (alpha * panelCfg.baseAlphaScale).coerceIn(panelCfg.baseAlphaMin, panelCfg.baseAlphaMax)
    }
    val topColor = when {
        dark && buttonStyle -> lerp(base, Color.White, buttonCfg.topMixDark)
        dark -> lerp(base, Color.White, panelCfg.topMixDark)
        buttonStyle -> lerp(base, Color.White, buttonCfg.topMixLight)
        else -> lerp(base, Color.White, panelCfg.topMixLight)
    }
    val midColor = when {
        dark && buttonStyle -> lerp(base, Color.Black, buttonCfg.midMixDark)
        dark -> lerp(base, Color.Black, panelCfg.midMixDark)
        buttonStyle -> lerp(base, Color.Black, buttonCfg.midMixLight)
        else -> lerp(base, Color.Black, panelCfg.midMixLight)
    }
    val bottomColor = when {
        dark && buttonStyle -> lerp(base, Color.Black, buttonCfg.bottomMixDark)
        dark -> lerp(base, Color.Black, panelCfg.bottomMixDark)
        buttonStyle -> lerp(base, Color.Black, buttonCfg.bottomMixLight)
        else -> lerp(base, Color.Black, panelCfg.bottomMixLight)
    }
    val shadowAmbientAlpha = when {
        dark && buttonStyle -> buttonCfg.shadowAmbientAlphaDark
        dark -> panelCfg.shadowAmbientAlphaDark
        buttonStyle -> buttonCfg.shadowAmbientAlphaLight
        else -> panelCfg.shadowAmbientAlphaLight
    }
    val shadowSpotAlpha = when {
        dark && buttonStyle -> buttonCfg.shadowSpotAlphaDark
        dark -> panelCfg.shadowSpotAlphaDark
        buttonStyle -> buttonCfg.shadowSpotAlphaLight
        else -> panelCfg.shadowSpotAlphaLight
    }
    val rimTopAlpha = when {
        dark && buttonStyle -> buttonCfg.rimTopAlphaDark
        dark -> panelCfg.rimTopAlphaDark
        buttonStyle -> buttonCfg.rimTopAlphaLight
        else -> panelCfg.rimTopAlphaLight
    }
    val rimBottomAlpha = when {
        dark && buttonStyle -> buttonCfg.rimBottomAlphaDark
        dark -> panelCfg.rimBottomAlphaDark
        buttonStyle -> buttonCfg.rimBottomAlphaLight
        else -> panelCfg.rimBottomAlphaLight
    }
    val rimWidthDp = if (buttonStyle) buttonCfg.rimWidthDp else panelCfg.rimWidthDp

    return this
        .onGloballyPositioned { selfTopLeftWindow = it.positionInWindow() }
        .shadow(
            elevation = elevation,
            shape = shape,
            clip = false,
            ambientColor = Color.Black.copy(alpha = shadowAmbientAlpha),
            spotColor = Color.Black.copy(alpha = shadowSpotAlpha),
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

            var tintDrawn = false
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
                    blurSigmaScale = globalCfg.blurSigmaScale,
                )
                if (effect != null) {
                    baseLayer.renderEffect = effect
                    if (canUseCaptured && backdrop != null && selfInScreen != null) {
                        val delta = backdrop.originInScreen!! - selfInScreen
                        baseLayer.record(IntSize(layerW, layerH)) {
                            translate(pad + delta.x, pad + delta.y) {
                                drawLayer(backdrop.layer)
                            }
                        }
                    } else {
                        val bitmap = bitmapBackdrop
                        if (bitmap != null && selfInScreen != null) {
                            // 独立窗口弹窗/二级菜单: 绘制打开时捕获的主窗口页面快照,
                            // 让透镜有真实内容可折射扭曲 (跨窗口直接采样 RenderNode 会崩)
                            val delta = bitmap.originInScreen - selfInScreen
                            baseLayer.record(IntSize(layerW, layerH)) {
                                drawImage(
                                    image = bitmap.image,
                                    topLeft = Offset(pad + delta.x, pad + delta.y),
                                )
                            }
                        } else {
                            baseLayer.record(IntSize(layerW, layerH)) {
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
                    }

                    // 第二层: 控件常态透镜层 (与底栏选中透镜同一套折射/景深/色散管线)
                    var lensDrawn = false
                    if (doubleLayer) {
                        val overlayBlurPx = overlayBlurDp.toPx()
                        val overlayHeightPx = overlayHeightDp.toPx()
                        val overlayAmountPx = overlayAmountDp.toPx()
                        val overlayPad = ceil(
                            maxOf(overlayAmountPx, overlayBlurPx * 2f)
                        ).toInt().coerceAtLeast(10)
                        val overlayEffect = createLiquidGlassEffect(
                            widthPx = elementSize.width,
                            heightPx = elementSize.height,
                            paddingPx = overlayPad.toFloat(),
                            cornerRadiiPx = radii,
                            blurRadiusPx = overlayBlurPx,
                            saturation = overlaySaturation,
                            refractionHeightPx = overlayHeightPx,
                            refractionAmountPx = overlayAmountPx,
                            depthEffect = overlayDepth,
                            chromaticAberration = overlayChromatic,
                            blurSigmaScale = globalCfg.blurSigmaScale,
                        )
                        if (overlayEffect != null) {
                            val lensW = ceil(elementSize.width).toInt().coerceAtLeast(1) + overlayPad * 2
                            val lensH = ceil(elementSize.height).toInt().coerceAtLeast(1) + overlayPad * 2
                            lensLayer.renderEffect = overlayEffect
                            lensLayer.record(IntSize(lensW, lensH)) {
                                // 底层玻璃输出 + 表面染色作为透镜源, 对齐到透镜层坐标
                                translate(
                                    (overlayPad - pad).toFloat(),
                                    (overlayPad - pad).toFloat(),
                                ) {
                                    drawLayer(baseLayer)
                                }
                                if (surfaceTint > 0f) {
                                    drawRect(
                                        color = base,
                                        alpha = surfaceTint,
                                        topLeft = Offset(overlayPad.toFloat(), overlayPad.toFloat()),
                                        size = elementSize,
                                    )
                                }
                            }
                            translate(-overlayPad.toFloat(), -overlayPad.toFloat()) {
                                drawLayer(lensLayer)
                            }
                            lensDrawn = true
                            tintDrawn = true
                        }
                    }
                    if (!lensDrawn) {
                        translate(-pad.toFloat(), -pad.toFloat()) {
                            drawLayer(baseLayer)
                        }
                    }
                }
            }

            // 表面染色 (双层透镜时已并入透镜源, 不再重复绘制)
            if (!tintDrawn) {
                drawPath(path = path, color = base, alpha = surfaceTint)
            }
            // 1dp 渐变白边 (与悬浮底栏胶囊同一套)
            drawPath(
                path = path,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = rimTopAlpha),
                        Color.White.copy(alpha = rimBottomAlpha),
                    ),
                    startY = 0f,
                    endY = elementSize.height,
                ),
                style = Stroke(width = rimWidthDp.dp.toPx()),
            )
        }
}
