package io.legado.app.ui.main

import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder
import io.legado.app.ui.compose.theme.GlassConfigStore

// Skiko 实际实现 (桌面 / iOS / 鸿蒙): SkSL RuntimeEffect + Skia ImageFilter 链。

private val glassEffectCache = HashMap<String, RuntimeEffect>()
private val glassBuilderCache = HashMap<String, RuntimeShaderBuilder>()

private fun obtainRuntimeEffect(key: String, source: String): RuntimeEffect =
    synchronized(glassEffectCache) {
        glassEffectCache.getOrPut(key) { RuntimeEffect.makeForShader(source) }
    }

private fun obtainBuilder(key: String, source: String): RuntimeShaderBuilder =
    synchronized(glassBuilderCache) {
        glassBuilderCache.getOrPut(key) { RuntimeShaderBuilder(obtainRuntimeEffect(key, source)) }
    }

private fun chain(inner: ImageFilter?, outer: ImageFilter): ImageFilter =
    if (inner != null) ImageFilter.makeCompose(outer, inner) else outer

internal actual fun isGlassLiquidSupported(): Boolean =
    !GlassConfigStore.config.global.forceProceduralFallback

internal actual fun createLiquidGlassEffect(
    widthPx: Float,
    heightPx: Float,
    paddingPx: Float,
    cornerRadiiPx: FloatArray,
    blurRadiusPx: Float,
    saturation: Float,
    refractionHeightPx: Float,
    refractionAmountPx: Float,
    depthEffect: Boolean,
    chromaticAberration: Float,
    blurSigmaScale: Float,
): RenderEffect? = try {
    var effect: ImageFilter? = null

    if (saturation != 1f) {
        val builder = obtainBuilder("GlassColor", GLASS_COLOR_CONTROLS_SHADER).apply {
            uniform("in_brightness", 0f)
            uniform("in_contrast", 1f)
            uniform("in_saturation", saturation)
        }
        effect = chain(effect, ImageFilter.makeRuntimeShader(builder, "child", null))
    }

    if (blurRadiusPx > 0f) {
        val sigma = blurRadiusPx * blurSigmaScale
        effect = chain(effect, ImageFilter.makeBlur(sigma, sigma, FilterTileMode.CLAMP))
    }

    if (refractionHeightPx > 0f && refractionAmountPx > 0f) {
        effect = chain(
            effect,
            createLensFilter(
                widthPx = widthPx,
                heightPx = heightPx,
                paddingPx = paddingPx,
                cornerRadiiPx = cornerRadiiPx,
                refractionHeightPx = refractionHeightPx,
                refractionAmountPx = refractionAmountPx,
                depthEffect = depthEffect,
                chromaticAberration = chromaticAberration,
            ),
        )
    }

    effect?.asComposeRenderEffect()
} catch (_: Throwable) {
    null
}

private fun createLensFilter(
    widthPx: Float,
    heightPx: Float,
    paddingPx: Float,
    cornerRadiiPx: FloatArray,
    refractionHeightPx: Float,
    refractionAmountPx: Float,
    depthEffect: Boolean,
    chromaticAberration: Float,
): ImageFilter {
    val dispersion = chromaticAberration > 0f
    val source = if (dispersion) {
        GLASS_ROUNDED_RECT_REFRACTION_WITH_DISPERSION_SHADER
    } else {
        GLASS_ROUNDED_RECT_REFRACTION_SHADER
    }
    val builder = obtainBuilder(
        if (dispersion) "GlassLensDispersion" else "GlassLens",
        source,
    ).apply {
        uniform("size", widthPx, heightPx)
        uniform("offset", -paddingPx, -paddingPx)
        val radii = if (cornerRadiiPx.size >= 4) cornerRadiiPx else FloatArray(4) { cornerRadiiPx.firstOrNull() ?: 0f }
        uniform("cornerRadii", radii)
        uniform("refractionHeight", refractionHeightPx)
        uniform("refractionAmount", -refractionAmountPx)
        uniform("depthEffect", if (depthEffect) 1f else 0f)
        if (dispersion) {
            uniform("chromaticAberration", chromaticAberration)
        }
    }
    return ImageFilter.makeRuntimeShader(builder, "content", null)
}
