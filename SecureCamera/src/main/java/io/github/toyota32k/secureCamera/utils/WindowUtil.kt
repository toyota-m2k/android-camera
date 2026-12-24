package io.github.toyota32k.secureCamera.utils

import android.view.Window
import android.view.WindowManager
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import io.github.toyota32k.compose.dialog.UtComposeTask
import io.github.toyota32k.compose.dialog.showRadioSelectionBox

fun Window.setSecureMode() {
    val current = (this.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0
    UtComposeTask.launch("setSecureMode") {
        val index = showRadioSelectionBox("Secure Mode", arrayOf("Allow Capture", "Disallow Capture"), if (current) 1 else 0)
        // キャンセルされたら（-1）、保護の状態を変えない
        when (index) {
            0 -> clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            1 -> addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
}

/** ステータスバーとナビゲーションバーを隠す（画面の端からスワイプすると一時的に表示される） */
fun Window.hideSystemBars() {
    WindowInsetsControllerCompat(this, decorView).let { controller ->
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }
}
