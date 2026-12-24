package io.github.toyota32k.secureCamera.dialog

import androidx.compose.ui.text.input.KeyboardType
import io.github.toyota32k.secureCamera.utils.awaitTaskCatching

/**
 * 数値を入力するダイアログ（TextDialog の数値入力版）
 */
object NumberDialog {
    /** @return 入力された数値。キャンセルされたとき、数値でないときは null */
    suspend fun getNumber(title:String, initNumber:Int, hint:String="", message:String="") : Int? {
        return awaitTaskCatching("getNumberTask", null) {
            val vm = createViewModel<TextDialog.TextViewModel>().initialize(title, initNumber.toString(), hint, message)
            if (showDialog(TextDialog(vm, KeyboardType.Number)).status.positive) vm.text.value.toIntOrNull() else null
        }
    }
}
