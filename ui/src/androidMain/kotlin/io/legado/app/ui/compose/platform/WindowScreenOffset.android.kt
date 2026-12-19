package io.legado.app.ui.compose.platform

import android.view.ViewTreeObserver
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView

@Composable
actual fun rememberWindowScreenOffset(): State<Offset> {
    val view = LocalView.current
    val state = remember(view) { mutableStateOf(Offset.Zero) }
    DisposableEffect(view) {
        val root = view.rootView
        fun update() {
            runCatching {
                val screen = IntArray(2)
                val window = IntArray(2)
                view.getLocationOnScreen(screen)
                view.getLocationInWindow(window)
                val offset = Offset(
                    (screen[0] - window[0]).toFloat(),
                    (screen[1] - window[1]).toFloat(),
                )
                if (state.value != offset) state.value = offset
            }
        }
        update()
        val listener = ViewTreeObserver.OnGlobalLayoutListener { update() }
        root.viewTreeObserver.addOnGlobalLayoutListener(listener)
        onDispose {
            if (root.viewTreeObserver.isAlive) {
                root.viewTreeObserver.removeOnGlobalLayoutListener(listener)
            }
        }
    }
    return state
}
