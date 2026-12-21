package io.legado.app.ui.main

import android.annotation.TargetApi
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import io.legado.app.ui.compose.theme.GlassConfigStore

// Android AGSL 实际实现 (API 33+): 通用液态玻璃折射/色散 + 原生 BlurEffect 链。

private val glassShaderCache = HashMap<String, RuntimeShader>()

private fun obtainShader(key: String, source: String): RuntimeShader =
    synchronized(glassShaderCache) {
        glassShaderCache.getOrPut(key) { RuntimeShader(source) }
    }

internal actual fun isGlassLiquidSupported(): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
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
): RenderEffect? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || GlassConfigStore.config.global.forceProceduralFallback) {
        return null
    }
    return createGlassEffectApi33(
        widthPx = widthPx,
        heightPx = heightPx,
        paddingPx = paddingPx,
        cornerRadiiPx = cornerRadiiPx,
        blurRadiusPx = blurRadiusPx,
        saturation = saturation,
        refractionHeightPx = refractionHeightPx,
        refractionAmountPx = refractionAmountPx,
        depthEffect = depthEffect,
        chromaticAberration = chromaticAberration,
        blurSigmaScale = blurSigmaScale,
    )
}

private fun chain(
    inner: android.graphics.RenderEffect?,
    outer: android.graphics.RenderEffect,
): android.graphics.RenderEffect =
    if (inner != null) {
        android.graphics.RenderEffect.createChainEffect(outer, inner)
    } else {
        outer
    }

@TargetApi(Build.VERSION_CODES.TIRAMISU)
private fun createGlassEffectApi33(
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
): RenderEffect? {
    var effect: android.graphics.RenderEffect? = null

    if (saturation != 1f) {
        val colorShader = obtainShader("GlassColor", GLASS_COLOR_CONTROLS_SHADER).apply {
            setFloatUniform("in_brightness", 0f)
            setFloatUniform("in_contrast", 1f)
            setFloatUniform("in_saturation", saturation)
        }
        val colorEffect = android.graphics.RenderEffect.createRuntimeShaderEffect(colorShader, "child")
        effect = chain(effect, colorEffect)
    }

    if (blurRadiusPx > 0f) {
        val sigma = blurRadiusPx * blurSigmaScale
        val blurEffect = android.graphics.RenderEffect.createBlurEffect(
            sigma,
            sigma,
            android.graphics.Shader.TileMode.CLAMP,
        )
        effect = chain(effect, blurEffect)
    }

    if (refractionHeightPx > 0f && refractionAmountPx > 0f) {
        val lensEffect = createLensEffectApi33(
            widthPx = widthPx,
            heightPx = heightPx,
            paddingPx = paddingPx,
            cornerRadiiPx = cornerRadiiPx,
            refractionHeightPx = refractionHeightPx,
            refractionAmountPx = refractionAmountPx,
            depthEffect = depthEffect,
            chromaticAberration = chromaticAberration,
        )
        effect = chain(effect, lensEffect)
    }

    return effect?.asComposeRenderEffect()
}

@TargetApi(Build.VERSION_CODES.TIRAMISU)
private fun createLensEffectApi33(
    widthPx: Float,
    heightPx: Float,
    paddingPx: Float,
    cornerRadiiPx: FloatArray,
    refractionHeightPx: Float,
    refractionAmountPx: Float,
    depthEffect: Boolean,
    chromaticAberration: Float,
): android.graphics.RenderEffect {
    val dispersion = chromaticAberration > 0f
    val shaderSource = if (dispersion) {
        GLASS_ROUNDED_RECT_REFRACTION_WITH_DISPERSION_SHADER
    } else {
        GLASS_ROUNDED_RECT_REFRACTION_SHADER
    }
    val shader = obtainShader(
        if (dispersion) "GlassLensDispersion" else "GlassLens",
        shaderSource,
    ).apply {
        setFloatUniform("size", widthPx, heightPx)
        setFloatUniform("offset", -paddingPx, -paddingPx)
        val radii = if (cornerRadiiPx.size >= 4) cornerRadiiPx else FloatArray(4) { cornerRadiiPx.firstOrNull() ?: 0f }
        setFloatUniform("cornerRadii", radii)
        setFloatUniform("refractionHeight", refractionHeightPx)
        setFloatUniform("refractionAmount", -refractionAmountPx)
        setFloatUniform("depthEffect", if (depthEffect) 1f else 0f)
        if (dispersion) {
            setFloatUniform("chromaticAberration", chromaticAberration)
        }
    }
    return android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "content")
}
