package io.legado.app.ui.route

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.legado.app.ui.compose.component.AppTitleBar
import io.legado.app.ui.config.LiquidGlassConfigScreen
import io.legado.app.ui.root.AppNavigator
import io.legado.app.ui.root.RouteEntry
import io.legado.app.ui.root.ScreenModelStore

/** 独立液态玻璃参数设置页路由入口。 */
@Composable
fun LiquidGlassConfigRoute(
    entry: RouteEntry,
    navigator: AppNavigator,
    screenModelStore: ScreenModelStore,
) {
    Column(Modifier.fillMaxSize()) {
        AppTitleBar(
            title = "液态玻璃设置",
            onBack = { navigator.pop() },
        )
        LiquidGlassConfigScreen()
    }
}
