package io.legado.app.ui.main

/*
 * 主界面液态玻璃悬浮底栏 (对齐 YunX 的 FloatingMainBar 视觉与交互):
 *
 * - 悬浮胶囊: 内容层实时录制 → 提高饱和 (1.5) → 轻模糊 (4dp) → 圆角透镜折射 (24dp/24dp),
 *   叠 40% 主题容器色 + 顶部亮/底部淡的 1dp 渐变描边; 无阴影 (与 YunX 一致);
 * - 选中透镜: 隐藏一份全强调色图标行 (按压时整体放大 1.0 → 1.2) 与玻璃背景合成后,
 *   经第二层折射 (10dp/14dp, depthEffect + 0.5 色散) 放大显示 (按压 56 → 78 比例 = 1.3929x),
 *   空闲时是黑/白 10% 的中性底, 按压淡出并叠黑色 3% + 内阴影;
 * - 拖动: 整条胶囊横向 rubber-band 位移 (±4dp), 选中透镜跟手弹簧滑动并放大;
 * - 点按/拖动都能切 tab; 点击当前 tab 触发 reselect (保留 legado 双击滚顶语义);
 * - 按压高光: 3% 白色 Plus + 以透镜中心为圆心的 6% 白色径向光 (半径 = 短边 × 1.2);
 * - 不支持 AGSL/SkSL RuntimeShader 的平台走 YunX 同款纯色兜底 (不透明胶囊 + 15% 强调色选中底)。
 *
 * E-Ink 模式不走本组件, MainScreen 保留原平直白底 MainBottomBar。
 */

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.MutatorMutex
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.lerp
import io.legado.app.constant.BottomNavTag
import io.legado.app.ui.compose.platform.LocalThemeStoreProvider
import io.legado.app.ui.compose.platform.rememberPainter
import io.legado.app.ui.compose.platform.rememberString
import io.legado.app.ui.compose.platform.rememberVisibleNavigationBarHeightPx
import io.legado.app.ui.compose.theme.AppTheme
import io.legado.app.ui.compose.theme.BottomBarGlassParams
import io.legado.app.ui.compose.theme.GlassConfigStore
import io.legado.app.ui.compose.theme.parseGlassColor
import io.legado.app.ui.compose.theme.pressBounce
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch

/** 主界面内容区底部需要让出的额外高度 (悬浮底栏压在内容上方时由各 tab 列表消费)。 */
val LocalMainBottomBarInset = compositionLocalOf { 0.dp }

/** 悬浮底栏是否带独立搜索按钮 (书架顶栏据此隐藏顶部搜索图标, 避免重复入口)。 */
val LocalMainBottomBarHasSearch = compositionLocalOf { false }

/** 主 tab 顶栏浮层占用的内容顶部避让高度 (内容全屏垫在顶栏下方时由列表 contentPadding 消费)。 */
val LocalMainTopBarInset = compositionLocalOf { 0.dp }

/** 悬浮底栏几何: 胶囊高度与离系统导航条的底部留白。 */
@Stable
internal data class FloatingBottomBarMetrics(
    val capsuleHeight: Dp,
    val bottomMargin: Dp,
)

/** 悬浮胶囊最小高度 / 内边距 / 呼吸间距均由 [GlassConfigStore.config.bottomBar] 控制。 */
internal val FloatingBarContentSpacing: Dp
    get() = GlassConfigStore.config.bottomBar.contentSpacingDp.dp

/**
 * 计算悬浮底栏尺寸:
 * - 胶囊高度取配置 bottomBarHeight, 但至少撑得起同款观感 (默认 64dp);
 * - 底部留白对齐 YunX: 手势条取 gestureMarginDp, 三键导航取系统栏高,
 *   中间档取导航高 + midMarginExtraDp。
 */
@Composable
internal fun rememberFloatingBottomBarMetrics(
    barHeight: Int,
    barLabelMode: Int,
    tabCount: Int,
): FloatingBottomBarMetrics {
    val cfg = GlassConfigStore.config.bottomBar
    val density = LocalDensity.current
    val navBottomPx = rememberVisibleNavigationBarHeightPx()
    val navBottomDp = with(density) { navBottomPx.toDp() }
    val bottomMargin = when {
        navBottomDp <= cfg.gestureThresholdDp.dp -> cfg.gestureMarginDp.dp
        navBottomDp >= cfg.threeButtonThresholdDp.dp -> navBottomDp
        else -> navBottomDp + cfg.midMarginExtraDp.dp
    }
    // 悬浮底栏始终显示图标下方文字, 胶囊高度至少取配置最小高度
    val capsuleHeight = maxOf(barHeight.dp, cfg.minHeightDp.dp)
    return remember(capsuleHeight, bottomMargin) {
        FloatingBottomBarMetrics(capsuleHeight, bottomMargin)
    }
}

/** 内容区底部总避让: 胶囊 + 底部留白 + 呼吸间距。 */
internal fun FloatingBottomBarMetrics.contentBottomInset(): Dp =
    capsuleHeight + bottomMargin + GlassConfigStore.config.bottomBar.contentSpacingDp.dp

/**
 * 主内容层捕获器: 由内容容器挂 [captureMainBackdrop] 录制到 [layer],
 * 悬浮底栏在绘制时实时采样 [layer] (带偏移对齐 + 模糊/折射) 作为玻璃背景。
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

/** 隐藏图标行 (透镜用全强调色副本) 的内容录制层。 */
@Stable
private class LensIconsBackdrop(
    val layer: GraphicsLayer,
) {
    var originInWindow: Offset? by mutableStateOf(null)
    var hasContent: Boolean = false
}

@Composable
private fun rememberLensIconsBackdrop(): LensIconsBackdrop {
    val layer = rememberGraphicsLayer()
    return remember(layer) { LensIconsBackdrop(layer) }
}

private fun Modifier.captureLensIcons(backdrop: LensIconsBackdrop): Modifier =
    then(LensIconsElement(backdrop))

private class LensIconsElement(
    val backdrop: LensIconsBackdrop,
) : ModifierNodeElement<LensIconsNode>() {
    override fun create(): LensIconsNode = LensIconsNode(backdrop)

    override fun update(node: LensIconsNode) {
        node.backdrop = backdrop
        node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "captureLensIcons"
        properties["backdrop"] = backdrop
    }

    override fun equals(other: Any?): Boolean = other is LensIconsElement && other.backdrop == backdrop

    override fun hashCode(): Int = backdrop.hashCode()
}

private class LensIconsNode(
    var backdrop: LensIconsBackdrop,
) : Modifier.Node(),
    DrawModifierNode,
    GlobalPositionAwareModifierNode {

    override fun ContentDrawScope.draw() {
        // 只录进图标层, 不向可见画布绘制 (隐藏副本不需要 alpha(0) 层, 也避免被跳过)
        val contentScope = this
        backdrop.layer.record {
            with(contentScope) { drawContent() }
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
    /** 右上角/底栏最右侧独立搜索圆钮点击 (MainRoute 推入 Search 路由) */
    onSearchClick: () -> Unit = {},
    /** 内容 pager 连续页面位置 (currentPage + currentPageOffsetFraction): 横向滑页时透镜跟手移动 */
    pagePositionProvider: () -> Float = { 0f },
    /** 内容 pager 是否正在滚动 (拖动/惯性): 滚动期间透镜保持折射放大效果 */
    pagerScrollProvider: () -> Boolean = { false },
) {
    val colors = rememberMainNavColors()
    val barCfg = GlassConfigStore.config.bottomBar
    val blurSigmaScale = GlassConfigStore.config.global.blurSigmaScale
    val selectedTint = parseGlassColor(barCfg.selectedColorHex, colors.accent)
    val unselectedTint = parseGlassColor(barCfg.unselectedColorHex, colors.item)
    val themeStore = LocalThemeStoreProvider.current
    val isDark = AppTheme.colors.isDark
    val glassSupported = isGlassLiquidSupported()
    val density = LocalDensity.current
    val metrics = rememberFloatingBottomBarMetrics(barHeight, labelMode, tags.size)
    val capsuleHeight = metrics.capsuleHeight
    val innerPadding = barCfg.innerPaddingDp.dp
    val labels = tags.map { rememberString(it.navLabelKey()) }
    val textMeasurer = rememberTextMeasurer()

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

    // 内容 pager 横向滑动时同步显示透镜效果 (与底栏按压同一套折射/放大/图标 1.2x)
    // 触发门槛: 从滑动起点位移达到页面宽度的 1/3 才触发; 触发后保持到本次滑动结束,
    // 点击/轻扫不足 1/3 不再触发底部透镜效果 (避免误触)。
    val pagerPress = remember { Animatable(0f, 0.001f) }
    val currentPagerScrollProvider by rememberUpdatedState(pagerScrollProvider)
    val currentPagePositionProvider by rememberUpdatedState(pagePositionProvider)
    LaunchedEffect(animator) {
        var anchor = Float.NaN
        var triggered = false
        snapshotFlow {
            val scrolling = currentPagerScrollProvider()
            val position = currentPagePositionProvider()
            if (!scrolling) {
                anchor = Float.NaN
                triggered = false
                false
            } else {
                if (anchor.isNaN()) anchor = position.roundToInt().toFloat()
                if (!triggered && abs(position - anchor) >= barCfg.pagerTriggerFraction) triggered = true
                triggered
            }
        }.collect { active ->
            pagerPress.animateTo(
                targetValue = if (active) 1f else 0f,
                animationSpec = spring(
                    dampingRatio = barCfg.pagerSpringDamping,
                    stiffness = barCfg.pagerSpringStiffness,
                    visibilityThreshold = 0.001f,
                ),
            )
        }
    }
    val effectivePressProvider: () -> Float = { maxOf(animator.press.value, pagerPress.value) }
    val effectiveValueProvider: () -> Float = {
        if (pagerPress.value > 0.01f && animator.press.value < 0.01f && !animator.hasPendingTarget) {
            // 已触发滑页透镜: 透镜位置严格跟随 pager 连续进度 (含松手回弹动画)
            currentPagePositionProvider()
        } else {
            animator.value.value
        }
    }

    // 主题容器色近似 MIUIX surfaceContainer: 浅色偏白磨砂 / 深色底微提亮
    val opaqueBase = themeStore.backgroundColor.copy(alpha = 1f)
    val surfaceContainer = if (isDark) {
        lerpColor(opaqueBase, Color.White, barCfg.containerTintDarkWhiteMix)
    } else {
        lerpColor(opaqueBase, Color.White, barCfg.containerTintLightWhiteMix)
    }
    val containerColor = if (glassSupported) {
        surfaceContainer.copy(alpha = barCfg.containerTintAlpha)
    } else {
        surfaceContainer
    }

    val innerPadPx = with(density) { innerPadding.toPx() }
    val rubberBandPx = with(density) { barCfg.rubberBandDp.dp.toPx() }
    val barPressExtraPx = with(density) { barCfg.pressScaleExtraDp.dp.toPx() }
    val blurRadiusPx = with(density) { barCfg.blurRadiusDp.dp.toPx() }
    val barRefractionHeightPx = with(density) { barCfg.refractionHeightDp.dp.toPx() }
    val barRefractionAmountPx = with(density) { barCfg.refractionAmountDp.dp.toPx() }
    val lensRefractionHeightPx = with(density) { barCfg.lensRefractionHeightDp.dp.toPx() }
    val lensRefractionAmountPx = with(density) { barCfg.lensRefractionAmountDp.dp.toPx() }
    val barPadPx = ceil(barRefractionAmountPx).toInt() + 2
    val lensPadPx = ceil(lensRefractionAmountPx).toInt() + 2
    val lensHeightPx = with(density) { (capsuleHeight - innerPadding * 2).toPx() }
    val innerShadowHeightPx = with(density) { barCfg.lensInnerShadowHeightDp.dp.toPx() }
    val rimStrokePx = with(density) { barCfg.rimWidthDp.dp.toPx() }
    val rimColors = listOf(
        Color.White.copy(alpha = if (isDark) barCfg.rimTopAlphaDark else barCfg.rimTopAlphaLight),
        Color.White.copy(alpha = if (isDark) barCfg.rimBottomAlphaDark else barCfg.rimBottomAlphaLight),
    )

    val barBackdropLayer = rememberGraphicsLayer()
    val lensInputLayer = rememberGraphicsLayer()
    val iconsBackdrop = rememberLensIconsBackdrop()

    var totalWidthPx by remember { mutableFloatStateOf(0f) }
    var capsuleOrigin by remember { mutableStateOf<Offset?>(null) }
    val tabWidthPx = if (tags.isEmpty()) 0f else (totalWidthPx - innerPadPx * 2f) / tags.size

    BoxWithConstraints(
        modifier = modifier.fillMaxWidth().padding(bottom = metrics.bottomMargin),
    ) {
        val horizontalBarPadding = barCfg.barRowPaddingDp.dp
        val searchButtonSize = capsuleHeight * barCfg.searchButtonSizeScale
        val searchGap = barCfg.searchGapDp.dp
        val searchIconSize = iconSize.dp * barCfg.searchIconSizeScale
        val availableCapsuleWidth =
            (maxWidth - horizontalBarPadding * 2 - searchButtonSize - searchGap).coerceAtLeast(0.dp)
        val measuredLabelWidth = remember(labels, textMeasurer, barCfg.tabLabelFontSizeSp) {
            labels.maxOfOrNull {
                textMeasurer.measure(it, TextStyle(fontSize = barCfg.tabLabelFontSizeSp.sp)).size.width
            } ?: 0
        }
        val labelWidthDp = with(density) { measuredLabelWidth.toDp() }
        val desiredTabWidth = maxOf(barCfg.minTabWidthDp.dp, labelWidthDp + barCfg.labelExtraWidthDp.dp)
        val maxTabWidth = if (tags.isEmpty()) 0.dp else {
            ((availableCapsuleWidth - innerPadding * 2) / tags.size).coerceAtLeast(0.dp)
        }
        val tabWidthDp =
            if (maxTabWidth > 0.dp) minOf(desiredTabWidth, maxTabWidth) else desiredTabWidth
        val targetCapsuleWidth = (tabWidthDp * tags.size + innerPadding * 2).coerceAtLeast(0.dp)
        val capsuleWidthDp by animateDpAsState(
            targetValue = targetCapsuleWidth,
            animationSpec = spring(
                dampingRatio = barCfg.capsuleWidthDamping,
                stiffness = barCfg.capsuleWidthStiffness,
            ),
            label = "floatingBarCapsuleWidth",
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = horizontalBarPadding),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(capsuleWidthDp).height(capsuleHeight)) {
        // 胶囊主体 (背景 + 可见图标 + 隐藏图标副本), 按压缩放 1 + 16dp/宽度, 拖动时整体 rubber-band 偏移
        Box(
            Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    if (coords.size.width > 0) {
                        capsuleOrigin = coords.positionInWindow()
                    }
                }
                .graphicsLayer {
                    val press = animator.press.value
                    translationX = panelOffsetPx(
                        dragOffset = animator.dragOffset.value,
                        totalWidthPx = totalWidthPx,
                        rubberBandPx = rubberBandPx,
                    )
                    val s = if (glassSupported) {
                        1f + barPressExtraPx / size.width.toFloat().coerceAtLeast(1f) * press
                    } else {
                        1f
                    }
                    scaleX = s
                    scaleY = s
                }
                // 悬浮胶囊外缘投影 (YunX 同款观感需要底部悬浮层次; E-Ink 不进入本组件)
                .shadow(
                    elevation = barCfg.shadowElevationDp.dp,
                    shape = CircleShape,
                    clip = false,
                    ambientColor = Color.Black.copy(alpha = barCfg.shadowAmbientAlpha),
                    spotColor = Color.Black.copy(alpha = barCfg.shadowSpotAlpha),
                )
                .clip(CircleShape)
                .drawBehind {
                    val press = animator.press.value
                    val lensValue = animator.value.value

                    if (glassSupported) {
                        val contentOrigin = backdrop.originInWindow
                        val capsuleOriginNow = capsuleOrigin
                        if (backdrop.hasContent && contentOrigin != null && capsuleOriginNow != null) {
                            val delta = contentOrigin - capsuleOriginNow
                            val layerW = size.width.roundToInt() + barPadPx * 2
                            val layerH = size.height.roundToInt() + barPadPx * 2
                            val effect = createGlassBarEffect(
                                widthPx = size.width,
                                heightPx = size.height,
                                paddingPx = barPadPx.toFloat(),
                                cornerRadiusPx = size.height / 2f,
                                blurRadiusPx = blurRadiusPx,
                                saturation = barCfg.saturation,
                                refractionHeightPx = barRefractionHeightPx,
                                refractionAmountPx = barRefractionAmountPx,
                                depthEffect = barCfg.depthEffect,
                                chromaticAberration = barCfg.chromaticAberration,
                                blurSigmaScale = blurSigmaScale,
                            )
                            if (effect != null) {
                                barBackdropLayer.renderEffect = effect
                                barBackdropLayer.record(IntSize(layerW, layerH)) {
                                    translate(barPadPx + delta.x, barPadPx + delta.y) {
                                        drawLayer(backdrop.layer)
                                    }
                                }
                                translate(-barPadPx.toFloat(), -barPadPx.toFloat()) {
                                    drawLayer(barBackdropLayer)
                                }
                            }
                        }
                        // 40% 表面容器染色
                        drawRoundRect(
                            color = containerColor,
                            cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                        )
                        // 按压高光: 白色 Plus + 以选中透镜中心为圆心的径向光
                        if (press > 0.001f) {
                            drawRect(
                                color = Color.White.copy(alpha = barCfg.pressWhiteAlpha * press),
                                blendMode = BlendMode.Plus,
                            )
                            val glow = Color.White.copy(alpha = barCfg.pressRadialGlowAlpha * press)
                            val center = Offset(
                                x = innerPadPx + (lensValue + 0.5f) * tabWidthPx,
                                y = size.height / 2f,
                            )
                            drawRect(
                                brush = Brush.radialGradient(
                                    colors = listOf(glow, glow, Color.Transparent),
                                    center = center,
                                    radius = size.minDimension * barCfg.pressRadialGlowRadiusScale,
                                ),
                                blendMode = BlendMode.Plus,
                            )
                        }
                        // 玻璃胶囊渐变描边 (顶部亮、底部淡)
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = rimColors,
                                startY = 0f,
                                endY = size.height,
                            ),
                            cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                            style = Stroke(width = rimStrokePx),
                        )
                    } else {
                        // 无 RuntimeShader: YunX 同款不透明胶囊兜底
                        drawRoundRect(
                            color = containerColor,
                            cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                        )
                    }
                },
            contentAlignment = Alignment.TopStart,
        ) {
            // 可见导航行 (正常配色: 选中 accent / 未选 item)
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { coords ->
                        val width = coords.size.width.toFloat()
                        if (width > 0f) {
                            if (width != totalWidthPx) totalWidthPx = width
                            animator.contentInsetPx = innerPadPx
                            animator.tabWidthPx = (width - innerPadPx * 2f) / tags.size.coerceAtLeast(1)
                        }
                    }
                    .selectableGroup()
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
                                            animator.onDrag(slopAccum)
                                        }
                                    } else {
                                        animator.onDrag(dx)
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
                    .padding(innerPadding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tags.forEachIndexed { index, tag ->
                    val selected = index == selectedIndex
                    FloatingBarItem(
                        tag = tag,
                        label = labels.getOrElse(index) { "" },
                        selected = selected,
                        tint = if (selected) selectedTint else unselectedTint,
                        showLabel = true,
                        iconSize = iconSize,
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

            // 隐藏的全强调色图标行: 录制进 iconsBackdrop 供选中透镜采样放大
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(vertical = innerPadding)
                    .captureLensIcons(iconsBackdrop)
                    .padding(horizontal = innerPadding)
                    .clearAndSetSemantics {},
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tags.forEachIndexed { index, tag ->
                    val selected = index == selectedIndex
                    LensBarItem(
                        tag = tag,
                        label = labels.getOrElse(index) { "" },
                        selected = selected,
                        showLabel = true,
                        iconSize = iconSize,
                        tint = selectedTint,
                        scaleProvider = { lerp(1f, barCfg.lensIconPressScale, effectivePressProvider()) },
                    )
                }
            }
        }

        // 选中透镜 (叠加在胶囊之上, 不被胶囊形状裁剪: 按压放大可溢出胶囊上下边)
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    drawGlassLens(
                        glassSupported = glassSupported,
                        barCfg = barCfg,
                        accentColor = selectedTint,
                        blurSigmaScale = blurSigmaScale,
                        isDark = isDark,
                        containerColor = containerColor,
                        animator = animator,
                        lensValueProvider = effectiveValueProvider,
                        pressProvider = effectivePressProvider,
                        tabWidthPx = tabWidthPx,
                        lensHeightPx = lensHeightPx,
                        innerPadPx = innerPadPx,
                        totalWidthPx = totalWidthPx,
                        rubberBandPx = rubberBandPx,
                        capsuleOrigin = capsuleOrigin,
                        backdrop = backdrop,
                        iconsBackdrop = iconsBackdrop,
                        barBackdropLayer = barBackdropLayer,
                        barPadPx = barPadPx,
                        lensInputLayer = lensInputLayer,
                        lensPadPx = lensPadPx,
                        lensRefractionHeightPx = lensRefractionHeightPx,
                        lensRefractionAmountPx = lensRefractionAmountPx,
                        innerShadowHeightPx = innerShadowHeightPx,
                    )
                },
        )
            }
            Spacer(Modifier.width(searchGap))
            val searchInteraction = remember { MutableInteractionSource() }
            val searchLabel = rememberString("search")
            val searchBackdropLayer = rememberGraphicsLayer()
            var searchOrigin by remember { mutableStateOf<Offset?>(null) }
            Box(
                modifier = Modifier
                    .size(searchButtonSize)
                    .onGloballyPositioned { coords ->
                        if (coords.size.width > 0) searchOrigin = coords.positionInWindow()
                    }
                    .pressBounce(searchInteraction)
                    .shadow(
                        elevation = barCfg.shadowElevationDp.dp,
                        shape = CircleShape,
                        clip = false,
                        ambientColor = Color.Black.copy(alpha = barCfg.shadowAmbientAlpha),
                        spotColor = Color.Black.copy(alpha = barCfg.shadowSpotAlpha),
                    )
                    .clip(CircleShape)
                    .drawBehind {
                        if (glassSupported) {
                            val contentOrigin = backdrop.originInWindow
                            val originNow = searchOrigin
                            if (backdrop.hasContent && contentOrigin != null && originNow != null) {
                                val delta = contentOrigin - originNow
                                val layerW = ceil(size.width).toInt() + barPadPx * 2
                                val layerH = ceil(size.height).toInt() + barPadPx * 2
                                val effect = createGlassBarEffect(
                                    widthPx = size.width,
                                    heightPx = size.height,
                                    paddingPx = barPadPx.toFloat(),
                                    cornerRadiusPx = size.height / 2f,
                                    blurRadiusPx = blurRadiusPx,
                                    saturation = barCfg.saturation,
                                    refractionHeightPx = barRefractionHeightPx,
                                    refractionAmountPx = barRefractionAmountPx,
                                    depthEffect = barCfg.depthEffect,
                                    chromaticAberration = barCfg.chromaticAberration,
                                    blurSigmaScale = blurSigmaScale,
                                )
                                if (effect != null) {
                                    searchBackdropLayer.renderEffect = effect
                                    searchBackdropLayer.record(IntSize(layerW, layerH)) {
                                        translate(barPadPx + delta.x, barPadPx + delta.y) {
                                            drawLayer(backdrop.layer)
                                        }
                                    }
                                    translate(-barPadPx.toFloat(), -barPadPx.toFloat()) {
                                        drawLayer(searchBackdropLayer)
                                    }
                                }
                            }
                            // 与悬浮底栏胶囊完全一致的 40% 表面染色 + 1dp 渐变白边
                            drawRoundRect(
                                color = containerColor,
                                cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                            )
                            drawRoundRect(
                                brush = Brush.verticalGradient(
                                    colors = rimColors,
                                    startY = 0f,
                                    endY = size.height,
                                ),
                                cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                                style = Stroke(width = rimStrokePx),
                            )
                        } else {
                            drawRoundRect(
                                color = containerColor,
                                cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                            )
                        }
                    }
                    .clickable(
                        interactionSource = searchInteraction,
                        indication = LocalIndication.current,
                        role = Role.Button,
                        onClick = onSearchClick,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(
                        barCfg.searchLabelSpacingDp.dp,
                        Alignment.CenterVertically,
                    ),
                ) {
                    Icon(
                        painter = rememberPainter("ic_search"),
                        contentDescription = searchLabel,
                        tint = unselectedTint,
                        modifier = Modifier.size(searchIconSize),
                    )
                    Text(
                        text = searchLabel,
                        color = unselectedTint,
                        fontSize = barCfg.searchLabelFontSizeSp.sp,
                        lineHeight = barCfg.searchLabelLineHeightSp.sp,
                        maxLines = 1,
                        softWrap = false,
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
 * 选中透镜绘制:
 * 1. 合成源 = 胶囊玻璃背景 (已模糊/折射后的内容) + 40% 容器染色 + 隐藏全强调色图标行;
 * 2. 按压时对该源叠第二层折射 (10dp/14dp + depthEffect + 0.5 色散) 并放大到 78/56 ≈ 1.3929x;
 * 3. 叠选中底 (空闲黑/白 10%, 按压淡出至黑 3%) 与顶部 8dp 内阴影。
 */
private fun DrawScope.drawGlassLens(
    glassSupported: Boolean,
    barCfg: BottomBarGlassParams,
    accentColor: Color,
    blurSigmaScale: Float,
    isDark: Boolean,
    containerColor: Color,
    animator: FloatingBarAnimator,
    lensValueProvider: () -> Float,
    pressProvider: () -> Float,
    tabWidthPx: Float,
    lensHeightPx: Float,
    innerPadPx: Float,
    totalWidthPx: Float,
    rubberBandPx: Float,
    capsuleOrigin: Offset?,
    backdrop: MainBackdrop,
    iconsBackdrop: LensIconsBackdrop,
    barBackdropLayer: GraphicsLayer,
    barPadPx: Int,
    lensInputLayer: GraphicsLayer,
    lensPadPx: Int,
    lensRefractionHeightPx: Float,
    lensRefractionAmountPx: Float,
    innerShadowHeightPx: Float,
) {
    if (tabWidthPx <= 0f || lensHeightPx <= 0f) return
    val lensValue = lensValueProvider()
    val press = pressProvider()
    val dragOffset = animator.dragOffset.value
    val panelOffset = panelOffsetPx(dragOffset, totalWidthPx, rubberBandPx)
    val lensW = tabWidthPx
    val lensH = lensHeightPx
    val lensLeftRel = innerPadPx + lensValue * tabWidthPx
    val lensTop = innerPadPx
    val lensLeftVisual = lensLeftRel + panelOffset

    if (!glassSupported) {
        // YunX 非 shader 兜底: 强调色胶囊底
        drawRoundRect(
            color = accentColor.copy(alpha = barCfg.lensFallbackAccentAlpha),
            topLeft = Offset(lensLeftVisual, lensTop),
            size = Size(lensW, lensH),
            cornerRadius = CornerRadius(lensH / 2f, lensH / 2f),
        )
        return
    }

    val capsuleOriginNow = capsuleOrigin ?: return
    val lensPadF = lensPadPx.toFloat()
    val barPadF = barPadPx.toFloat()
    val layerW = ceil(lensW).toInt().coerceAtLeast(1) + lensPadPx * 2
    val layerH = ceil(lensH).toInt().coerceAtLeast(1) + lensPadPx * 2
    val lensWindowX = capsuleOriginNow.x + lensLeftRel
    val lensWindowY = capsuleOriginNow.y + lensTop
    val iconsOrigin = iconsBackdrop.originInWindow

    // 合成透镜源图像
    lensInputLayer.record(IntSize(layerW, layerH)) {
        // 1) 胶囊玻璃背景 (已模糊 + 提高饱和 + 胶囊级折射) 对齐到透镜局部
        translate(lensPadF - barPadF - lensLeftRel, lensPadF - barPadF - lensTop) {
            drawLayer(barBackdropLayer)
        }
        // 2) 40% 表面容器染色, 只覆盖透镜元素矩形
        drawRect(
            color = containerColor,
            topLeft = Offset(lensPadF, lensPadF),
            size = Size(lensW, lensH),
        )
        // 3) 隐藏强调色图标行按窗口坐标对齐
        if (iconsBackdrop.hasContent && iconsOrigin != null) {
            translate(
                lensPadF + iconsOrigin.x - lensWindowX,
                lensPadF + iconsOrigin.y - lensWindowY,
            ) {
                drawLayer(iconsBackdrop.layer)
            }
        }
        // 4) 透镜内的按压高光 (与可见胶囊同一圆心, 相对透镜)
        if (press > 0.001f) {
            val glow = Color.White.copy(alpha = barCfg.pressRadialGlowAlpha * press)
            val center = Offset(lensPadF + lensW / 2f, lensPadF + lensH / 2f)
            drawRect(
                color = Color.White.copy(alpha = barCfg.pressWhiteAlpha * press),
                topLeft = Offset(lensPadF, lensPadF),
                size = Size(lensW, lensH),
                blendMode = BlendMode.Plus,
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(glow, glow, Color.Transparent),
                    center = center,
                    radius = lensH * barCfg.pressRadialGlowRadiusScale,
                ),
                topLeft = Offset(lensPadF, lensPadF),
                size = Size(lensW, lensH),
                blendMode = BlendMode.Plus,
            )
        }
    }

    // 按压时叠第二层折射 + 色散; 未按压不折射 (YunX lens() 在 refractionHeight<=0 时直接跳过)
    val lensEffectFactor = if (barCfg.lensRefractOnPressOnly) press else 1f
    lensInputLayer.renderEffect = if (lensEffectFactor > 0.001f) {
        createGlassLensEffect(
            widthPx = lensW,
            heightPx = lensH,
            paddingPx = lensPadF,
            cornerRadiusPx = lensH / 2f,
            refractionHeightPx = lensRefractionHeightPx * lensEffectFactor,
            refractionAmountPx = lensRefractionAmountPx * lensEffectFactor,
            blurRadiusPx = barCfg.lensBlurRadiusDp.dp.toPx(),
            saturation = barCfg.lensSaturation,
            depthEffect = barCfg.lensDepthEffect,
            chromaticAberration = barCfg.lensChromaticAberration,
            blurSigmaScale = blurSigmaScale,
        )
    } else {
        null
    }

    val lensScale = lerp(1f, barCfg.lensPressScale, press)
    val lensCenter = Offset(lensLeftVisual + lensW / 2f, lensTop + lensH / 2f)
    val pillPath = Path().apply {
        addRoundRect(
            RoundRect(
                Rect(lensLeftVisual, lensTop, lensLeftVisual + lensW, lensTop + lensH),
                CornerRadius(lensH / 2f, lensH / 2f),
            )
        )
    }
    val surfaceTint = if (isDark) {
        Color.White.copy(alpha = barCfg.lensSurfaceTintAlphaDark)
    } else {
        Color.Black.copy(alpha = barCfg.lensSurfaceTintAlphaLight)
    }

    withTransform({
        scale(lensScale, lensScale, pivot = lensCenter)
    }) {
        clipPath(pillPath) {
            translate(lensLeftVisual - lensPadF, lensTop - lensPadF) {
                drawLayer(lensInputLayer)
            }
            // 选中透镜表面染色: 空闲 10% 中性底, 按压淡出
            drawRect(
                color = surfaceTint,
                topLeft = Offset(lensLeftVisual, lensTop),
                size = Size(lensW, lensH),
                alpha = (1f - press).coerceIn(0f, 1f),
            )
            drawRect(
                color = Color.Black.copy(alpha = barCfg.lensPressedOverlayAlpha * press),
                topLeft = Offset(lensLeftVisual, lensTop),
                size = Size(lensW, lensH),
            )
            // 内阴影: 按压时顶部 8dp × press 的黑色投影
            if (press > 0.001f) {
                val shadowHeight = innerShadowHeightPx * press
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = barCfg.lensInnerShadowAlpha * press),
                            Color.Transparent,
                        ),
                        startY = lensTop,
                        endY = lensTop + shadowHeight,
                    ),
                    topLeft = Offset(lensLeftVisual, lensTop),
                    size = Size(lensW, lensH),
                )
            }
        }
    }
}

@Composable
private fun RowScope.FloatingBarItem(
    tag: String,
    label: String,
    selected: Boolean,
    tint: Color,
    showLabel: Boolean,
    iconSize: Int,
    onItemClick: () -> Unit,
) {
    val painter = rememberPainter(tag.navIconKey(selected))
    val barCfg = GlassConfigStore.config.bottomBar
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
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
        verticalArrangement = Arrangement.spacedBy(
            barCfg.tabVerticalSpacingDp.dp,
            Alignment.CenterVertically,
        ),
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
                fontSize = barCfg.tabLabelFontSizeSp.sp,
                lineHeight = barCfg.tabLabelLineHeightSp.sp,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Visible,
            )
        }
    }
}

/** 隐藏副本行里的图标项: 统一强调色, 按压时整体放大到 1.2 (不参与语义/焦点/点击)。 */
@Composable
private fun RowScope.LensBarItem(
    tag: String,
    label: String,
    selected: Boolean,
    showLabel: Boolean,
    iconSize: Int,
    tint: Color,
    scaleProvider: () -> Float,
) {
    val painter = rememberPainter(tag.navIconKey(selected))
    val barCfg = GlassConfigStore.config.bottomBar
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .graphicsLayer {
                val s = scaleProvider()
                scaleX = s
                scaleY = s
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(
            barCfg.tabVerticalSpacingDp.dp,
            Alignment.CenterVertically,
        ),
    ) {
        Icon(
            painter = painter,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(iconSize.dp),
        )
        if (showLabel) {
            Text(
                text = label,
                color = tint,
                fontSize = barCfg.tabLabelFontSizeSp.sp,
                lineHeight = barCfg.tabLabelLineHeightSp.sp,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Visible,
            )
        }
    }
}

// 复用 MainNavItem 的资源键映射 (保持图标/文案与原底栏一致)
private fun String.navLabelKey(): String = when (this) {
    BottomNavTag.HOME -> "home"
    BottomNavTag.BOOKSHELF -> "bookshelf"
    BottomNavTag.DISCOVERY -> "discovery"
    else -> "my"
}

private fun String.navIconKey(selected: Boolean): String = when (this) {
    BottomNavTag.HOME ->
        if (selected) "ic_bottom_home_s" else "ic_bottom_home_e"
    BottomNavTag.BOOKSHELF ->
        if (selected) "ic_bottom_books_s" else "ic_bottom_books_e"
    BottomNavTag.DISCOVERY ->
        if (selected) "ic_bottom_explore_s" else "ic_bottom_explore_e"
    else ->
        if (selected) "ic_bottom_person_s" else "ic_bottom_person_e"
}

/**
 * 悬浮底栏动画与手势状态机 (对齐 YunX DampedDragAnimation 的交互语义):
 *
 * - [value]: 透镜位置 (tab 单位), 弹簧跟随手指/点击目标;
 * - [press]: 按压缩放进度 0..1;
 * - [dragOffset]: 拖动累计像素, 用于整条胶囊横向 rubber-band 偏移, 松手弹回 0。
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
    var tabWidthPx: Float = 0f
    var contentInsetPx: Float = 0f

    private var currentIndex = initialIndex
    private var dragged = false
    private var pendingTarget: Int? = null
    val hasPendingTarget: Boolean get() = pendingTarget != null
    private var releaseJob: Job? = null
    private val mutex = MutatorMutex()

    private fun cfg(): BottomBarGlassParams = GlassConfigStore.config.bottomBar

    private fun valueSpec() = spring(
        dampingRatio = cfg().valueSpringDamping,
        stiffness = cfg().valueSpringStiffness,
        visibilityThreshold = 0.001f,
    )

    private fun pressSpec() = spring(
        dampingRatio = cfg().pressSpringDamping,
        stiffness = cfg().pressSpringStiffness,
        visibilityThreshold = 0.001f,
    )

    // 松手回弹时长缩短为最初(刚度1000)的 3/5: 过阻尼弹簧周期 T ∝ 1/sqrt(stiffness),
    // 刚度按 1/0.6^2 ≈ 2.7778 放大: 1000 -> 2777.8, 300 -> 833.3 (均可在配置中调整)
    private fun releaseValueSpec() = spring(
        dampingRatio = cfg().releaseSpringDamping,
        stiffness = cfg().releaseSpringStiffness,
        visibilityThreshold = 0.001f,
    )

    private fun releasePressSpec() = spring(
        dampingRatio = cfg().releaseSpringDamping,
        stiffness = cfg().releaseSpringStiffness,
        visibilityThreshold = 0.001f,
    )

    private fun dragReturnSpec() = spring(
        dampingRatio = cfg().dragReturnSpringDamping,
        stiffness = cfg().dragReturnSpringStiffness,
        visibilityThreshold = 0.5f,
    )

    private fun maxIndex(): Int = (tabCount - 1).coerceAtLeast(0)

    private fun indexAt(x: Float): Int {
        if (tabWidthPx <= 0f) return currentIndex
        return ((x - contentInsetPx) / tabWidthPx).toInt().coerceIn(0, maxIndex())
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
                value.animateTo(index.toFloat(), valueSpec())
            }
        }
    }

    fun onDown(position: Offset) {
        releaseJob?.cancel()
        dragged = false
        scope.launch { press.animateTo(1f, pressSpec()) }
        val pressedIndex = indexAt(position.x)
        if (tabWidthPx > 0f) {
            scope.launch {
                value.animateTo(pressedIndex.toFloat(), valueSpec())
            }
        }
    }

    fun onDrag(dx: Float) {
        dragged = true
        if (tabWidthPx <= 0f) return
        val nextTarget = (value.targetValue + dx / tabWidthPx).coerceIn(0f, maxIndex().toFloat())
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            value.animateTo(nextTarget, valueSpec())
        }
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
            press.animateTo(1f, pressSpec())
            value.animateTo(clamped.toFloat(), valueSpec())
            press.animateTo(0f, pressSpec())
        }
        scope.launch { dragOffset.animateTo(0f, dragReturnSpec()) }
    }

    private fun settle(targetIndex: Int) {
        releaseJob?.cancel()
        scope.launch { dragOffset.animateTo(0f, dragReturnSpec()) }
        val settleCfg = cfg()
        releaseJob = scope.launch {
            val target = targetIndex.toFloat()
            // 松手后透镜弹回最近页面整数位
            launch { value.animateTo(target, releaseValueSpec()) }
            // 剩余距离足够小时开始收起按压态, 避免视觉悬停
            if (abs(value.value - target) > settleCfg.settlePressDistance) {
                withTimeoutOrNull(settleCfg.settlePressTimeoutMs.toLong()) {
                    snapshotFlow { value.value }.first {
                        abs(it - target) <= settleCfg.settlePressDistance
                    }
                }
            }
            press.animateTo(0f, releasePressSpec())
        }
    }
}
