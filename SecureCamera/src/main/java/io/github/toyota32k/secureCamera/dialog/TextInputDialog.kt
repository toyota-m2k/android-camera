package io.github.toyota32k.secureCamera.dialog

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import io.github.toyota32k.compose.dialog.UtComposeDialog

/**
 * 文字を入力するダイアログの基底クラス。
 * スマートフォンの横向きでキーボードを出すと、ヘッダとフッタだけで高さを使い切り、入力欄が見えなくなるので、
 * その間だけヘッダとフッタをしまう（確定はキーボードから。キーボードを閉じればボタンも出る）。
 */
abstract class TextInputDialog : UtComposeDialog() {
    /** 横向きでキーボードが出ていて、高さが足りない状態か */
    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    protected fun isNarrow(): Boolean =
        WindowInsets.isImeVisible && LocalConfiguration.current.screenHeightDp < 480

    @Composable
    override fun Header() {
        if (!isNarrow()) super.Header()
    }

    @Composable
    override fun Footer() {
        if (!isNarrow()) super.Footer()
    }
}
