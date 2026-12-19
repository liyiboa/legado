package io.legado.app.ui.compose.platform

import android.os.Build
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView

/**
 * Android: 平台 Dialog 窗口主题无暗化, 补 FLAG_DIM_BEHIND + dimAmount 0.6
 * (对齐桌面/iOS 自带 0.6 scrim 与原版 AppCompat backgroundDimAmount=0.6)。
 *
 * 用 [DisposableEffect] (组合期同步执行) 而非 LaunchedEffect: 后者排在组合之后的协程队列,
 * 窗口已经显示、下一帧才补上暗化, 表现为底层"先亮一帧再突然变暗"。
 */
@Composable
actual fun PlatformDialogDim() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.findDialogWindow()?.let { window ->
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            window.setDimAmount(0.6f)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                // iOS 26 液态玻璃质感: 对话框窗口后在 Android 12+ 做真实背景虚化,
                // 半透明玻璃面板叠在虚化后的页面内容上。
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
