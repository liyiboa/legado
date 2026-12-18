package io.legado.app.ui.main

import android.annotation.TargetApi
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect

// Android AGSL 实际实现 (API 33+): RuntimeShader 折射/色散 + 原生 BlurEffect 链。
// 低版本返回 null, 由 UI 走 YunX 同款纯色兜底 (不启用毛玻璃)。

private val glassShaderCache = HashMap<String, RuntimeShader>()

private fun obtainShader(key: String, source: String): RuntimeShader {
    return synchronized(glassShaderCache) {
        glassShaderCache.getOrPut(key) { RuntimeShader(source) }
    }
}

internal actual fun isGlassLiquidSupported(): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

internal actual fun createGlassBarEffect(
    widthPx: Float,
    heightPx: Float,
    paddingPx: Float,
    cornerRadiusPx: Float,
    blurRadiusPx: Float,
    saturation: Float,
    refractionHeightPx: Float,
    refractionAmountPx: Float,
): RenderEffect? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
    return createBarEffectApi33(
        widthPx = widthPx,
        heightPx = heightPx,
        paddingPx = paddingPx,
        cornerRadiusPx = cornerRadiusPx,
        blurRadiusPx = blurRadiusPx,
        saturation = saturation,
        refractionHeightPx = refractionHeightPx,
        refractionAmountPx = refractionAmountPx,
    )
}

internal actual fun createGlassLensEffect(
    widthPx: Float,
    heightPx: Float,
    paddingPx: Float,
    cornerRadiusPx: Float,
    refractionHeightPx: Float,
    refractionAmountPx: Float,
): RenderEffect? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
    if (refractionHeightPx <= 0f || refractionAmountPx <= 0f) return null
    return createLensEffectApi33(
        widthPx = widthPx,
        heightPx = heightPx,
        paddingPx = paddingPx,
        cornerRadiusPx = cornerRadiusPx,
        refractionHeightPx = refractionHeightPx,
        refractionAmountPx = refractionAmountPx,
        depthEffect = true,
        chromaticAberration = 0.5f,
    ).asComposeRenderEffect()
}

/** 把 [outer] 叠在 [inner] 外面: 先处理 inner 图像, 再把结果交给 outer。 */
private fun chain(inner: android.graphics.RenderEffect?, outer: android.graphics.RenderEffect): android.graphics.RenderEffect =
    if (inner != null) {
        android.graphics.RenderEffect.createChainEffect(outer, inner)
    } else {
        outer
    }

@TargetApi(Build.VERSION_CODES.TIRAMISU)
private fun createBarEffectApi33(
    widthPx: Float,
    heightPx: Float,
    paddingPx: Float,
    cornerRadiusPx: Float,
    blurRadiusPx: Float,
    saturation: Float,
    refractionHeightPx: Float,
    refractionAmountPx: Float,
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
        // miuix 的 blur 半径与 sigma 换算系数 0.45 (对齐 YunX 观感)
        val sigma = blurRadiusPx * 0.45f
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
            cornerRadiusPx = cornerRadiusPx,
            refractionHeightPx = refractionHeightPx,
            refractionAmountPx = refractionAmountPx,
            depthEffect = false,
            chromaticAberration = 0f,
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
    cornerRadiusPx: Float,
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
        setFloatUniform("cornerRadii", floatArrayOf(cornerRadiusPx, cornerRadiusPx, cornerRadiusPx, cornerRadiusPx))
        setFloatUniform("refractionHeight", refractionHeightPx)
        setFloatUniform("refractionAmount", -refractionAmountPx)
        setFloatUniform("depthEffect", if (depthEffect) 1f else 0f)
        if (dispersion) {
            setFloatUniform("chromaticAberration", chromaticAberration)
        }
    }
    return android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "content")
}
