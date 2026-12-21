package io.legado.app.ui.main

import androidx.compose.ui.graphics.RenderEffect

/**
 * 液态玻璃运行时着色器能力探测。
 *
 * - Android: AGSL RuntimeShader (API 33+) 可用时为 true;
 * - Skiko (桌面 / iOS / 鸿蒙): SkSL RuntimeEffect 恒可用。
 */
internal expect fun isGlassLiquidSupported(): Boolean

/**
 * 通用液态玻璃运行时着色器效果:
 * 提高饱和 → 轻微模糊 → 圆角矩形透镜折射 (支持景深项与色散)。
 *
 * 输入 layer 四周需各留 [paddingPx] 的额外录制区域, 元素矩形从 (paddingPx, paddingPx) 开始,
 * 尺寸为 [widthPx] x [heightPx], 四角半径为 [cornerRadiiPx] (tl, tr, br, bl)。
 */
internal expect fun createLiquidGlassEffect(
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
): RenderEffect?

/** 悬浮胶囊背景效果 (YunX 同款: 饱和 1.5 + 4dp 模糊 + 24dp 胶囊折射)。 */
internal fun createGlassBarEffect(
    widthPx: Float,
    heightPx: Float,
    paddingPx: Float,
    cornerRadiusPx: Float,
    blurRadiusPx: Float,
    saturation: Float,
    refractionHeightPx: Float,
    refractionAmountPx: Float,
    depthEffect: Boolean = false,
    chromaticAberration: Float = 0f,
    blurSigmaScale: Float = 0.45f,
): RenderEffect? = createLiquidGlassEffect(
    widthPx = widthPx,
    heightPx = heightPx,
    paddingPx = paddingPx,
    cornerRadiiPx = floatArrayOf(cornerRadiusPx, cornerRadiusPx, cornerRadiusPx, cornerRadiusPx),
    blurRadiusPx = blurRadiusPx,
    saturation = saturation,
    refractionHeightPx = refractionHeightPx,
    refractionAmountPx = refractionAmountPx,
    depthEffect = depthEffect,
    chromaticAberration = chromaticAberration,
    blurSigmaScale = blurSigmaScale,
)

/** 选中透镜折射效果 (按压时出现, 含景深项与 0.5 色散)。 */
internal fun createGlassLensEffect(
    widthPx: Float,
    heightPx: Float,
    paddingPx: Float,
    cornerRadiusPx: Float,
    refractionHeightPx: Float,
    refractionAmountPx: Float,
    blurRadiusPx: Float = 0f,
    saturation: Float = 1f,
    depthEffect: Boolean = true,
    chromaticAberration: Float = 0.5f,
    blurSigmaScale: Float = 0.45f,
): RenderEffect? {
    if (refractionHeightPx <= 0f && refractionAmountPx <= 0f &&
        blurRadiusPx <= 0f && saturation == 1f
    ) return null
    return createLiquidGlassEffect(
        widthPx = widthPx,
        heightPx = heightPx,
        paddingPx = paddingPx,
        cornerRadiiPx = floatArrayOf(cornerRadiusPx, cornerRadiusPx, cornerRadiusPx, cornerRadiusPx),
        blurRadiusPx = blurRadiusPx,
        saturation = saturation,
        refractionHeightPx = refractionHeightPx,
        refractionAmountPx = refractionAmountPx,
        depthEffect = depthEffect,
        chromaticAberration = chromaticAberration,
        blurSigmaScale = blurSigmaScale,
    )
}

// ---------------------------------------------------------------------------
// 着色器源码 (源自 compose-miuix-ui / Kyant0 AndroidLiquidGlass, Apache-2.0)
// ---------------------------------------------------------------------------

internal const val GLASS_COLOR_CONTROLS_SHADER = """
    uniform shader child;
    uniform float in_brightness;
    uniform float in_contrast;
    uniform float in_saturation;

    half4 main(float2 xy) {
        half4 src = child.eval(xy);
        half a = src.a;
        if (a < 0.001) return src;

        half3 c = src.rgb / a;

        if (in_brightness != 0.0) {
            c = pow(c, half3(2.2));
            if (in_brightness > 0.0) {
                c = mix(c, half3(1.0), half(in_brightness));
            } else {
                c = c * half(1.0 + in_brightness);
            }
            c = pow(c, half3(0.45454545));
        }

        if (in_contrast != 1.0) {
            c = (c - 0.5) * half(in_contrast) + 0.5;
        }

        if (in_saturation != 1.0) {
            half lum = dot(c, half3(0.2126, 0.7152, 0.0722));
            c = mix(half3(lum), c, half(in_saturation));
        }

        c = clamp(c, half3(0.0), half3(1.0));
        return half4(c * a, a);
    }
"""

internal const val GLASS_ROUNDED_RECT_SDF = """
float radiusAt(float2 coord, float4 radii) {
    if (coord.x >= 0.0) {
        if (coord.y <= 0.0) return radii.y;
        else return radii.z;
    } else {
        if (coord.y <= 0.0) return radii.x;
        else return radii.w;
    }
}

float sdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
    float outside = length(max(cornerCoord, 0.0)) - radius;
    float inside = min(max(cornerCoord.x, cornerCoord.y), 0.0);
    return outside + inside;
}

float2 gradSdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
    if (cornerCoord.x >= 0.0 || cornerCoord.y >= 0.0) {
        return sign(coord) * normalize(max(cornerCoord, 0.0));
    } else {
        float gradX = step(cornerCoord.y, cornerCoord.x);
        return sign(coord) * float2(gradX, 1.0 - gradX);
    }
}
"""

internal const val GLASS_ROUNDED_RECT_REFRACTION_SHADER = """
uniform shader content;

uniform float2 size;
uniform float2 offset;
uniform float4 cornerRadii;
uniform float refractionHeight;
uniform float refractionAmount;
uniform float depthEffect;

$GLASS_ROUNDED_RECT_SDF

float circleMap(float x) {
    return 1.0 - sqrt(1.0 - x * x);
}

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 centeredCoord = (coord + offset) - halfSize;
    float radius = radiusAt(coord, cornerRadii);

    float sd = sdRoundedRect(centeredCoord, halfSize, radius);
    if (-sd >= refractionHeight) {
        return content.eval(coord);
    }
    sd = min(sd, 0.0);

    float d = circleMap(1.0 - -sd / refractionHeight) * refractionAmount;
    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
    float2 grad = normalize(gradSdRoundedRect(centeredCoord, halfSize, gradRadius) + depthEffect * normalize(centeredCoord));

    float2 refractedCoord = coord + d * grad;
    return content.eval(refractedCoord);
}
"""

internal const val GLASS_ROUNDED_RECT_REFRACTION_WITH_DISPERSION_SHADER = """
uniform shader content;

uniform float2 size;
uniform float2 offset;
uniform float4 cornerRadii;
uniform float refractionHeight;
uniform float refractionAmount;
uniform float depthEffect;
uniform float chromaticAberration;

$GLASS_ROUNDED_RECT_SDF

float circleMap(float x) {
    return 1.0 - sqrt(1.0 - x * x);
}

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 centeredCoord = (coord + offset) - halfSize;
    float radius = radiusAt(coord, cornerRadii);

    float sd = sdRoundedRect(centeredCoord, halfSize, radius);
    if (-sd >= refractionHeight) {
        return content.eval(coord);
    }
    sd = min(sd, 0.0);

    float d = circleMap(1.0 - -sd / refractionHeight) * refractionAmount;
    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
    float2 grad = normalize(gradSdRoundedRect(centeredCoord, halfSize, gradRadius) + depthEffect * normalize(centeredCoord));

    float2 refractedCoord = coord + d * grad;
    float dispersionIntensity = chromaticAberration * ((centeredCoord.x * centeredCoord.y) / (halfSize.x * halfSize.y));
    float2 dispersedCoord = d * grad * dispersionIntensity;

    half4 color = half4(0.0);

    half4 red = content.eval(refractedCoord + dispersedCoord);
    color.r += red.r / 3.5;
    color.a += red.a / 7.0;

    half4 orange = content.eval(refractedCoord + dispersedCoord * (2.0 / 3.0));
    color.r += orange.r / 3.5;
    color.g += orange.g / 7.0;
    color.a += orange.a / 7.0;

    half4 yellow = content.eval(refractedCoord + dispersedCoord * (1.0 / 3.0));
    color.r += yellow.r / 3.5;
    color.g += yellow.g / 3.5;
    color.a += yellow.a / 7.0;

    half4 green = content.eval(refractedCoord);
    color.g += green.g / 3.5;
    color.a += green.a / 7.0;

    half4 cyan = content.eval(refractedCoord - dispersedCoord * (1.0 / 3.0));
    color.g += cyan.g / 3.5;
    color.b += cyan.b / 3.0;
    color.a += cyan.a / 7.0;

    half4 blue = content.eval(refractedCoord - dispersedCoord * (2.0 / 3.0));
    color.b += blue.b / 3.0;
    color.a += blue.a / 7.0;

    half4 purple = content.eval(refractedCoord - dispersedCoord);
    color.r += purple.r / 7.0;
    color.b += purple.b / 3.0;
    color.a += purple.a / 7.0;

    return color;
}
"""
