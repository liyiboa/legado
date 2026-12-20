package io.legado.app.ui.compose.theme

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.legado.app.ui.compose.platform.platformStatusBarPadding
import io.legado.app.ui.compose.platform.rememberWindowScreenOffset
import io.legado.app.ui.main.createGlassLensEffect
import io.legado.app.ui.main.isGlassLiquidSupported
import kotlin.math.ceil

/**
 * iOS 26 风格液态玻璃材质:
 *
 * - 支持运行时着色器的平台走自研 [liquidGlassSurfaceEffect]:
 *   提高饱和 → 模糊 → 边缘透镜折射 + 景深 + 色散 (有真实背景采集时采样页面内容,
 *   否则使用主题表面渐变合成底图, 不依赖第三方液态玻璃库);
 * - E-Ink / 不支持着色器平台退化为程序化高光+渐变描边兜底。
 */

internal fun Modifier.proceduralLiquidGlass(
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
    /** null = 平台默认面板参数; 传值时覆盖折射/模糊 (按键参数与悬浮底栏选中透镜一致) */
    refractionHeight: Dp? = null,
    refractionAmount: Dp? = null,
    blurRadius: Dp? = null,
    useVibrancy: Boolean = true,
    chromaticAberration: Float = 0f,
    /** 默认对齐底栏胶囊: 默认透镜不做景深增强 */
    depthEffect: Boolean = false,
    /** 独立按钮材质: 表面染色/白边/投影对齐底栏胶囊 */
    buttonStyle: Boolean = false,
): Modifier {
    val eInk = LocalEInk.current
    if (eInk) return this.background(color, shape)
    val dark = isDarkGlass ?: AppTheme.colors.isDark
    if (!isGlassLiquidSupported()) {
        return this.proceduralLiquidGlass(shape, color, elevation, alpha, dark)
    }
    val localBackdrop = if (useLocalBackdrop) LocalLiquidGlassBackdrop.current else null
    if (localBackdrop != null) {
        DisposableEffect(localBackdrop) {
            localBackdrop.acquire()
            onDispose { localBackdrop.release() }
        }
    }

    return this.liquidGlassSurfaceEffect(
        shape = shape,
        color = color,
        elevation = elevation,
        alpha = alpha,
        dark = dark,
        backdrop = localBackdrop,
        refractionHeight = refractionHeight,
        refractionAmount = refractionAmount,
        blurRadius = blurRadius,
        useVibrancy = useVibrancy,
        chromaticAberration = chromaticAberration,
        depthEffect = depthEffect,
        buttonStyle = buttonStyle,
    )
}

/**
 * 顶栏/书架等独立玻璃按钮材质:
 * 与悬浮底栏胶囊完全同一组参数: 饱和 1.5 + 4dp 模糊 + 24dp/24dp 默认透镜折射
 * + 40% 表面染色 + 同款 1dp 渐变白边。
 */
@Composable
fun Modifier.liquidGlassButton(
    shape: Shape,
    elevation: Dp = 10.dp,
    alpha: Float = 0.58f,
): Modifier {
    val eInk = LocalEInk.current
    val supported = isGlassLiquidSupported()
    val backdrop = LocalLiquidGlassBackdrop.current
    val screenOffset by rememberWindowScreenOffset()
    val base = AppTheme.colors.bottomBackground.copy(alpha = 1f)
    val dark = AppTheme.colors.isDark

    // 所有玻璃按钮统一按压/长按放大 (底栏同款 Q 弹弹簧), 不消费事件不影响点击与长按
    var pressed by remember { mutableStateOf(false) }
    var touchPosition by remember { mutableStateOf(Offset.Zero) }
    var selfTopLeftWindow by remember { mutableStateOf<Offset?>(null) }
    val lensLayer = rememberGraphicsLayer()
    val scale by animateFloatAsState(
        targetValue = if (pressed) LiquidGlassPressScale else 1f,
        animationSpec = spring(
            dampingRatio = LiquidGlassPressDamping,
            stiffness = LiquidGlassPressStiffness,
            visibilityThreshold = 0.001f,
        ),
        label = "liquidGlassButtonBounce",
    )
    // 按压液态玻璃透镜的出现/消失进度 (透镜叠加在按钮内容之上, 随触摸滑动)
    val lensProgress by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = 650f,
            visibilityThreshold = 0.001f,
        ),
        label = "liquidGlassButtonLens",
    )
    return this
        .onGloballyPositioned { selfTopLeftWindow = it.positionInWindow() }
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                pressed = true
                touchPosition = down.position
                try {
                    do {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change != null && change.pressed) {
                            touchPosition = change.position
                        }
                    } while (event.changes.any { it.pressed })
                } finally {
                    pressed = false
                }
            }
        }
        .liquidGlass(
            shape = shape,
            color = AppTheme.colors.bottomBackground,
            elevation = elevation,
            alpha = alpha,
            refractionHeight = 24.dp,
            refractionAmount = 24.dp,
            blurRadius = 4.dp,
            useVibrancy = true,
            chromaticAberration = 0f,
            depthEffect = false,
            buttonStyle = true,
        )
        .drawWithContent {
            drawContent()
            if (eInk || !supported) return@drawWithContent
            if (backdrop != null && backdrop.isRecording) return@drawWithContent
            val progress = lensProgress
            if (progress <= 0.01f) return@drawWithContent
            val minDim = size.minDimension
            if (minDim <= 1f) return@drawWithContent

            // 透镜圆片 (与底栏选中透镜同源: 10dp/14dp 折射 + 景深 + 0.5 色散)
            val lensDiameter = (minDim * 0.82f).coerceAtLeast(1f)
            val lensRadius = lensDiameter / 2f
            val cx = touchPosition.x.coerceIn(
                lensRadius.coerceAtMost(size.width / 2f),
                (size.width - lensRadius).coerceAtLeast(size.width / 2f),
            )
            val cy = touchPosition.y.coerceIn(
                lensRadius.coerceAtMost(size.height / 2f),
                (size.height - lensRadius).coerceAtLeast(size.height / 2f),
            )
            val center = Offset(cx, cy)
            val lensScale = 0.55f + (1.04f - 0.55f) * progress
            val pad = ceil(14.dp.toPx() + 2.dp.toPx()).toInt()
            val padF = pad.toFloat()
            val layerSize = ceil(lensDiameter).toInt().coerceAtLeast(1) + pad * 2
            val effect = createGlassLensEffect(
                widthPx = lensDiameter,
                heightPx = lensDiameter,
                paddingPx = padF,
                cornerRadiusPx = lensRadius,
                refractionHeightPx = 10.dp.toPx(),
                refractionAmountPx = 14.dp.toPx(),
            )
            val selfInScreen = selfTopLeftWindow?.plus(screenOffset)
            val canUseCaptured = effect != null &&
                backdrop != null &&
                !backdrop.isRecording &&
                backdrop.hasContent &&
                backdrop.originInScreen != null &&
                screenOffset == backdrop.captureWindowOffset &&
                selfInScreen != null
            if (effect != null) {
                lensLayer.renderEffect = effect
                lensLayer.record(IntSize(layerSize, layerSize)) {
                    if (canUseCaptured && backdrop != null && selfInScreen != null) {
                        val lensTopLeftScreen = selfInScreen + Offset(cx - lensRadius, cy - lensRadius)
                        val delta = backdrop.originInScreen!! - lensTopLeftScreen
                        translate(padF + delta.x, padF + delta.y) {
                            drawLayer(backdrop.layer)
                        }
                    } else {
                        val top = if (dark) lerp(base, Color.White, 0.18f) else lerp(base, Color.White, 0.42f)
                        val mid = if (dark) lerp(base, Color.Black, 0.05f) else base
                        val bottom = if (dark) lerp(base, Color.Black, 0.30f) else lerp(base, Color.Black, 0.12f)
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    top.copy(alpha = 0.72f),
                                    mid.copy(alpha = 0.72f),
                                    bottom.copy(alpha = 0.72f),
                                ),
                                start = Offset(padF, padF),
                                end = Offset(padF + lensDiameter, padF + lensDiameter),
                            ),
                            topLeft = Offset(padF, padF),
                            size = Size(lensDiameter, lensDiameter),
                        )
                    }
                }
            }

            val circle = Path().apply {
                addOval(Rect(cx - lensRadius, cy - lensRadius, cx + lensRadius, cy + lensRadius))
            }
            withTransform({ scale(lensScale, lensScale, pivot = center) }) {
                clipPath(circle) {
                    if (effect != null) {
                        translate(cx - lensRadius - padF, cy - lensRadius - padF) {
                            drawLayer(lensLayer)
                        }
                    }
                    // 中性底 + 顶部柔光, 与底栏选中透镜质感一致
                    drawCircle(
                        color = if (dark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f),
                        radius = lensRadius,
                        center = center,
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (dark) 0.16f else 0.32f),
                                Color.Transparent,
                            ),
                            center = Offset(cx - lensRadius * 0.28f, cy - lensRadius * 0.32f),
                            radius = lensRadius * 1.1f,
                        ),
                        radius = lensRadius,
                        center = center,
                    )
                }
                drawCircle(
                    color = Color.White.copy(alpha = if (dark) 0.24f else 0.45f),
                    radius = (lensRadius - 0.5.dp.toPx()).coerceAtLeast(0.5f),
                    center = center,
                    style = Stroke(width = 1.dp.toPx()),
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

/** 标记当前位于液态玻璃顶栏内 (顶栏内的搜索框等控件据此切成独立玻璃胶囊)。 */
val LocalLiquidGlassTopBar = compositionLocalOf { false }

/**
 * 液态玻璃顶部栏容器 (iOS 26 风格):
 *
 * 不再给整条顶栏铺一整块大玻璃, 而是只负责安全区与留白, 让内部每个选项
 * (tab / 动作按钮 / 搜索框) 各自成为独立的悬浮液态玻璃容器 (见 [LiquidGlassCapsule] /
 * [LiquidGlassIconButton] / [LiquidGlassTopBarActions])。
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
        CompositionLocalProvider(LocalLiquidGlassTopBar provides true) {
            Box(
                modifier = modifier
                    .fillMaxWidth()
                    .platformStatusBarPadding()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                content = content,
            )
        }
    }
}
