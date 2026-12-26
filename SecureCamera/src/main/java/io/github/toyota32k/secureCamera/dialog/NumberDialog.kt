package io.github.toyota32k.secureCamera.dialog

import androidx.compose.ui.text.input.KeyboardType
import io.github.toyota32k.secureCamera.R
import io.github.toyota32k.secureCamera.utils.appString
import io.github.toyota32k.secureCamera.utils.awaitTaskCatching

/**
 * 数値を入力するダイアログ（TextDialog の数値入力版）
 */
object NumberDialog {
    /**
     * @param range 入力できる範囲。範囲外の値では閉じずに、範囲を表示する。
     * @return 入力された数値。キャンセルされたときは null
     */
    suspend fun getNumber(title:String, initNumber:Int, hint:String="", message:String="", range:IntRange=0..Int.MAX_VALUE) : Int? {
        return awaitTaskCatching("getNumberTask", null) {
            val vm = createViewModel<TextDialog.TextViewModel>().initialize(title, initNumber.toString(), hint, message) { text ->
                if (text.toIntOrNull()?.let { it in range } == true) null else appString(R.string.number_out_of_range, range.first, range.last)
            }
            if (showDialog(TextDialog(vm, KeyboardType.Number)).status.positive) vm.text.value.toIntOrNull() else null
        }
    }
}
