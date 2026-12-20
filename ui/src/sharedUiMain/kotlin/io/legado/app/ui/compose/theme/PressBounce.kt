package io.legado.app.ui.compose.theme

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput

/** 所有玻璃按钮/控件统一的按压放大比例与弹簧参数 (底栏同款 Q 弹)。 */
internal const val LiquidGlassPressScale = 1.10f
internal const val LiquidGlassPressDamping = 0.42f
internal const val LiquidGlassPressStiffness = 650f

/**
 * 底栏同款 Q 弹按压: 按下放大, 长按保持放大, 松手低阻尼弹簧回弹。
 */
@Composable
fun Modifier.pressBounce(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = LiquidGlassPressScale,
    dampingRatio: Float = LiquidGlassPressDamping,
    stiffness: Float = LiquidGlassPressStiffness,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = dampingRatio,
            stiffness = stiffness,
            visibilityThreshold = 0.001f,
        ),
        label = "liquidGlassPressBounce",
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * 不依赖 interactionSource 的触摸按压放大 (用于组合控件如开关、带子按钮的玻璃动作组):
 * 手指按下/长按放大, 松手回弹; 不消费事件, 不影响内部点击/长按/滑动手势。
 */
@Composable
fun Modifier.pressBounceOnTouch(
    pressedScale: Float = LiquidGlassPressScale,
    dampingRatio: Float = LiquidGlassPressDamping,
    stiffness: Float = LiquidGlassPressStiffness,
): Modifier {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = dampingRatio,
            stiffness = stiffness,
            visibilityThreshold = 0.001f,
        ),
        label = "liquidGlassPressBounceTouch",
    )
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                pressed = true
                try {
                    do {
                        val event = awaitPointerEvent()
                    } while (event.changes.any { it.pressed })
                } finally {
                    pressed = false
                }
            }
        }
}
