package io.legado.app.ui.main

/*
 * 悬浮液态玻璃底栏 (移植自 YunX / BakaSU 的 FloatingBottomBar 视觉与交互):
 *
 * - 底栏不再贴着内容区底边, 而是悬浮在内容之上的一颗胶囊 (内容可滚到胶囊下方,
 *   胶囊通过捕获内容层做实时背景模糊, 叠半透明染色 + 顶部高光 + 1dp 渐变描边);
 * - 选中项是一块滑动的透镜 pill: 切换 tab 弹簧滑入, 按压时放大到按压比例,
 *   拖动时跟手移动并带横向 rubber-band 位移, 松手后弹回;
 * - 点按/左右拖动都能切 tab (拖动松手才提交, 点按当前项触发双击 reselect);
 * - 按压缩放: 整条胶囊 1 + 16dp/宽度, 透镜内图标 1 → 1.2;
 * - 按压高光跟随手指 (径向白色 Plus 叠加)。
 *
 * E-Ink 模式不走本组件 (MainScreen 保留原平直白底 MainBottomBar)。
 * 平台不支持 RenderEffect (Android <12) 时自动降级为高不透明度毛玻璃染色, 交互不变。
 */

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.foundation.MutatorMutex
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.lerp
import io.legado.app.ui.compose.platform.LocalThemeStoreProvider
import io.legado.app.ui.compose.platform.rememberPainter
import io.legado.app.ui.compose.platform.rememberString
import io.legado.app.ui.compose.platform.rememberVisibleNavigationBarHeightPx
import io.legado.app.ui.compose.theme.AppTheme
import io.legado.app.ui.root.LocalPlatformCapabilities
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** 主界面内容区底部需要让出的额外高度 (悬浮底栏压在内容上方时由各 tab 列表消费)。 */
val LocalMainBottomBarInset = compositionLocalOf { 0.dp }

/** 悬浮底栏几何: 胶囊高度与离系统导航条的底部留白。 */
@Stable
internal data class FloatingBottomBarMetrics(
    val capsuleHeight: Dp,
    val bottomMargin: Dp,
)

/** 底栏左右留白 (对齐 YunX: 胶囊距屏幕左右各 32dp)。 */
private val BarHorizontalPadding = 32.dp

/** 胶囊与选中透镜的内边距 (YunX: 64dp 胶囊内嵌 56dp 透镜)。 */
private val BarInnerPadding = 4.dp

/** 胶囊下方与列表末项之间留出的呼吸空间 (供各 tab 列表 contentPadding 使用)。 */
internal val FloatingBarContentSpacing = 12.dp

/**
 * 计算悬浮底栏尺寸:
 * - 胶囊高度取配置 bottomBarHeight, 但至少撑得起同款观感 (有标签 64dp / 纯图标 56dp);
 * - 底部留白对齐 YunX: 手势条 (≤16dp) 取 16dp, 三键导航 (≥28dp) 取系统栏高,
 *   中间档取导航高 + 4dp。
 */
@Composable
internal fun rememberFloatingBottomBarMetrics(
    barHeight: Int,
    barLabelMode: Int,
    tabCount: Int,
): FloatingBottomBarMetrics {
    val density = LocalDensity.current
    val navBottomPx = rememberVisibleNavigationBarHeightPx()
    val hasAnyLabel = showNavLabel(barLabelMode, selected = true, tagCount = tabCount) ||
        showNavLabel(barLabelMode, selected = false, tagCount = tabCount)
    val navBottomDp = with(density) { navBottomPx.toDp() }
    val bottomMargin = when {
        navBottomDp <= 16.dp -> 16.dp
        navBottomDp >= 28.dp -> navBottomDp
        else -> navBottomDp + 4.dp
    }
    val minCapsule = if (hasAnyLabel) 64.dp else 56.dp
    val capsuleHeight = maxOf(barHeight.dp, minCapsule)
    return remember(capsuleHeight, bottomMargin) {
        FloatingBottomBarMetrics(capsuleHeight, bottomMargin)
    }
}

/** 内容区底部总避让: 胶囊 + 底部留白 + 呼吸间距。 */
internal fun FloatingBottomBarMetrics.contentBottomInset(): Dp =
    capsuleHeight + bottomMargin + FloatingBarContentSpacing

/**
 * 主内容层捕获器: 由内容容器挂 [captureMainBackdrop] 录制到 [layer],
 * 悬浮底栏在绘制时实时采样 [layer] (带偏移对齐 + 模糊) 作为玻璃背景。
 */
@Stable
internal class MainBackdrop(
    internal val layer: GraphicsLayer,
) {
    internal var originInWindow: Offset? by mutableStateOf(null)
    internal var hasContent: Boolean = false
}

@Composable
internal fun rememberMainBackdrop(): MainBackdrop {
    val layer = rememberGraphicsLayer()
    return remember(layer) { MainBackdrop(layer) }
}

/**
 * 把当前 composable 的绘制内容录制进 [backdrop] (每帧内容重绘时同步更新),
 * 并记录内容左上角在窗口中的位置供底栏做对齐。
 *
 * @param backgroundColor 无壁纸时页面底色: 一并录进内容层, 让胶囊后方的空白也参与模糊染色
 */
internal fun Modifier.captureMainBackdrop(
    backdrop: MainBackdrop,
    backgroundColor: Color = Color.Transparent,
): Modifier = then(CaptureBackdropElement(backdrop, backgroundColor))

private class CaptureBackdropElement(
    val backdrop: MainBackdrop,
    val backgroundColor: Color,
) : ModifierNodeElement<CaptureBackdropNode>() {
    override fun create(): CaptureBackdropNode = CaptureBackdropNode(backdrop, backgroundColor)

    override fun update(node: CaptureBackdropNode) {
        node.backdrop = backdrop
        node.backgroundColor = backgroundColor
        node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "captureMainBackdrop"
        properties["backdrop"] = backdrop
    }

    override fun equals(other: Any?): Boolean =
        other is CaptureBackdropElement && other.backdrop == backdrop && other.backgroundColor == backgroundColor

    override fun hashCode(): Int = 31 * backdrop.hashCode() + backgroundColor.hashCode()
}

private class CaptureBackdropNode(
    var backdrop: MainBackdrop,
    var backgroundColor: Color,
) : Modifier.Node(),
    DrawModifierNode,
    GlobalPositionAwareModifierNode {

    override fun ContentDrawScope.draw() {
        drawContent()
        val contentScope = this
        backdrop.layer.record {
            with(contentScope) {
                if (backgroundColor.alpha > 0f) drawRect(backgroundColor)
                drawContent()
            }
        }
        backdrop.hasContent = true
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        if (coordinates.isAttached) {
            backdrop.originInWindow = coordinates.positionInWindow()
        }
    }

    override fun onDetach() {
        backdrop.originInWindow = null
        backdrop.hasContent = false
    }
}

/**
 * 悬浮玻璃底栏。
 *
 * @param tags 可见 tag 列表 (BottomNavTag 字符串)
 * @param selectedIndex 当前选中索引 (pager 当前页)
 * @param onSelect 选中非当前项 (拖动/点击松手提交)
 * @param onReselect 点击当前项 (保留原双击滚顶语义)
 * @param iconSize 图标尺寸 dp (AppConfig.bottomBarIconSize)
 * @param barHeight 底栏高度 dp (AppConfig.bottomBarHeight)
 * @param labelMode 标签模式 0..3 (AppConfig.bottomBarLabelMode)
 * @param backdrop 内容层捕获 (MainScreen 的 content 容器已挂 captureMainBackdrop)
 */
@Composable
internal fun MainFloatingBottomBar(
    tags: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onReselect: (String) -> Unit,
    iconSize: Int,
    barHeight: Int,
    labelMode: Int,
    backdrop: MainBackdrop,
    modifier: Modifier = Modifier,
) {
    val colors = rememberMainNavColors()
    val themeStore = LocalThemeStoreProvider.current
    val isDark = AppTheme.colors.isDark
    val blurSupported = LocalPlatformCapabilities.current.drawBlurSupported
    val density = LocalDensity.current
    val metrics = rememberFloatingBottomBarMetrics(barHeight, labelMode, tags.size)
    val capsuleHeight = metrics.capsuleHeight

    val scope = rememberCoroutineScope()
    val currentSelected by rememberUpdatedState(selectedIndex)
    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentOnReselect by rememberUpdatedState(onReselect)
    val currentTags by rememberUpdatedState(tags)
    val animator = remember(tags.size, scope) {
        FloatingBarAnimator(
            scope = scope,
            tabCount = tags.size,
            initialIndex = selectedIndex.coerceIn(0, (tags.size - 1).coerceAtLeast(0)),
            selectedIndexProvider = { currentSelected },
            onSelect = { index -> currentOnSelect(index) },
            onReselect = { index -> currentTags.getOrNull(index)?.let(currentOnReselect) },
        )
    }
    LaunchedEffect(selectedIndex, animator) {
        animator.syncFromProp(selectedIndex)
    }

    val lensIndex by remember(animator, tags.size) {
        derivedStateOf {
            animator.value.value.roundToInt().coerceIn(0, (tags.size - 1).coerceAtLeast(0))
        }
    }
    val pressed by remember(animator) {
        derivedStateOf { animator.press.value > 0.01f }
    }

    // 玻璃配色: 主题底色向白色提亮 (浅色磨砂白 / 深色微提亮), 叠半透明
    val opaqueBase = themeStore.backgroundColor.copy(alpha = 1f)
    val glassTint = if (isDark) {
        lerpColor(opaqueBase, Color.White, 0.08f)
    } else {
        lerpColor(opaqueBase, Color.White, 0.58f)
    }
    val containerColor = glassTint.copy(alpha = if (blurSupported) 0.56f else 0.94f)

    val dashDp = with(density) { 16.dp.toPx() }
    val innerPadPx = with(density) { BarInnerPadding.toPx() }
    val rubberBandPx = with(density) { 4.dp.toPx() }
    val blurRadiusPx = with(density) { 12.dp.toPx() }
    val blurEffect: RenderEffect? = remember(blurRadiusPx, blurSupported) {
        if (blurSupported) {
            BlurEffect(radiusX = blurRadiusPx, radiusY = blurRadiusPx, edgeTreatment = TileMode.Clamp)
        } else {
            null
        }
    }
    val glassLayer = rememberGraphicsLayer()
    var totalWidthPx by remember { mutableFloatStateOf(0f) }
    var capsuleOrigin by remember { mutableStateOf<Offset?>(null) }
    val tabWidthPx = if (tags.isEmpty()) 0f else totalWidthPx / tags.size
    val lensHeightPx = with(density) { (capsuleHeight - BarInnerPadding * 2).toPx() }

    Box(
        modifier = modifier.padding(
            start = BarHorizontalPadding,
            end = BarHorizontalPadding,
            bottom = metrics.bottomMargin,
        ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(capsuleHeight)
                .onGloballyPositioned { coords ->
                    if (coords.size.width > 0) {
                        capsuleOrigin = coords.positionInWindow()
                    }
                }
                // 按压时整条胶囊轻微放大 (1 + 16dp / 胶囊宽度)
                .graphicsLayer {
                    val press = animator.press.value
                    val s = 1f + dashDp / size.width.toFloat().coerceAtLeast(1f) * press
                    scaleX = s
                    scaleY = s
                }
                .then(
                    if (blurSupported) {
                        Modifier.shadow(elevation = 10.dp, shape = CircleShape, clip = false)
                    } else {
                        Modifier
                    },
                )
                .clip(CircleShape)
                .drawBehind {
                    val press = animator.press.value
                    val lensValue = animator.value.value
                    val dragOffset = animator.dragOffset.value
                    val panelOffset = panelOffsetPx(
                        dragOffset = dragOffset,
                        totalWidthPx = totalWidthPx,
                        rubberBandPx = rubberBandPx,
                    )

                    // 1) 实时背景模糊 (内容层 → 胶囊带 padding 的玻璃层 → 裁剪到胶囊)
                    if (blurEffect != null) {
                        drawGlassBackdrop(
                            backdrop = backdrop,
                            glassLayer = glassLayer,
                            blurEffect = blurEffect,
                            blurRadiusPx = blurRadiusPx,
                            capsuleOrigin = capsuleOrigin,
                        )
                    }

                    // 2) 毛玻璃染色 + 纵向玻璃高光
                    val radius = CornerRadius(size.height / 2f, size.height / 2f)
                    drawRoundRect(color = containerColor, cornerRadius = radius)
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (isDark) 0.10f else 0.34f),
                                Color.White.copy(alpha = 0.02f),
                                Color.Black.copy(alpha = if (isDark) 0.14f else 0.04f),
                            ),
                            startY = 0f,
                            endY = size.height,
                        ),
                        cornerRadius = radius,
                    )

                    // 3) 按压高光 (跟随手指的径向白 + 3% 整体提亮, Plus 叠加)
                    if (press > 0.001f) {
                        drawRect(
                            color = Color.White.copy(alpha = 0.03f * press),
                            blendMode = BlendMode.Plus,
                        )
                        val center = Offset(
                            x = (animator.touchX + innerPadPx).fastCoerceIn(0f, size.width),
                            y = (animator.touchY + innerPadPx).fastCoerceIn(0f, size.height),
                        )
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.10f * press),
                                    Color.Transparent,
                                ),
                                center = center,
                                radius = size.minDimension * 1.2f,
                            ),
                            blendMode = BlendMode.Plus,
                        )
                    }

                    // 4) 选中透镜 pill: 弹簧位置 + 按压放大 (56 → 78dp 比例) + 内阴影
                    if (tabWidthPx > 0f) {
                        drawLensPill(
                            tabWidthPx = tabWidthPx,
                            lensHeightPx = lensHeightPx,
                            innerPadPx = innerPadPx,
                            lensValue = lensValue,
                            panelOffset = panelOffset,
                            press = press,
                            isDark = isDark,
                        )
                    }

                    // 5) 玻璃边缘 1dp 渐变描边 (顶部亮、底部淡)
                    val stroke = 1.dp.toPx()
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (isDark) 0.24f else 0.56f),
                                Color.White.copy(alpha = if (isDark) 0.03f else 0.12f),
                            ),
                            startY = 0f,
                            endY = size.height,
                        ),
                        topLeft = Offset(stroke / 2f, stroke / 2f),
                        size = Size(size.width - stroke, size.height - stroke),
                        cornerRadius = CornerRadius(
                            (size.height - stroke) / 2f,
                            (size.height - stroke) / 2f,
                        ),
                        style = Stroke(width = stroke),
                    )
                },
        ) {
            val activeIndex = if (pressed) lensIndex else selectedIndex
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(BarInnerPadding)
                    .graphicsLayer {
                        translationX = panelOffsetPx(
                            dragOffset = animator.dragOffset.value,
                            totalWidthPx = totalWidthPx,
                            rubberBandPx = rubberBandPx,
                        )
                    }
                    .onGloballyPositioned { coords ->
                        val width = coords.size.width.toFloat()
                        if (width > 0f && width != totalWidthPx) {
                            totalWidthPx = width
                            animator.tabWidthPx = width / tags.size.coerceAtLeast(1)
                        }
                    }
                    .pointerInput(animator) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            animator.onDown(down.position)
                            down.consume()
                            var dragging = false
                            var slopAccum = 0f
                            var completed = false
                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        completed = true
                                        change.consume()
                                        break
                                    }
                                    val dx = change.position.x - change.previousPosition.x
                                    if (!dragging) {
                                        slopAccum += dx
                                        if (abs(slopAccum) > viewConfiguration.touchSlop) {
                                            dragging = true
                                            animator.onDrag(change.position, slopAccum)
                                        }
                                    } else {
                                        animator.onDrag(change.position, dx)
                                    }
                                    if (dragging) change.consume()
                                }
                            } catch (e: CancellationException) {
                                animator.onCancel()
                                throw e
                            }
                            if (completed) animator.onUp() else animator.onCancel()
                        }
                    }
                    .selectableGroup(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tags.forEachIndexed { index, tag ->
                    val selected = index == selectedIndex
                    val active = index == selectedIndex || (pressed && index == activeIndex)
                    val showLabel = showNavLabel(labelMode, selected, tags.size)
                    FloatingBarItem(
                        tag = tag,
                        selected = selected,
                        tint = if (active) colors.accent else colors.item,
                        showLabel = showLabel,
                        iconSize = iconSize,
                        scaleProvider = {
                            if (pressed && index == activeIndex) {
                                1f + 0.2f * animator.press.value
                            } else {
                                1f
                            }
                        },
                        onItemClick = {
                            if (selected) {
                                currentOnReselect(tag)
                            } else {
                                currentOnSelect(index)
                            }
                            animator.activate(index)
                        },
                    )
                }
            }
        }
    }
}

private fun panelOffsetPx(
    dragOffset: Float,
    totalWidthPx: Float,
    rubberBandPx: Float,
): Float {
    if (totalWidthPx <= 0f) return 0f
    val fraction = (dragOffset / totalWidthPx).fastCoerceIn(-1f, 1f)
    return rubberBandPx * fraction.sign * EaseOut.transform(abs(fraction))
}

/**
 * 胶囊内的选中透镜: 上下左右留 4dp, 宽度 = 单个 tab 宽。
 * 位置由 [lensValue] (tab 单位) 决定, 按压时以透镜中心为轴放大到 1.3929 (78/56),
 * 并渐变出内阴影; 松手回到 1.0, 只剩一层很淡的中性底。
 */
private fun DrawScope.drawLensPill(
    tabWidthPx: Float,
    lensHeightPx: Float,
    innerPadPx: Float,
    lensValue: Float,
    panelOffset: Float,
    press: Float,
    isDark: Boolean,
) {
    val pressScale = lerp(1f, 78f / 56f, press)
    val halfW = tabWidthPx * pressScale / 2f
    val halfH = lensHeightPx * pressScale / 2f
    val centerX = innerPadPx + (lensValue + 0.5f) * tabWidthPx + panelOffset
    val centerY = size.height / 2f
    val topLeft = Offset(centerX - halfW, centerY - halfH)
    val pillSize = Size(halfW * 2f, halfH * 2f)
    val cornerRadius = CornerRadius(halfH, halfH)

    val idleColor = if (isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.07f)
    val pressedColor = if (isDark) Color.White.copy(alpha = 0.05f) else Color.Black.copy(alpha = 0.03f)
    drawRoundRect(
        color = lerpColor(idleColor, pressedColor, press),
        topLeft = topLeft,
        size = pillSize,
        cornerRadius = cornerRadius,
    )

    if (press > 0.01f) {
        val clip = Path().apply {
            addRoundRect(RoundRect(Rect(topLeft, pillSize), cornerRadius))
        }
        clipPath(clip) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Black.copy(alpha = 0.18f * press),
                        Color.Transparent,
                        Color.Black.copy(alpha = 0.10f * press),
                    ),
                    startY = topLeft.y,
                    endY = topLeft.y + pillSize.height,
                ),
                topLeft = topLeft,
                size = pillSize,
            )
        }
    }

    // 透镜边缘的玻璃反光
    val stroke = 1.dp.toPx()
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.30f * (0.35f + 0.65f * press)),
                Color.White.copy(alpha = 0.04f),
            ),
            startY = topLeft.y,
            endY = topLeft.y + pillSize.height,
        ),
        topLeft = topLeft,
        size = pillSize,
        cornerRadius = cornerRadius,
        style = Stroke(width = stroke),
    )
}

/**
 * 把内容层按窗口坐标对齐到胶囊本地坐标, 录进带模糊 RenderEffect 的玻璃层并画出来。
 * 录制区域向外扩 2×blurRadius 避免模糊边缘发黑; 胶囊裁剪由外层 Modifier.clip 完成。
 */
private fun DrawScope.drawGlassBackdrop(
    backdrop: MainBackdrop,
    glassLayer: GraphicsLayer,
    blurEffect: RenderEffect,
    blurRadiusPx: Float,
    capsuleOrigin: Offset?,
) {
    if (!backdrop.hasContent) return
    val contentOrigin = backdrop.originInWindow ?: return
    val barOrigin = capsuleOrigin ?: return
    val delta = contentOrigin - barOrigin

    val pad = (blurRadiusPx * 2f).roundToInt().coerceAtLeast(1)
    val layerW = (size.width.roundToInt() + pad * 2).coerceAtLeast(1)
    val layerH = (size.height.roundToInt() + pad * 2).coerceAtLeast(1)
    glassLayer.renderEffect = blurEffect
    glassLayer.record(IntSize(layerW, layerH)) {
        translate(pad + delta.x, pad + delta.y) {
            drawLayer(backdrop.layer)
        }
    }
    glassLayer.topLeft = IntOffset(-pad, -pad)
    drawLayer(glassLayer)
}

@Composable
private fun RowScope.FloatingBarItem(
    tag: String,
    selected: Boolean,
    tint: Color,
    showLabel: Boolean,
    iconSize: Int,
    scaleProvider: () -> Float,
    onItemClick: () -> Unit,
) {
    val label = rememberString(tag.navLabelKey())
    val painter = rememberPainter(tag.navIconKey(selected))
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .graphicsLayer {
                val scale = scaleProvider()
                scaleX = scale
                scaleY = scale
            }
            .semantics(mergeDescendants = true) {
                this.selected = selected
                role = Role.Tab
                onClick {
                    onItemClick()
                    true
                }
            }
            .focusable(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(1.dp, Alignment.CenterVertically),
    ) {
        Icon(
            painter = painter,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(iconSize.dp),
        )
        if (showLabel) {
            Text(
                text = label,
                color = tint,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Visible,
            )
        }
    }
}

// 复用 MainNavItem 的资源键映射 (保持图标/文案与原底栏一致)
private fun String.navLabelKey(): String = when (this) {
    io.legado.app.constant.BottomNavTag.HOME -> "home"
    io.legado.app.constant.BottomNavTag.BOOKSHELF -> "bookshelf"
    io.legado.app.constant.BottomNavTag.DISCOVERY -> "discovery"
    else -> "my"
}

private fun String.navIconKey(selected: Boolean): String = when (this) {
    io.legado.app.constant.BottomNavTag.HOME ->
        if (selected) "ic_bottom_home_s" else "ic_bottom_home_e"
    io.legado.app.constant.BottomNavTag.BOOKSHELF ->
        if (selected) "ic_bottom_books_s" else "ic_bottom_books_e"
    io.legado.app.constant.BottomNavTag.DISCOVERY ->
        if (selected) "ic_bottom_explore_s" else "ic_bottom_explore_e"
    else ->
        if (selected) "ic_bottom_person_s" else "ic_bottom_person_e"
}

/**
 * 悬浮底栏动画与手势状态机 (移植 YunX DampedDragAnimation 的交互语义):
 *
 * - [value]: 透镜位置 (tab 单位), 弹簧跟随手指/点击目标;
 * - [press]: 按压缩放进度 0..1;
 * - [dragOffset]: 拖动累计像素, 用于整条内容横向 rubber-band 偏移, 松手弹回 0。
 */
private class FloatingBarAnimator(
    private val scope: CoroutineScope,
    private val tabCount: Int,
    initialIndex: Int,
    private val selectedIndexProvider: () -> Int,
    private val onSelect: (Int) -> Unit,
    private val onReselect: (Int) -> Unit,
) {
    val value = Animatable(initialIndex.toFloat(), 0.001f)
    val press = Animatable(0f, 0.001f)
    val dragOffset = Animatable(0f, 0.001f)
    var touchX by mutableFloatStateOf(0f)
        private set
    var touchY by mutableFloatStateOf(0f)
        private set
    var tabWidthPx: Float = 0f

    private var currentIndex = initialIndex
    private var dragged = false
    private var pendingTarget: Int? = null
    private var releaseJob: kotlinx.coroutines.Job? = null
    private val mutex = MutatorMutex()

    private val valueSpec = spring(dampingRatio = 1f, stiffness = 1000f, visibilityThreshold = 0.001f)
    private val pressSpec = spring(dampingRatio = 1f, stiffness = 1000f, visibilityThreshold = 0.001f)
    private val dragReturnSpec = spring(dampingRatio = 1f, stiffness = 300f, visibilityThreshold = 0.5f)

    private fun maxIndex(): Int = (tabCount - 1).coerceAtLeast(0)

    private fun indexAt(x: Float): Int {
        if (tabWidthPx <= 0f) return currentIndex
        return (x / tabWidthPx).toInt().coerceIn(0, maxIndex())
    }

    /** 外部选中索引变化 (直接滑动 pager / 隐藏 tab 等): 非本次点击占位时同步透镜。 */
    fun syncFromProp(index: Int) {
        val target = pendingTarget
        if (target != null) {
            if (index == target) pendingTarget = null
            return
        }
        val clamped = index.coerceIn(0, maxIndex())
        if (clamped == currentIndex) return
        currentIndex = clamped
        animateValueTo(clamped)
    }

    private fun animateValueTo(index: Int) {
        scope.launch {
            mutex.mutate {
                value.animateTo(index.toFloat(), valueSpec)
            }
        }
    }

    fun onDown(position: Offset) {
        releaseJob?.cancel()
        dragged = false
        touchX = position.x
        touchY = position.y
        scope.launch { press.animateTo(1f, pressSpec) }
        // 按下即预览所点 tab (YunX: 透镜弹簧跟随到触点下方)
        val pressedIndex = indexAt(position.x)
        if (tabWidthPx > 0f) {
            scope.launch {
                value.animateTo(pressedIndex.toFloat(), valueSpec)
            }
        }
    }

    fun onDrag(position: Offset, dx: Float) {
        dragged = true
        touchX = position.x
        touchY = position.y
        if (tabWidthPx <= 0f) return
        // 透镜跟手: 目标值按拖拽距离换算成 tab 单位
        val nextTarget = (value.targetValue + dx / tabWidthPx).coerceIn(0f, maxIndex().toFloat())
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            value.animateTo(nextTarget, valueSpec)
        }
        // 整条内容横向 rubber-band 累计 (松手弹回)
        val nextOffset = dragOffset.value + dx
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            dragOffset.snapTo(nextOffset)
        }
    }

    fun onUp() {
        val targetIndex = value.targetValue.roundToInt().coerceIn(0, maxIndex())
        val selected = selectedIndexProvider()
        val isTap = !dragged
        if (targetIndex != selected || (pendingTarget != null && pendingTarget != targetIndex)) {
            pendingTarget = if (targetIndex != selected) targetIndex else null
            currentIndex = targetIndex
            onSelect(targetIndex)
        } else if (isTap) {
            // 点击当前 tab: 保留 legado 双击 reselect (书架/发现滚顶)
            onReselect(targetIndex)
        } else {
            currentIndex = targetIndex
        }
        settle(targetIndex)
    }

    fun onCancel() {
        settle(currentIndex)
    }

    /** 语义点击 (无障碍/键盘): 直接提交目标 tab 并让透镜带一次按压弹跳。 */
    fun activate(index: Int) {
        val clamped = index.coerceIn(0, maxIndex())
        if (clamped != selectedIndexProvider()) {
            pendingTarget = clamped
            currentIndex = clamped
            onSelect(clamped)
        }
        scope.launch {
            press.animateTo(1f, pressSpec)
            value.animateTo(clamped.toFloat(), valueSpec)
            press.animateTo(0f, pressSpec)
        }
        scope.launch { dragOffset.animateTo(0f, dragReturnSpec) }
    }

    private fun settle(targetIndex: Int) {
        releaseJob?.cancel()
        dragOffset.let { offset ->
            scope.launch { offset.animateTo(0f, dragReturnSpec) }
        }
        releaseJob = scope.launch {
            // 透镜滑到位后再收起按压态 (图标从 1.2 回到 1.0)
            if (abs(value.value - targetIndex) > 0.02f) {
                withTimeoutOrNull(450L) {
                    snapshotFlow { value.value }
                        .first { abs(it - targetIndex) <= 0.02f }
                }
            }
            press.animateTo(0f, pressSpec)
        }
    }
}
