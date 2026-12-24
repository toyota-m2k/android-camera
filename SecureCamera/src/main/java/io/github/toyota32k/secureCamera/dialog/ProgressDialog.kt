package io.github.toyota32k.secureCamera.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.toyota32k.compose.dialog.UtComposeDialog
import io.github.toyota32k.compose.dialog.UtComposeTaskViewModel
import io.github.toyota32k.secureCamera.R
import io.github.toyota32k.secureCamera.client.TcClient.sizeInKb
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * キャンセルボタン付きのプログレスダイアログ
 *
 * @param progressViewModel ViewModel を作ったタスクとは別のタスク（サブタスクなど）で表示するときに指定する
 */
class ProgressDialog(private val progressViewModel: ProgressViewModel? = null) : UtComposeDialog() {
    /**
     * Worker（バックグラウンドスレッド）とダイアログ（メインスレッド）の両方から使う。
     */
    class ProgressViewModel : UtComposeTaskViewModel() {
        val progress = MutableStateFlow(0)
        val progressText = MutableStateFlow("")
        val message = MutableStateFlow("")

        private var cancelRequested = false
        private var cancelCallback: (() -> Unit)? = null

        fun setProgress(current:Long, total:Long):Int {
            val percent = if (total <= 0L) 0 else (current * 100L / total).toInt().coerceIn(0,100)
            progress.value = percent
            progressText.value = "${sizeInKb(current)} / ${sizeInKb(total)} (${percent} %)"
            return percent
        }

        /**
         * キャンセルボタンが押されたときに呼ばれる関数を登録する。fn はメインスレッドで呼ばれる。
         * 登録する前にボタンが押されていたら、すぐに呼ぶ。
         */
        fun onCancel(fn: () -> Unit) {
            val requested = synchronized(this) {
                cancelCallback = fn
                cancelRequested
            }
            if (requested) fn()
        }

        /** ダイアログのキャンセルボタンが押された */
        internal fun cancel() {
            synchronized(this) {
                cancelRequested = true
                cancelCallback
            }?.invoke()
        }
    }

    init {
        gravityOption = GravityOption.CENTER
        noHeader = true
        noFooter = true
        widthOption = WidthOption.LIMIT(400)
        heightOption = HeightOption.COMPACT
        cancellable = false
    }

    @Composable
    override fun Content() {
        val vm = progressViewModel ?: viewModel<ProgressViewModel>()
        val message by vm.message.collectAsState()
        val progress by vm.progress.collectAsState()
        val progressText by vm.progressText.collectAsState()
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(message, fontSize = 18.sp)
            LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
            Text(progressText, Modifier.align(Alignment.CenterHorizontally), fontSize = 18.sp)
            Button(onClick = vm::cancel, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text(stringResource(R.string.cancel))
            }
        }
    }
}
