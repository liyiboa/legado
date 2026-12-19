package io.legado.app.ui.compose.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.geometry.Offset

/**
 * 当前组合所在窗口左上角在屏幕坐标中的位置 (px)。
 *
 * 用于液态玻璃跨窗口采样: 主窗口录制的内容层与 Dialog / Popup 窗口中的玻璃面板
 * 通过屏幕坐标对齐 (主窗通常 (0,0); Popup 窗口位于锚点处, 需要窗口偏移校正)。
 * 桌面 / iOS / 鸿蒙: 所有层在同一窗口/场景内, 恒为 (0,0)。
 */
@Composable
expect fun rememberWindowScreenOffset(): State<Offset>
