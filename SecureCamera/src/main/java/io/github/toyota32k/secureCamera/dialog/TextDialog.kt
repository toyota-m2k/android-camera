package io.github.toyota32k.secureCamera.dialog

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import io.github.toyota32k.secureCamera.utils.awaitTaskCatching
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * 1 行のテキスト（または数値）を入力するダイアログ
 */
class TextDialog(private val viewModel: TextViewModel, private val keyboardType: KeyboardType = KeyboardType.Text) : TextInputDialog() {
    class TextViewModel : ViewModel() {
        val text = MutableStateFlow("")
        var message:String = ""
        var hint:String = ""
        var title:String = "Input Text"
        val error = MutableStateFlow<String?>(null)
        private var validator:((String)->String?)? = null

        /** 入力値を確認して、問題があれば error に表示する。@return true: 問題なし */
        fun validate():Boolean {
            error.value = validator?.invoke(text.value)
            return error.value == null
        }

        /** @param validator 入力値を確認し、問題があればエラーメッセージを、なければ null を返す */
        fun initialize(title:String, initialText:String, hint:String="", message:String="", validator:((String)->String?)?=null) = apply {
            this.validator = validator
            this.title = title
            text.value = initialText
            this.hint = hint
            this.message = message
        }
    }

    init {
        leftButtonType = ButtonType.CANCEL
        rightButtonType = ButtonType.DONE
        gravityOption = GravityOption.CENTER
        widthOption = WidthOption.LIMIT(400)
        heightOption = HeightOption.AUTO_SCROLL
        title = viewModel.title
    }

    override suspend fun confirmToCompletePositive(): Boolean = viewModel.validate()

    @Composable
    override fun Content() {
        val text by viewModel.text.collectAsState()
        val error by viewModel.error.collectAsState()
        val focusRequester = remember { FocusRequester() }
        val focusManager = LocalFocusManager.current
        LaunchedEffect(Unit) { focusRequester.requestFocus() }
        Column(Modifier.fillMaxWidth().padding(22.dp)) {
            if (viewModel.message.isNotBlank()) {
                Text(viewModel.message, Modifier.padding(bottom = 10.dp))
            }
            OutlinedTextField(
                value = text,
                onValueChange = { v ->
                    viewModel.error.value = null
                    viewModel.text.value = if (keyboardType == KeyboardType.Number) v.filter { it.isDigit() } else v
                },
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                singleLine = true,
                placeholder = { Text(viewModel.hint) },
                isError = error != null,
                supportingText = error?.let { { Text(it) } },
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            )
        }
    }

    companion object {
        suspend fun getText(title:String, initText:String="", hint:String="", message:String="") : String? {
            return awaitTaskCatching(TextDialog::class.java.name, null) {
                val vm = createViewModel<TextViewModel>().initialize(title, initText, hint, message)
                if (showDialog(TextDialog(vm)).status.positive) vm.text.value else null
            }
        }
    }
}
