package io.github.toyota32k.secureCamera.dialog

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.toyota32k.boodroid.data.ActiveHostTracker
import io.github.toyota32k.compose.dialog.UtComposeDialog
import io.github.toyota32k.compose.dialog.UtComposeTask
import io.github.toyota32k.lib.camera.TcAspect
import io.github.toyota32k.lib.camera.TcImageResolution
import io.github.toyota32k.lib.camera.TcVideoResolution
import io.github.toyota32k.logger.UtLog
import io.github.toyota32k.secureCamera.R
import io.github.toyota32k.secureCamera.SCApplication
import io.github.toyota32k.secureCamera.client.TcClient
import io.github.toyota32k.secureCamera.client.auth.Authentication
import io.github.toyota32k.secureCamera.compose.LabeledSwitch
import io.github.toyota32k.secureCamera.compose.RepeatIconButton
import io.github.toyota32k.secureCamera.compose.ToggleGroup
import io.github.toyota32k.secureCamera.settings.SecureArchiveHost
import io.github.toyota32k.secureCamera.settings.Settings
import io.github.toyota32k.secureCamera.utils.appString
import io.github.toyota32k.secureCamera.utils.awaitTaskCatching
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToLong

class SettingDialog(private val viewModel: SettingViewModel) : UtComposeDialog() {
    class SettingViewModel : ViewModel() {
        companion object {
            const val minNumberOfIncorrectPassword:Int = 2
            const val maxNumberOfIncorrectPassword:Int = 10
            fun clipNumberOfIncorrectPassword(v:Int):Int {
                return min(maxNumberOfIncorrectPassword,max(minNumberOfIncorrectPassword, v))
            }
        }

        enum class CameraTapAction(val value:Int, @param:StringRes val label:Int) {
            NONE(Settings.Camera.TAP_NONE, R.string.camera_action_none),
            PHOTO(Settings.Camera.TAP_PHOTO, R.string.camera_action_photo),
            VIDEO(Settings.Camera.TAP_VIDEO, R.string.camera_action_video),
        }

        enum class CameraAspect(val aspect:TcAspect, @param:StringRes val label:Int) {
            DEFAULT(TcAspect.Default, R.string.aspect_default),
            ASPECT_4_3(TcAspect.Ratio4_3, R.string.aspect_4_3),
            ASPECT_16_9(TcAspect.Ratio16_9, R.string.aspect_16_9),
            ;
            val value: Int get() = aspect.ratio
        }

        /**
         * @param label 解像度の名前
         * @param narrowLabel アスペクト比が 4:3 のときの、解像度の名前
         */
        enum class Resolution(val value:Int, @param:StringRes val label:Int, @param:StringRes val narrowLabel:Int, val wide:TcImageResolution, val narrow:TcImageResolution, val video:TcVideoResolution) {
            HIGH(0, R.string.resolution_highest, R.string.resolution_highest, TcImageResolution.HIGHEST, TcImageResolution.HIGHEST, TcVideoResolution.HIGHEST),
            MIDDLE(1, R.string.resolution_fhd, R.string.resolution_uxga, TcImageResolution.FHD, TcImageResolution.UXGA, TcVideoResolution.FHD),
            LOW(2, R.string.resolution_hd, R.string.resolution_xga, TcImageResolution.HD, TcImageResolution.XGA, TcVideoResolution.HD),
            ;

            companion object {
                fun fromValue(v:Int):Resolution {
                    return entries.find { it.value==v } ?: HIGH
                }
            }
        }

        // span (ms) --> log(span)
        private fun spanToLogSpan(span:Float):Float {
            return log10(span.toDouble()).toFloat()
        }
        // log(span) --> span (ms)
        private fun logSpanToSpan(logSpan:Float):Float {
            return 10f.pow(logSpan)
        }
        private fun roundSpanInMSec(span:Float):Long {
            return (span/100).roundToLong() * 100L
        }
        private fun roundSpanInSec(span:Float):Float {
            return (span/100).roundToLong() / 10f
        }
        fun formatSpanLabel(logSpan:Float, format:String="%.1f sec"):String {
            return format.format(Locale.US, roundSpanInSec(logSpanToSpan(logSpan)))
        }


        val selfieAction: MutableStateFlow<Int> = MutableStateFlow(Settings.Camera.selfieAction)
        val preferHDR: MutableStateFlow<Boolean> = MutableStateFlow(Settings.Camera.preferHDR)
        val preferQuality: MutableStateFlow<Boolean> = MutableStateFlow(Settings.Camera.preferQuality)
        val cameraAspect: MutableStateFlow<Int> = MutableStateFlow(Settings.Camera.aspect.ratio)
        val cameraResolution: MutableStateFlow<Int> = MutableStateFlow(Settings.Camera.resolution.value)
        val snapshotResolution: MutableStateFlow<Int> = MutableStateFlow(Settings.Player.snapshotResolution.value)
        val cameraHidePanelOnStart: MutableStateFlow<Boolean> = MutableStateFlow(Settings.Camera.hidePanelOnStart)
        val playerSpanOfSkipForward: MutableStateFlow<Float> = MutableStateFlow(spanToLogSpan(Settings.Player.spanOfSkipForward.toFloat()))
        val playerSpanOfSkipBackward: MutableStateFlow<Float> = MutableStateFlow(spanToLogSpan(Settings.Player.spanOfSkipBackward.toFloat()))
        val securityEnablePassword: MutableStateFlow<Boolean> = MutableStateFlow(Settings.Security.enablePassword)
        val securityPassword: MutableStateFlow<String> = MutableStateFlow(Settings.Security.password)
        val securityNumberOfIncorrectPassword: MutableStateFlow<Int> = MutableStateFlow(Settings.Security.numberOfIncorrectPassword)
        val securityClearAllOnPasswordError = MutableStateFlow(Settings.Security.clearAllOnPasswordError)

        val secureArchivePrimaryHost = MutableStateFlow(Settings.SecureArchive.primaryHost)
        val secureArchiveSecondaryHost = MutableStateFlow(Settings.SecureArchive.secondaryHost)
        val deviceName = MutableStateFlow(Settings.SecureArchive.deviceName)
        val port = MutableStateFlow(Settings.Server.myPort)
        val ssl = MutableStateFlow(Settings.Server.ssl)

        fun updateNip(diff:Int) {
            val before = securityNumberOfIncorrectPassword.value
            val after = min(maxNumberOfIncorrectPassword, max(minNumberOfIncorrectPassword, before+diff))
            if(before!=after) {
                securityNumberOfIncorrectPassword.value = after
            }
        }
        private fun updateSpan(currentLogSpan:Float,diff:Float):Float {
            val current = logSpanToSpan(currentLogSpan)
            val newValue = if(diff>0) {
                when {
                    current < 1000f -> current + 100f
                    else -> ceil((current + 1000f)/1000f)*1000f
                }
            } else {
                when {
                    current <= 2000f -> current - 100f
                    else -> floor((current - 1000f)/1000f)*1000f
                }
            }
            val span = max(100f, min( 60000f, newValue))
            return spanToLogSpan(span)
        }

        fun updateSkipForwardSpan(d:Float) {
            playerSpanOfSkipForward.value = updateSpan(playerSpanOfSkipForward.value, d)
        }


        fun updateSkipBackwardSpan(d:Float) {
            playerSpanOfSkipBackward.value = updateSpan(playerSpanOfSkipBackward.value, d)
        }

        fun editAddress(n:Int) {
            viewModelScope.launch {
                val saa = if(n==0) secureArchivePrimaryHost else secureArchiveSecondaryHost
                val result = AddressDialog.show(saa.value, n==0)
                if(result!=null) {
                    saa.value = result.host
                }
            }
        }

        fun editDeviceName() {
            viewModelScope.launch {
                val name = TextDialog.getText("Device Name", deviceName.value)
                if(name!=null) {
                    deviceName.value = name
                }
            }
        }

        fun editPort() {
            viewModelScope.launch {
                val value = NumberDialog.getNumber("Port", port.value, range = MIN_PORT..MAX_PORT)
                if(value!=null) {
                    port.value = value
                }
            }
        }

        /** パスワードによる保護を切り替える。オンにしたときパスワードが未設定なら、入力してもらう。 */
        fun setEnablePassword(enable:Boolean) {
            securityEnablePassword.value = enable
            if (enable && securityPassword.value.isEmpty()) {
                viewModelScope.launch {
                    val pwd = PasswordDialog.newPassword()
                    if(pwd.isNullOrEmpty()) {
                        securityEnablePassword.value = false
                    } else {
                        securityPassword.value = pwd
                    }
                }
            }
        }

        fun changePassword() {
            viewModelScope.launch {
                val pwd = PasswordDialog.newPassword()
                if(!pwd.isNullOrEmpty()) {
                    securityPassword.value = pwd
                }
            }
        }

        fun save() {
            val deviceNameChanged = Settings.SecureArchive.deviceName!=deviceName.value
            Settings.apply {
                Settings.Camera.selfieAction = selfieAction.value
                Settings.Camera.preferHDR = preferHDR.value
                Settings.Camera.hidePanelOnStart = cameraHidePanelOnStart.value
                Settings.Camera.preferQuality = preferQuality.value
                Settings.Camera.aspect = TcAspect.fromRatio(cameraAspect.value)
                Settings.Camera.resolution = Resolution.fromValue(cameraResolution.value)
                Settings.Player.spanOfSkipForward = roundSpanInMSec(logSpanToSpan(playerSpanOfSkipForward.value))
                Settings.Player.spanOfSkipBackward = roundSpanInMSec(logSpanToSpan(playerSpanOfSkipBackward.value))
                Settings.Player.snapshotResolution = Resolution.fromValue(snapshotResolution.value)
                Settings.Security.enablePassword = securityEnablePassword.value
                Settings.Security.password = securityPassword.value
                if (securityClearAllOnPasswordError.value && !Settings.Security.clearAllOnPasswordError) {
                    // 以前の失敗が残っていると、すぐに全消去されてしまうので、オンにしたときは 0 から数える
                    Settings.Security.incorrectCount = 0
                }
                Settings.Security.clearAllOnPasswordError = securityClearAllOnPasswordError.value
                Settings.Security.numberOfIncorrectPassword = securityNumberOfIncorrectPassword.value
                Settings.SecureArchive.primaryHost = secureArchivePrimaryHost.value
                Settings.SecureArchive.secondaryHost = secureArchiveSecondaryHost.value
                Settings.SecureArchive.deviceName = deviceName.value
                Settings.Server.myPort = port.value
                Settings.Server.ssl = ssl.value
            }
            Authentication.resetWithSettings()
            if (deviceNameChanged) {
                UtComposeTask.launch("saveSettingViewModelTask") {
                    Authentication.connectableHosts().forEach {
                        TcClient.registerOwnerToSecureArchive(it.activeHost)
                    }
                }
            }
        }
        fun reset() {
            selfieAction.value = Settings.Camera.DEF_SELFIE_ACTION
            preferHDR.value = Settings.Camera.DEF_PREFER_HDR
            cameraHidePanelOnStart.value = Settings.Camera.DEF_HIDE_PANEL_ON_START
            preferQuality.value = Settings.Camera.DEF_PREFER_QUALITY
            cameraAspect.value = TcAspect.Default.ratio
            cameraResolution.value = Settings.Camera.DEF_RESOLUTION

            playerSpanOfSkipForward.value = spanToLogSpan(Settings.Player.DEF_SPAN_OF_SKIP_FORWARD.toFloat())
            playerSpanOfSkipBackward.value = spanToLogSpan(Settings.Player.DEF_SPAN_OF_SKIP_BACKWARD.toFloat())
            snapshotResolution.value = Settings.Player.DEF_RESOLUTION

            securityEnablePassword.value = Settings.Security.DEF_ENABLE_PASSWORD
            securityPassword.value = Settings.Security.DEF_PASSWORD
            securityClearAllOnPasswordError.value = Settings.Security.DEF_CLEAR_ALL_ON_PASSWORD_ERROR
            securityNumberOfIncorrectPassword.value = Settings.Security.DEF_NUMBER_OF_INCORRECT_PASSWORD

            secureArchivePrimaryHost.value = null
            secureArchiveSecondaryHost.value = null
            deviceName.value = Settings.SecureArchive.DEF_DEVICE_NAME

            ssl.value = Settings.Server.DEF_SSL
            port.value = Settings.Server.DEF_PORT
        }
    }

    init {
        title = appString(R.string.system_settings)
        leftButtonType = ButtonType.CANCEL
        rightButtonType = ButtonType.DONE
        widthOption = WidthOption.LIMIT(500)
        scrollable = true
        cancellable = false
        gravityOption = GravityOption.CENTER
        val isPhone = SCApplication.instance.resources.configuration.smallestScreenWidthDp < 600
        heightOption = if(isPhone) HeightOption.FULL else HeightOption.AUTO_SCROLL
    }

    override suspend fun confirmToCompletePositive(): Boolean {
        viewModel.save()
        return true
    }

    // region UI

    @Composable
    override fun Content() {
        Column(Modifier.fillMaxWidth()) {
            SecuritySection()
            CameraSection()
            PlayerSection()
            SecureArchiveSection()
            ServerSection()
            Button(onClick = viewModel::reset, Modifier.padding(top = 20.dp)) { Text(stringResource(R.string.reset)) }
        }
    }

    @Composable
    private fun SectionTitle(@StringRes title: Int) {
        Text(stringResource(title), color = MaterialTheme.colorScheme.primary, fontSize = 22.sp)
    }

    @Composable
    private fun ItemRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
        Row(modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically, content = content)
    }

    @Composable
    private fun SwitchItem(@StringRes label: Int, flow: MutableStateFlow<Boolean>, onChange: (Boolean) -> Unit = { flow.value = it }) {
        val checked by flow.collectAsState()
        LabeledSwitch(stringResource(label), checked, onChange)
    }

    @Composable
    private fun EditButton(description: String, onClick: () -> Unit) {
        OutlinedIconButton(onClick = onClick, Modifier.size(40.dp)) { Icon(painterResource(R.drawable.ic_edit), description, Modifier.size(24.dp)) }
    }

    /** 3 つのうちから 1 つを選ぶ項目 */
    @Composable
    private fun <T> ChoiceItem(@StringRes label: Int, items: List<T>, selected: T, onSelect: (T) -> Unit, itemLabel: @Composable (T) -> String) {
        ItemRow {
            Text(stringResource(label), Modifier.weight(1f))
            ToggleGroup(items, selected, onSelect, Modifier.padding(start = 10.dp).width(264.dp)) {
                Text(itemLabel(it), maxLines = 1)
            }
        }
    }

    @Composable
    private fun SecuritySection() {
        val enablePassword by viewModel.securityEnablePassword.collectAsState()
        val clearAll by viewModel.securityClearAllOnPasswordError.collectAsState()
        val password by viewModel.securityPassword.collectAsState()
        val nip by viewModel.securityNumberOfIncorrectPassword.collectAsState()
        SectionTitle(R.string.security_title)
        SwitchItem(R.string.enable_pwd_label, viewModel.securityEnablePassword, viewModel::setEnablePassword)
        if (enablePassword) {
            ItemRow {
                Text(stringResource(if (password.isBlank()) R.string.password_not_set else R.string.password_set), Modifier.weight(1f))
                EditButton(stringResource(R.string.change_pwd_label), viewModel::changePassword)
            }
            SwitchItem(R.string.block_password_error, viewModel.securityClearAllOnPasswordError)
            if (clearAll) {
                ItemRow {
                    Text(stringResource(R.string.max_pwd_error_label, SettingViewModel.clipNumberOfIncorrectPassword(nip)), Modifier.weight(1f))
                    OutlinedIconButton(onClick = { viewModel.updateNip(-1) }, Modifier.size(40.dp)) { Icon(painterResource(R.drawable.ic_minus), "-") }
                    OutlinedIconButton(onClick = { viewModel.updateNip(+1) }, Modifier.size(40.dp)) { Icon(painterResource(R.drawable.ic_plus), "+") }
                }
            }
        }
    }

    @Composable
    private fun CameraSection() {
        val aspect by viewModel.cameraAspect.collectAsState()
        val resolution by viewModel.cameraResolution.collectAsState()
        val selfie by viewModel.selfieAction.collectAsState()
        SectionTitle(R.string.camera_title)
        SwitchItem(R.string.prefer_quality, viewModel.preferQuality)
        SwitchItem(R.string.hdr_label, viewModel.preferHDR)
        ChoiceItem(R.string.aspect, SettingViewModel.CameraAspect.entries, SettingViewModel.CameraAspect.entries.find { it.value == aspect } ?: SettingViewModel.CameraAspect.DEFAULT, { viewModel.cameraAspect.value = it.value }) { stringResource(it.label) }
        ChoiceItem(R.string.resolution, SettingViewModel.Resolution.entries, SettingViewModel.Resolution.fromValue(resolution), { viewModel.cameraResolution.value = it.value }) {
            stringResource(if (aspect == TcAspect.Ratio4_3.ratio) it.narrowLabel else it.label).trim()
        }
        ChoiceItem(R.string.selfie_label, SettingViewModel.CameraTapAction.entries, SettingViewModel.CameraTapAction.entries.find { it.value == selfie } ?: SettingViewModel.CameraTapAction.NONE, { viewModel.selfieAction.value = it.value }) { stringResource(it.label) }
        SwitchItem(R.string.hide_panel_on_open_camera, viewModel.cameraHidePanelOnStart)
    }

    @Composable
    private fun SkipSpanItem(@StringRes format: Int, flow: MutableStateFlow<Float>, update: (Float) -> Unit) {
        val span by flow.collectAsState()
        ItemRow {
            Text(viewModel.formatSpanLabel(span, stringResource(format)), Modifier.width(180.dp))
            RepeatIconButton(R.drawable.ic_minus, "-", { update(-100f) })
            Slider(span, { flow.value = it }, Modifier.weight(1f).padding(horizontal = 8.dp), valueRange = MIN_LOG_SPAN..MAX_LOG_SPAN)
            RepeatIconButton(R.drawable.ic_plus, "+", { update(+100f) })
        }
    }

    @Composable
    private fun PlayerSection() {
        val snapshot by viewModel.snapshotResolution.collectAsState()
        SectionTitle(R.string.player_title)
        SkipSpanItem(R.string.skip_forward_by, viewModel.playerSpanOfSkipForward, viewModel::updateSkipForwardSpan)
        SkipSpanItem(R.string.skip_backward_by, viewModel.playerSpanOfSkipBackward, viewModel::updateSkipBackwardSpan)
        ChoiceItem(R.string.snapshot_resolution, SettingViewModel.Resolution.entries, SettingViewModel.Resolution.fromValue(snapshot), { viewModel.snapshotResolution.value = it.value }) { stringResource(it.label).trim() }
    }

    @Composable
    private fun HostItem(@StringRes label: Int, host: SecureArchiveHost?, onEdit: () -> Unit) {
        ItemRow {
            Text(stringResource(label))
            Row(Modifier.weight(1f).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                val ssl = host?.isHttps == true
                Text(host?.displayName ?: "(n/a)", Modifier.weight(1f), textAlign = TextAlign.End)
                if (ssl) {
                    Icon(painterResource(R.drawable.ic_locked), stringResource(R.string.enable_ssl), Modifier.padding(start = 4.dp).size(14.dp), tint = MaterialTheme.colorScheme.secondary)
                }
            }
            EditButton(stringResource(label), onEdit)
        }
    }

    @Composable
    private fun SecureArchiveSection() {
        val deviceName by viewModel.deviceName.collectAsState()
        val primary by viewModel.secureArchivePrimaryHost.collectAsState()
        val secondary by viewModel.secureArchiveSecondaryHost.collectAsState()
        SectionTitle(R.string.sa_title)
        ItemRow {
            Text(stringResource(R.string.device_name_title))
            Text(deviceName, Modifier.weight(1f).padding(end = 8.dp), textAlign = TextAlign.End)
            EditButton(stringResource(R.string.device_name_title), viewModel::editDeviceName)
        }
        ItemRow {
            Text(stringResource(R.string.device_id_title))
            Text(Settings.SecureArchive.clientId, Modifier.weight(1f).padding(start = 8.dp, end = 6.dp), textAlign = TextAlign.End)
        }
        HostItem(R.string.secure_archive_address, primary) { viewModel.editAddress(0) }
        HostItem(R.string.secure_archive_2nd_address, secondary) { viewModel.editAddress(1) }
    }

    @Composable
    private fun ServerSection() {
        val port by viewModel.port.collectAsState()
        SectionTitle(R.string.server)
        SwitchItem(R.string.enable_ssl, viewModel.ssl)
        ItemRow {
            Text(stringResource(R.string.server_port))
            Text("$port", Modifier.weight(1f).padding(end = 8.dp), textAlign = TextAlign.End)
            EditButton(stringResource(R.string.server_port)) { viewModel.editPort() }
        }
    }

    // endregion

    companion object {
        val logger = UtLog("Setting", null, SettingDialog::class.java)
        private const val MIN_PORT = 1024               // これより小さいポートは、アプリでは使えない
        private const val MAX_PORT = 65535
        private const val MIN_LOG_SPAN = 2f             // 100 ms
        private const val MAX_LOG_SPAN = 4.77815125f    // 60000 ms

        suspend fun show() {
            awaitTaskCatching(SettingDialog::class.java.name, Unit) {
                if(!PasswordDialog.checkPassword("Settings", canceller = null)) {
                    return@awaitTaskCatching
                }
                val vm = createViewModel<SettingViewModel>()
                ActiveHostTracker.stop()
                try {
                    showDialog(SettingDialog(vm))
                } finally {
                    if (Settings.SecureArchive.hasPairedHost) {
                        ActiveHostTracker.start()
                    }
                }
            }
        }
    }
}
