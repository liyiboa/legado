package io.legado.app.ui.compose.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import io.legado.app.ui.main.LocalMainTopBarInset

/**
 * 主 tab 页面结构: 内容全屏垫底 (真实采集到 [LiquidGlassBackdrop]), 顶栏作为浮层叠在内容之上。
 *
 * - 内容层是 [captureLiquidGlassBackdrop] 的子节点, 顶栏玻璃按钮是独立兄弟节点,
 *   这样按钮通过库 drawBackdrop 采样的是真实页面内容, 且不会形成 RenderNode 循环;
 * - 内容列表用 [LocalMainTopBarInset] 做起始 contentPadding, 首屏内容从顶栏下方开始,
 *   滚动时内容会从顶栏玻璃后面穿过, 按钮采样区有真实内容可折射;
 * - E-Ink 不启用玻璃采集, 只保留同等避让。
 */
@Composable
fun LiquidGlassTopBarHost(
    topBarInset: Dp,
    modifier: Modifier = Modifier,
    topBar: @Composable BoxScope.() -> Unit,
    content: @Composable () -> Unit,
) {
    val eInk = LocalEInk.current
    val backdrop = rememberLiquidGlassBackdrop()
    Box(modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (eInk) Modifier else Modifier.captureLiquidGlassBackdrop(backdrop)
                ),
        ) {
            CompositionLocalProvider(LocalMainTopBarInset provides topBarInset) {
                content()
            }
        }
        CompositionLocalProvider(
            LocalLiquidGlassBackdrop provides if (eInk) null else backdrop
        ) {
            Box(
                modifier = Modifier.align(Alignment.TopCenter),
                content = topBar,
            )
        }
    }
}
