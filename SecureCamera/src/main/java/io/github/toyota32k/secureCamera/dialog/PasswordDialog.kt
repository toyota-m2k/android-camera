package io.github.toyota32k.secureCamera.dialog

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.toyota32k.compose.dialog.showConfirmMessageBox
import io.github.toyota32k.logger.UtLog
import io.github.toyota32k.secureCamera.R
import io.github.toyota32k.secureCamera.client.auth.AuthHost
import io.github.toyota32k.secureCamera.db.MetaDB
import io.github.toyota32k.secureCamera.settings.PasswordUtil
import io.github.toyota32k.secureCamera.settings.Settings
import io.github.toyota32k.secureCamera.settings.SlotIndex
import io.github.toyota32k.secureCamera.settings.SlotSettings
import io.github.toyota32k.secureCamera.utils.appString
import io.github.toyota32k.secureCamera.utils.awaitTaskCatching
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class PasswordDialog(private val viewModel: PasswordViewModel) : TextInputDialog() {
    interface IPasswordCanceller {
        fun cancel()
    }
    class Canceller : IPasswordCanceller {
        private var cancelled:Boolean = false
        private var callback: (() -> Unit)? = null

        override fun cancel() {
            logger.info("canceller cancelled.")
            cancelled = true
            callback?.invoke()
        }

        fun attach(callback: () -> Unit) {
            logger.debug()
            if(cancelled) {
                logger.info("canceller already cancelled. call callback immediately.")
                callback()
            } else {
                this.callback = callback
            }
        }
    }

    class PasswordViewModel : ViewModel() {
        enum class Mode {
            NEW_PASSWORD,       // パスワード登録用（入力後、確認のためもう一回がでるやつ）
            CHECK_PASSWORD,     // パスワード照合用（n回までリトライ）
            SA_AUTH,            // SecureArchive Auth
        }

        var mode: Mode = Mode.NEW_PASSWORD
        lateinit var passwordToCheck:String
        lateinit var authHost:AuthHost

        val password = MutableStateFlow("")
        val passwordConf = MutableStateFlow("")
        val message = MutableStateFlow("")
        var subTitle: String? = null
        /** BLOCKED になったときの、間違えた回数 */
        var blockedCount: Int = 0

        enum class CheckPasswordResult {
            OK,
            NG,
            BLOCKED,
        }
        var checkResult: CheckPasswordResult = CheckPasswordResult.NG

        private fun isReady(p:String, c:String) = when(mode) {
            Mode.NEW_PASSWORD -> p.isNotEmpty() && p==c
            Mode.CHECK_PASSWORD,Mode.SA_AUTH-> p.isNotEmpty()
        }
        val isReady:Boolean get() = isReady(password.value, passwordConf.value)
        val ready : StateFlow<Boolean> = combine(password, passwordConf, ::isReady).stateIn(viewModelScope, SharingStarted.Eagerly, false)

        fun checkPasswords():Boolean {
            if(mode!= Mode.CHECK_PASSWORD) throw IllegalStateException("entering new password")
            if(password.value.isEmpty()) return false
            return passwordToCheck == PasswordUtil.getHashedPassword(password.value)
        }

        fun getPassword():String? {
            if(mode!= Mode.NEW_PASSWORD) throw IllegalStateException("checking passwords")
            if(password.value.isEmpty()) return null
            return PasswordUtil.getHashedPassword(password.value)
        }

        suspend fun authenticate():Boolean {
            if(password.value.isEmpty()) return false
            return authHost.tryAuthWithPassword(password.value)
        }

        var canceller: Canceller? = null
    }

    init {
        leftButtonType = ButtonType.CANCEL
        rightButtonType = ButtonType.DONE
        rightButtonEnabled = false
        gravityOption = GravityOption.CENTER
        widthOption = WidthOption.LIMIT(400)
        heightOption = HeightOption.AUTO_SCROLL
        title = if(viewModel.mode == PasswordViewModel.Mode.SA_AUTH) {
            "${viewModel.authHost.label}-${viewModel.authHost.activeHost.displayName}"
        } else {
            val defTitle = appString(R.string.password)
            if (viewModel.subTitle.isNullOrBlank()) defTitle else "$defTitle - ${viewModel.subTitle}"
        }
        viewModel.canceller?.attach { complete(Status.NEGATIVE) }
    }

    private val passwordFocus = FocusRequester()
    private val confirmFocus = FocusRequester()

    @Composable
    override fun Content() {
        val password by viewModel.password.collectAsState()
        val passwordConf by viewModel.passwordConf.collectAsState()
        val message by viewModel.message.collectAsState()
        val ready = viewModel.ready.collectAsState().value
        SideEffect { rightButtonEnabled = ready }
        LaunchedEffect(Unit) { passwordFocus.requestFocus() }

        val isNew = viewModel.mode == PasswordViewModel.Mode.NEW_PASSWORD
        val narrow = isNarrow()
        Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = if (narrow) 0.dp else 22.dp)) {
            if (message.isNotEmpty() && !narrow) {
                Text(message, Modifier.padding(bottom = 10.dp))
            }
            PasswordField(
                password, { viewModel.password.value = it },
                when {
                    isNew -> stringResource(R.string.password_hint_new)
                    narrow -> message.ifEmpty { title }     // 隠れているヘッダとメッセージの代わり
                    else -> stringResource(R.string.password_hint)
                },
                Modifier.focusRequester(passwordFocus),
                if (isNew) ImeAction.Next else ImeAction.Done)
            if (isNew) {
                PasswordField(
                    passwordConf, { viewModel.passwordConf.value = it },
                    stringResource(R.string.password_hint_confirm),
                    Modifier.padding(top = 12.dp).focusRequester(confirmFocus),
                    ImeAction.Done)
            }
        }
    }

    @Composable
    private fun PasswordField(value: String, onValueChange: (String) -> Unit, label: String, modifier: Modifier, imeAction: ImeAction) {
        // 表示状態は保存しない（作り直されたら隠す）
        var visible by remember { mutableStateOf(false) }
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = modifier.fillMaxWidth(),
            label = { Text(label) },
            singleLine = true,
            visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = imeAction),
            keyboardActions = KeyboardActions(onNext = { confirmFocus.requestFocus() }, onDone = { onPositive() }),
            trailingIcon = {
                IconButton(onClick = { visible = !visible }) {
                    Icon(painterResource(if (visible) R.drawable.ic_visibility_off else R.drawable.ic_visibility), contentDescription = null)
                }
            },
        )
    }

    /**
     * Done ボタン、またはキーボードの Done が押されたとき。true を返すと閉じる。
     * 処理中に再び押されても、重ねては呼ばれない。
     */
    override suspend fun confirmToCompletePositive(): Boolean {
        if (viewModel.password.value.isEmpty()) {
            passwordFocus.requestFocus()
            return false
        }
        return when (viewModel.mode) {
            PasswordViewModel.Mode.NEW_PASSWORD -> {
                if (!viewModel.isReady) {
                    confirmFocus.requestFocus()
                    false
                } else true
            }
            PasswordViewModel.Mode.CHECK_PASSWORD -> checkPassword()
            PasswordViewModel.Mode.SA_AUTH -> viewModel.authenticate()
        }
    }

    /** 認証の通信中でも、キャンセルしたらすぐに閉じる */
    override fun onNegative() {
        complete(Status.NEGATIVE)
    }

    private fun checkPassword():Boolean {
        // キャンセルなどですでに閉じているなら、照合も回数の加算もしない
        if(status.finished) return false
        if(viewModel.checkPasswords()) {
            viewModel.checkResult = PasswordViewModel.CheckPasswordResult.OK
            Settings.Security.incorrectCount = 0    // check ok なら 失敗カウンタをクリア
            return true
        }

        var msg = appString(R.string.password_incorrect)
        // 失敗を数えて全消去するのは、「Clear All on Wrong Password」がオンのときだけ
        if(Settings.Security.clearAllOnPasswordError && Settings.Security.numberOfIncorrectPassword >1) {
            Settings.Security.incorrectCount++
            if(Settings.Security.incorrectCount >= Settings.Security.numberOfIncorrectPassword) {
                // Blocked
                viewModel.checkResult = PasswordViewModel.CheckPasswordResult.BLOCKED
                viewModel.blockedCount = Settings.Security.incorrectCount   // bulse() で設定もクリアされるので、先に取っておく
                // データを消す
                MetaDB.bulse()
                return true
            }
            msg += " (${Settings.Security.incorrectCount}/${Settings.Security.numberOfIncorrectPassword})"
        }
        viewModel.message.value = msg
        return false
    }

    companion object {
        val logger = UtLog("PWD", null, PasswordDialog::class.java)

        fun createCanceller(): IPasswordCanceller {
            return Canceller()
        }

        /**
         * パスワードを照合する。
         * @return true: 照合できた（またはパスワードが不要） / false: キャンセルされた、または照合できなかった
         */
        suspend fun checkPassword(subTitle:String?, canceller:IPasswordCanceller?, slot:SlotIndex=SlotIndex.DEFAULT):Boolean {
            if(!Settings.Security.enablePassword || !SlotSettings[slot].secure) return true
            // エラーのときは、照合できなかったことにする
            return awaitTaskCatching("checkPassword", false, allowSequential = true) {
                val vm = createViewModel<PasswordViewModel>().apply {
                    mode = PasswordViewModel.Mode.CHECK_PASSWORD
                    passwordToCheck = Settings.Security.password
                    this.subTitle = subTitle
                    this.canceller = canceller as? Canceller
                }
                if(showDialog(PasswordDialog(vm)).status.ok) {
                    when (vm.checkResult) {
                        PasswordViewModel.CheckPasswordResult.NG -> false
                        PasswordViewModel.CheckPasswordResult.OK -> true
                        PasswordViewModel.CheckPasswordResult.BLOCKED -> {
                            showConfirmMessageBox(appString(R.string.password), appString(R.string.password_error, vm.blockedCount))
                            true
                        }
                    }
                } else {
                    logger.debug { "cancelled." }
                    false
                }
            }
        }

        /** 新しいパスワードを入力する。@return ハッシュ値（キャンセルなら null） */
        suspend fun newPassword():String? {
            return awaitTaskCatching("newPassword", null) {
                val vm = createViewModel<PasswordViewModel>()
                if(showDialog(PasswordDialog(vm)).status.ok) {
                   vm.getPassword()
                } else null
            }
        }

        suspend fun authenticate(authHost: AuthHost):Boolean {
            return awaitTaskCatching("auth", false) {
                val vm = createViewModel<PasswordViewModel>().apply {
                    mode = PasswordViewModel.Mode.SA_AUTH
                    this.authHost = authHost
                }
                showDialog(PasswordDialog(vm)).status.ok
            }
        }
    }
}
