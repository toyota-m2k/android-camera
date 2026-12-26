package io.github.toyota32k.secureCamera.dialog

import android.Manifest
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import io.github.toyota32k.boodroid.data.PairingUri
import io.github.toyota32k.compose.dialog.UtComposeTaskViewModel
import io.github.toyota32k.compose.dialog.requestPermission
import io.github.toyota32k.logger.UtLog
import io.github.toyota32k.secureCamera.R
import io.github.toyota32k.secureCamera.SCApplication
import io.github.toyota32k.secureCamera.client.BooTubeDiscovery
import io.github.toyota32k.secureCamera.compose.LabeledCheckbox
import io.github.toyota32k.secureCamera.settings.SecureArchiveHost
import io.github.toyota32k.secureCamera.utils.appString
import io.github.toyota32k.secureCamera.utils.awaitTaskCatching
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** SecureArchive のアドレスを入力するダイアログ */
class AddressDialog(private val viewModel: AddressDialogViewModel) : TextInputDialog() {
    class AddressDialogViewModel : UtComposeTaskViewModel() {
        var isPrimary:Boolean = true
        val address = MutableStateFlow("")
        val isHttps = MutableStateFlow(false)
        var pairingHost: SecureArchiveHost? = null
            set(v) {
                field = v
                if (v!=null) {
                    address.value = v.address
                    isHttps.value = v.isHttps
                }
            }

        fun initialize(host: SecureArchiveHost?, isPrimary: Boolean) = apply {
            this.isPrimary = isPrimary
            if (host == null) return@apply
            if (host.isPairedHost) {
                pairingHost = host
            } else {
                address.value = host.address
                isHttps.value = host.isHttps
            }
        }

        val result: SecureArchiveHost?
            get() {
                return if (pairingHost != null && pairingHost?.address == address.value) {
                    pairingHost
                } else if (address.value.isNotBlank()) {
                    SecureArchiveHost(address.value, isHttps=isHttps.value)
                } else {
                    null
                }
            }

        /** mDNS の検索中か（ダイアログを閉じるまで続ける） */
        val discovering = MutableStateFlow(false)
        private val discovery = BooTubeDiscovery()
        val discoveredServers: StateFlow<List<BooTubeDiscovery.DiscoveredServer>> get() = discovery.services

        /** （開始されていなければ）mDNSの検索を開始する */
        fun discover() {
            launchSubTask {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN && !requestPermission(Manifest.permission.ACCESS_LOCAL_NETWORK)) {
                    logger.warn("ACCESS_LOCAL_NETWORK permission denied.")
                    return@launchSubTask
                }
                if (!discovering.value) {
                    discovering.value = true
                    discovery.start()
                }
            }
        }

        fun pairingWithQRCode() {
            if (!QRCodeDialog.hasCamera(SCApplication.instance)) return
            launchSubTask {
                if (requestPermission(Manifest.permission.CAMERA)) {
                    val tx = QRCodeDialog.show("Pairing", "Scan QR Code on your Boo App") {
                        it.startsWith("bootube:")
                    } ?: return@launchSubTask
                    pairingHost = PairingUri.parse(tx.toUri())?.toHost() ?: return@launchSubTask
                }
            }
        }

        override fun onCleared() {
            discovery.stop()
            super.onCleared()
        }
    }

    init {
        leftButtonType = ButtonType.CANCEL
        rightButtonType = ButtonType.DONE
        gravityOption = GravityOption.CENTER
        widthOption = WidthOption.LIMIT(400)
        heightOption = HeightOption.AUTO_SCROLL
        title = appString(if(viewModel.isPrimary) R.string.secure_archive_address else R.string.secure_archive_2nd_address)
    }

    @Composable
    override fun Content() {
        val address by viewModel.address.collectAsState()
        val isHttps by viewModel.isHttps.collectAsState()
        val discovering by viewModel.discovering.collectAsState()
        val focusRequester = remember { FocusRequester() }
        val focusManager = LocalFocusManager.current
        LaunchedEffect(Unit) { focusRequester.requestFocus() }

        Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 10.dp)) {
            Row {
                IconButton(onClick = viewModel::pairingWithQRCode) {
                    Icon(painterResource(R.drawable.ic_qr_code), stringResource(R.string.scan_qr_code))
                }
                if (!discovering) {
                    IconButton(onClick = viewModel::discover) {
                        Icon(painterResource(R.drawable.ic_search), stringResource(R.string.discover_servers))
                    }
                }
            }
            if (discovering) {
                DiscoveredServers()
            }
            OutlinedTextField(
                value = address,
                onValueChange = { viewModel.address.value = it },
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                singleLine = true,
                label = { Text(stringResource(R.string.address_hint)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                trailingIcon = if (address.isEmpty()) null else {
                    {
                        IconButton(onClick = { viewModel.address.value = "" }) {
                            Icon(painterResource(R.drawable.ic_close), stringResource(R.string.clear_text))
                        }
                    }
                },
            )
            LabeledCheckbox(stringResource(R.string.use_https), isHttps, { viewModel.isHttps.value = it })
        }
    }

    @Composable
    private fun DiscoveredServers() {
        val servers by viewModel.discoveredServers.collectAsState()
        Text(stringResource(R.string.discovered_servers_label), Modifier.padding(top = 4.dp), fontWeight = FontWeight.Bold)
        Box(Modifier.fillMaxWidth().heightIn(min = 60.dp, max = 160.dp), contentAlignment = Alignment.Center) {
            if (servers.isEmpty()) {
                Text(stringResource(R.string.no_servers_discovered), Modifier.padding(8.dp))
            }
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                servers.forEach { server ->
                    Row(
                        Modifier.fillMaxWidth().clickable { viewModel.pairingHost = server.toHost() }.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(server.serviceName, fontWeight = FontWeight.Bold)
                            val endpoint = "${server.host}:${server.port}"
                            // hostname があれば「TOYOTA-PC.local (192.168.0.153:3501)」形式
                            Text(if (server.hostname.isNullOrEmpty()) endpoint else "${server.hostname} ($endpoint)", fontSize = 12.sp)
                        }
                        Text(
                            if (server.isHttps) "HTTPS" else "HTTP",
                            Modifier.background(MaterialTheme.colorScheme.primary).padding(horizontal = 6.dp, vertical = 2.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }

    data class Result(val status:Boolean, val host: SecureArchiveHost?)

    companion object {
        private val logger = UtLog("Address", null, AddressDialog::class.java)

        /** @return 入力結果（host が null なら、登録を消す）。キャンセルされたら null */
        suspend fun show(initialHost: SecureArchiveHost?, isPrimary:Boolean): Result? {
            return awaitTaskCatching("editAddress", null) {
                val vm = createViewModel<AddressDialogViewModel>().initialize(initialHost, isPrimary)
                if (showDialog(AddressDialog(vm)).status.positive) Result(true, vm.result) else null
            }
        }
    }
}
