package io.legado.app.ui.main

import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder

// Skiko 实际实现 (桌面 / iOS / 鸿蒙): SkSL RuntimeEffect + Skia ImageFilter 链。

private val glassEffectCache = HashMap<String, RuntimeEffect>()
private val glassBuilderCache = HashMap<String, RuntimeShaderBuilder>()

private fun obtainRuntimeEffect(key: String, source: String): RuntimeEffect {
    return synchronized(glassEffectCache) {
        glassEffectCache.getOrPut(key) { RuntimeEffect.makeForShader(source) }
    }
}

private fun obtainBuilder(key: String, source: String): RuntimeShaderBuilder {
    return synchronized(glassBuilderCache) {
        glassBuilderCache.getOrPut(key) { RuntimeShaderBuilder(obtainRuntimeEffect(key, source)) }
    }
}

private fun chain(inner: ImageFilter?, outer: ImageFilter): ImageFilter =
    if (inner != null) ImageFilter.makeCompose(outer, inner) else outer

internal actual fun isGlassLiquidSupported(): Boolean = true

internal actual fun createGlassBarEffect(
    widthPx: Float,
    heightPx: Float,
    paddingPx: Float,
    cornerRadiusPx: Float,
    blurRadiusPx: Float,
    saturation: Float,
    refractionHeightPx: Float,
    refractionAmountPx: Float,
): RenderEffect? = try {
    var effect: ImageFilter? = null

    if (saturation != 1f) {
        val builder = obtainBuilder("GlassColor", GLASS_COLOR_CONTROLS_SHADER).apply {
            uniform("in_brightness", 0f)
            uniform("in_contrast", 1f)
            uniform("in_saturation", saturation)
        }
        val colorFilter = ImageFilter.makeRuntimeShader(builder, "child", null)
        effect = chain(effect, colorFilter)
    }

    if (blurRadiusPx > 0f) {
        val sigma = blurRadiusPx * 0.45f
        val blurFilter = ImageFilter.makeBlur(sigma, sigma, FilterTileMode.CLAMP)
        effect = chain(effect, blurFilter)
    }

    if (refractionHeightPx > 0f && refractionAmountPx > 0f) {
        val lensFilter = createLensFilter(
            widthPx = widthPx,
            heightPx = heightPx,
            paddingPx = paddingPx,
            cornerRadiusPx = cornerRadiusPx,
            refractionHeightPx = refractionHeightPx,
            refractionAmountPx = refractionAmountPx,
            depthEffect = false,
            chromaticAberration = 0f,
        )
        effect = chain(effect, lensFilter)
    }

    effect?.asComposeRenderEffect()
} catch (_: Throwable) {
    null
}

internal actual fun createGlassLensEffect(
    widthPx: Float,
    heightPx: Float,
    paddingPx: Float,
    cornerRadiusPx: Float,
    refractionHeightPx: Float,
    refractionAmountPx: Float,
): RenderEffect? {
    if (refractionHeightPx <= 0f || refractionAmountPx <= 0f) return null
    return try {
        createLensFilter(
            widthPx = widthPx,
            heightPx = heightPx,
            paddingPx = paddingPx,
            cornerRadiusPx = cornerRadiusPx,
            refractionHeightPx = refractionHeightPx,
            refractionAmountPx = refractionAmountPx,
            depthEffect = true,
            chromaticAberration = 0.5f,
        ).asComposeRenderEffect()
    } catch (_: Throwable) {
        null
    }
}

private fun createLensFilter(
    widthPx: Float,
    heightPx: Float,
    paddingPx: Float,
    cornerRadiusPx: Float,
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
        uniform("cornerRadii", floatArrayOf(cornerRadiusPx, cornerRadiusPx, cornerRadiusPx, cornerRadiusPx))
        uniform("refractionHeight", refractionHeightPx)
        uniform("refractionAmount", -refractionAmountPx)
        uniform("depthEffect", if (depthEffect) 1f else 0f)
        if (dispersion) {
            uniform("chromaticAberration", chromaticAberration)
        }
    }
    return ImageFilter.makeRuntimeShader(builder, "content", null)
}
