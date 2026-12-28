package io.legado.app.ui.compose.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import io.legado.app.ui.compose.platform.rememberWindowScreenOffset

/**
 * 通用液态玻璃背景源: 录制指定内容区域, 供玻璃组件通过运行时着色器实时采样
 * (折射 / 色散 / 模糊 / 饱和), 与悬浮底栏同一套光学管线。
 *
 * - [consumers] > 0 时才录制 (没有玻璃消费方时零开销);
 * - [originInScreen] 保存录制区域左上角的屏幕坐标, 跨窗口对齐 Dialog / Popup;
 * - [isRecording] 录制期间为 true, 玻璃组件在录制自身内容时退化为普通绘制, 避免递归采样。
 */
@Stable
class LiquidGlassBackdrop internal constructor(
    internal val layer: GraphicsLayer,
) {
    internal var originInScreen: Offset? by mutableStateOf(null)
    /** 录制该背景的窗口在屏幕上的偏移 (用于判定跨窗口采样, 避免不同窗口间绘制 RenderNode 崩溃) */
    internal var captureWindowOffset: Offset = Offset.Zero
    internal var hasContent: Boolean = false
    internal var isRecording: Boolean = false
    internal var consumers by mutableIntStateOf(0)

    internal fun acquire() {
        consumers++
    }

    internal fun release() {
        if (consumers > 0) consumers--
    }
}

/** 当前组合可用的液态玻璃背景源 (由根页面或阅读页提供); null 时玻璃组件走程序化兜底。 */
val LocalLiquidGlassBackdrop = compositionLocalOf<LiquidGlassBackdrop?> { null }

/**
 * 跨窗口玻璃可用的页面快照 (主窗口内容转成位图后传入独立 Dialog 窗口)。
 *
 * Dialog 窗口不能直接采样主窗口 RenderNode (会触发 native 崩溃); 把主窗口阅读内容
 * 截成 ImageBitmap 后在窗口内绘制, 既安全又能让弹窗/二级菜单呈现真实的折射与扭曲。
 */
class GlassBitmapBackdrop(
    val image: ImageBitmap,
    val originInScreen: Offset,
)

val LocalGlassBitmapBackdrop = compositionLocalOf<GlassBitmapBackdrop?> { null }

@Composable
fun rememberLiquidGlassBackdrop(): LiquidGlassBackdrop {
    val layer = rememberGraphicsLayer()
    return remember(layer) { LiquidGlassBackdrop(layer) }
}

/**
 * 把本容器的内容录制进 [backdrop] (仅当有玻璃组件正在消费时录制) 并记录屏幕位置。
 */
@Composable
fun Modifier.captureLiquidGlassBackdrop(
    backdrop: LiquidGlassBackdrop,
    backgroundColor: Color = Color.Transparent,
): Modifier {
    val screenOffset by rememberWindowScreenOffset()
    return then(LiquidGlassCaptureElement(backdrop, backgroundColor, screenOffset))
}

private class LiquidGlassCaptureElement(
    val backdrop: LiquidGlassBackdrop,
    val backgroundColor: Color,
    val screenOffset: Offset,
) : ModifierNodeElement<LiquidGlassCaptureNode>() {
    override fun create(): LiquidGlassCaptureNode =
        LiquidGlassCaptureNode(backdrop, backgroundColor, screenOffset)

    override fun update(node: LiquidGlassCaptureNode) {
        node.backdrop = backdrop
        node.backgroundColor = backgroundColor
        node.updateScreenOffset(screenOffset)
        node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "captureLiquidGlassBackdrop"
        properties["backdrop"] = backdrop
    }

    override fun equals(other: Any?): Boolean =
        other is LiquidGlassCaptureElement &&
            other.backdrop == backdrop &&
            other.backgroundColor == backgroundColor &&
            other.screenOffset == screenOffset

    override fun hashCode(): Int {
        var result = backdrop.hashCode()
        result = 31 * result + backgroundColor.hashCode()
        result = 31 * result + screenOffset.hashCode()
        return result
    }
}

private class LiquidGlassCaptureNode(
    var backdrop: LiquidGlassBackdrop,
    var backgroundColor: Color,
    var screenOffset: Offset,
) : Modifier.Node(),
    DrawModifierNode,
    GlobalPositionAwareModifierNode {

    private var coordinates: LayoutCoordinates? = null

    init {
        backdrop.captureWindowOffset = screenOffset
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        // 读取 consumers 状态: 无消费方时停止录制, 避免全屏双绘
        if (backdrop.consumers <= 0) return
        val contentScope = this
        backdrop.isRecording = true
        try {
            backdrop.layer.record {
                with(contentScope) {
                    if (backgroundColor.alpha > 0f) drawRect(backgroundColor)
                    drawContent()
                }
            }
            backdrop.hasContent = true
        } finally {
            backdrop.isRecording = false
        }
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        this.coordinates = coordinates
        updateOrigin()
    }

    fun updateScreenOffset(offset: Offset) {
        screenOffset = offset
        backdrop.captureWindowOffset = offset
        updateOrigin()
    }

    private fun updateOrigin() {
        val coords = coordinates ?: return
        if (coords.isAttached) {
            backdrop.originInScreen = coords.positionInWindow() + screenOffset
        }
    }

    override fun onDetach() {
        coordinates = null
        backdrop.originInScreen = null
        backdrop.hasContent = false
    }
}
