package io.legado.app.ui.compose.platform

import android.graphics.Color
import android.os.Build
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView

/**
 * Android actual: 弹层窗口的系统栏透明 + 清掉主题自带暗化 (暗度改由
 * [io.legado.app.ui.compose.platform.PlatformDialogDim] 统一补, 见 expect 注释)。
 */
@Composable
actual fun PlatformSheetWindowStyle() {
    val view = LocalView.current
    DisposableEffect(view) {
        @Suppress("DEPRECATION")
        view.findDialogWindow()?.let { window ->
            window.statusBarColor = Color.TRANSPARENT
            window.navigationBarColor = Color.TRANSPARENT
            window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            window.setDimAmount(0f)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                // 底部弹层同样启用窗口后背景虚化 (Android 12+), 垫在半透明液态玻璃面板之后
                runCatching {
                    window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                    val radius = (30f * view.resources.displayMetrics.density).toInt()
                    window.setBackgroundBlurRadius(radius)
                }
            }
        }
        onDispose {}
    }
}
