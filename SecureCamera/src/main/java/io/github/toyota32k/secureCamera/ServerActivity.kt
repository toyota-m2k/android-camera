package io.github.toyota32k.secureCamera

import android.app.Application
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.toyota32k.compose.dialog.UtComposeDialog
import io.github.toyota32k.compose.dialog.UtComposeTask
import io.github.toyota32k.compose.dialog.showConfirmMessageBox
import io.github.toyota32k.compose.dialog.showOkCancelMessageBox
import io.github.toyota32k.compose.dialog.showRadioSelectionBox
import io.github.toyota32k.logger.UtLog
import io.github.toyota32k.secureCamera.client.TcClient
import io.github.toyota32k.secureCamera.client.auth.AuthHost
import io.github.toyota32k.secureCamera.client.auth.Authentication
import io.github.toyota32k.secureCamera.compose.AppScreen
import io.github.toyota32k.secureCamera.compose.LabeledCheckbox
import io.github.toyota32k.secureCamera.compose.SelectorBar
import io.github.toyota32k.secureCamera.db.MetaDB
import io.github.toyota32k.secureCamera.db.MetaData
import io.github.toyota32k.secureCamera.db.ScDB
import io.github.toyota32k.secureCamera.dialog.ProgressDialog
import io.github.toyota32k.secureCamera.server.NetworkUtils
import io.github.toyota32k.secureCamera.server.TcServer
import io.github.toyota32k.secureCamera.settings.Settings
import io.github.toyota32k.secureCamera.settings.SlotIndex
import io.github.toyota32k.secureCamera.settings.SlotSettings
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ServerActivity : ComponentActivity() {
    companion object {
        val logger = UtLog("SERVER")
    }
    class ServerViewModel(application: Application) : AndroidViewModel(application) {
        private val metaDb:ScDB = MetaDB[SlotSettings.currentSlotIndex]
        val port = Settings.Server.myPort
        val ssl = Settings.Server.ssl
        val server = TcServer(port)
        lateinit var address: String
        val myAddressText = MutableStateFlow("unknown")
        val statusString = MutableStateFlow("Starting...")
        val isBusy = MutableStateFlow(false)
        val isMaintenanceMode = MutableStateFlow(false)

        val selectedHost = MutableStateFlow<AuthHost?>(null)
        init {
            try {
                logger.debug("start server")
                isBusy.value = true
                server.start(ssl)
                statusString.value = "Ready"
                viewModelScope.launch {
                    address = NetworkUtils.getIpAddress(application)
                    myAddressText.value = "${if(ssl) "HTTPS" else "HTTP"} - $address:$port"
                    selectHost(silent=true)
                    isBusy.value = false
                }
            } catch(e:Throwable) {
                statusString.value = "Error"
                logger.error(e)
            }
        }

        fun changeHost() {
            viewModelScope.launch {
                if (isBusy.value) return@launch
                isBusy.value = true
                try {
                    selectHost(silent = false)
                } finally {
                    isBusy.value = false
                }
            }
        }

        private suspend fun selectHostCore(silent:Boolean):AuthHost? {
            if (Authentication.hosts.isEmpty()) {
                if (!silent) {
                    UtComposeTask.awaitResult("selectHostCore-error1") { showConfirmMessageBox(null, "No host registered.") }
                }
                return null
            }
            val connectables = Authentication.connectableHosts()
            if (connectables.isEmpty()) {
                if (!silent) {
                    UtComposeTask.awaitResult("selectHostCore-error2") { showConfirmMessageBox(null, "No active host found.") }
                }
                return null
            }
            if (connectables.size == 1) {
                val host = connectables.first()
                if (!silent) {
                    UtComposeTask.awaitResult("selectHostCore-error3") { showConfirmMessageBox(null, "${host.displayName}: single host") }
                }
                return host
            }
            return UtComposeTask.awaitResult("selectHostCore") {
                val items = connectables.map { it.displayName }.toTypedArray()
                val sel = showRadioSelectionBox("Select Host", items, 0)
                if (sel<0||connectables.size<=sel) {
                    if (!silent) {
                        showConfirmMessageBox(null, "No host selected.")
                    }
                    null
                } else connectables[sel]
            }
        }
        private suspend fun selectHost(silent:Boolean):AuthHost? {
            selectedHost.value = selectHostCore(silent)
            return selectedHost.value
        }
        private suspend fun authenticatedHost():AuthHost? {
            val sel = selectedHost.value ?: selectHost(silent=false) ?: return null
            if (!Authentication.authenticate(sel).message()) {
                return null
            }
            return sel
        }

        private suspend fun backupCore(title:String, message:String, backupReq:suspend (String)->Unit) {
            if (isBusy.value) return
            isBusy.value = true
            try {
                val decision = UtComposeTask.awaitResult("Server.backup") {
                    showOkCancelMessageBox(
                        title,
                        message,
                        "OK",
                        "Cancel"
                    )
                }
                if (!decision) {
                    return
                }
                backupReq("${address}:${port}")
            } finally {
                isBusy.value = false
            }
        }

        /**
         * SAに対してバックアップの開始を要求
         * - すべての（sync==trueの）MetaDBが対象
         */
        fun backup() {
            viewModelScope.launch {
                val host = authenticatedHost() ?: return@launch
                backupCore(
                    "Backup Media Files",
                    "Backup all media files to ${host.displayName}",
                ) { TcClient.requestBackupData(host, it) }
            }
        }

        /**
         * すべてのScDBを(SAが稼働している)PCにバックアップする
         * SAのDBも同じフォルダにバックアップされる。
         * ただし、DBのリストアは未実装。
         */
        fun backupDB() {
            viewModelScope.launch {
                val host = authenticatedHost() ?: return@launch
                backupCore(
                    "Backup Databases",
                    "Backup databases to ${host.displayName}",
                ) { TcClient.requestBackupDB(host,it)}
            }
        }

        /**
         * バックアップ済みアイテムのローカルファイルを一括削除
         * - カレントMetaDBだけが対象
         */
        fun purge() {
            isBusy.value = true
            viewModelScope.launch {
                try {
                    metaDb.purgeAllLocalFiles()
                } catch(_:Throwable) {
                } finally {
                    isBusy.value = false
                }
            }
        }

        /**
         * SAにバックアップ後、ローカルで削除してしまったファイルを、SAから取得しなおして復元する。
         * - カレントMetaDBだけが対象
         */
        fun repair() {
            isBusy.value = true
            viewModelScope.launch {
                try {
                    val host = authenticatedHost() ?: return@launch
                    val itemsOnServer = TcClient.getListForRepair(host, SlotSettings.currentSlotIndex) ?: return@launch
                    val itemsOnLocal = metaDb.list(PlayerActivity.ListMode.ALL).fold(mutableMapOf<Int, MetaData>()) { map, item -> map.apply { put(item.id, item)} }
                    var count = 0
                    for(item in itemsOnServer) {
                        if(!itemsOnLocal.contains(item.originalId)) {
                            // サーバーにのみ存在するレコード
                            logger.debug("found target item: ${item.name} / ${item.id}")
                            metaDb.repairWithBackup(SCApplication.instance, item, host)
                            count++
                        }
                    }
                    logger.debug("$count items has been repaired.")
                } finally {
                    isBusy.value = false
                }
            }
        }

        /**
         * 新しいデバイスから、SAに古いデバイスの移行を依頼する。
         * SAは、登録されているデバイスの一覧を返してくるので、Private Camera側でターゲットデバイスを選択すれば、
         * そのデバイスで登録されたメディアファイルのオーナーが、このデバイスに書き変わり、PlayerActivityの一覧に列挙される。
         * 移行したメディアファイルは、「アップロード＆パージ済み」になっており、必要ならRestoreすることができる。
         */
        fun migrate() {
            logger.debug()

            UtComposeTask.launch("migrate") {
                isBusy.value = true
                try {
                    val host = authenticatedHost() ?: return@launch
                    // ターゲットデバイスを選択し、サーバーに対してマイグレーションの開始を宣言する。
                    val migration = try {
                        prepareMigration(host, this)
                    } catch(e:Throwable) {
                        logger.error(e, "migration cannot be started")
                        showConfirmMessageBox(
                            "Migration",
                            message = "${e.javaClass.simpleName} ${e.message ?: "unknown exception."}"
                        )
                        null
                    } ?: return@launch

                    // プログレスダイアログの準備
                    val pvm = createViewModel<ProgressDialog.ProgressViewModel>()
                    pvm.message.value = "Migrating..."
                    val progressDialog = ProgressDialog(pvm)

                    // マイグレーション本体
                    var succeeded = false
                    try {
                        // プログレスダイアログをモーダル表示
                        launchSubTask { showDialog(progressDialog) }
                        succeeded = migrateCore(this, migration, pvm)
                    } catch (e: Throwable) {
                        logger.error(e, "migration failed")
                        showConfirmMessageBox(
                            "Migration",
                            message = "${e.javaClass.simpleName} ${e.message ?: "unknown exception."}"
                        )
                    } finally {
                        // プログレスダイアログを閉じる
                        progressDialog.complete(if (succeeded) UtComposeDialog.Status.POSITIVE else UtComposeDialog.Status.NEGATIVE)
                        // サーバーに対して、マイグレーションの終了を宣言する
                        TcClient.endMigration(migration)
                    }
                } finally {
                    isBusy.value = false
                }
            }
        }

        // 長い文字列（UUID）を XXXXX...XXXXX の書式に短縮する。
        private fun shorten(text:String, head:Int=5, tail:Int=5):String {
            return if(text.length>head+tail) {
                "${text.substring(0, head)}...${text.substring(text.length-tail)}"
            } else {
                text
            }
        }

        private suspend fun prepareMigration(host: AuthHost, task: UtComposeTask) : TcClient.MigrationInfo? {
            val devices = TcClient.getDeviceListForMigration(host)
            var message:String? = null
            while (true) {
                if (devices.isNullOrEmpty()) {
                    message = "No devices found."
                    break
                }
                val index = task.showRadioSelectionBox(
                    "Select Device",
                    devices.map { "${it.name} - ${shorten(it.clientId)}" }.toTypedArray(),
                    0
                )
                if (index<0) {
                    // cancelled
                    break
                }
                if (!task.showOkCancelMessageBox(
                        "Migration",
                        "Are you sure to migrate data from ${devices[index].name}?"
                    )
                ) {
                    // cancelled
                    break
                }

                val device = devices[index]

                val migration = TcClient.startMigration(host,device)
                if (migration == null) {
                    message = "Failed to start migration."
                    break
                }
                if (migration.list.isEmpty()) {
                    // サーバーの仕様上、空のリストを返すことはないが、念のためチェック
                    message = "No data to migrate from ${device.name}."
                    break
                }
                return migration
            }
            if (message!=null) {
                task.showConfirmMessageBox("Migration", message)
            }
            return null
        }

        private suspend fun migrateCore(task: UtComposeTask, migration:TcClient.MigrationInfo, pvm:ProgressDialog.ProgressViewModel):Boolean {
            val cancelled = AtomicBoolean(false)
            pvm.onCancel { cancelled.set(true) }

            val message = withContext(Dispatchers.IO) {
                MetaDB.dbCache().use { dbCache ->
                    var imported = 0
                    var invalid = 0
                    for (entry in migration.list) {
                        if (cancelled.get()) {
                            logger.debug("migration cancelled at $imported/$invalid/${migration.list.size}")
                            return@use null
                        }
                        imported++
                        pvm.progress.value = imported * 100 / migration.list.size
                        pvm.progressText.value = "$imported / ${migration.list.size}"
                        // 端末側DBに移行データのエントリーを作る
                        val data = dbCache[SlotIndex.fromIndex(entry.slot)].migrateOne(migration.handle, entry)
                        // DB的に移行が出来たことをサーバーに知らせる
                        val result = TcClient.reportMigratedOne(migration, entry, data.id)
                        if (!result) {
                            // この状態になったら
                            // - この端末内に、エントリーが追加されている
                            // - サーバー上での移行が失敗しているので、参照先のないエントリーになる。
                            // つまり、表示できないエントリーができてしまう。
                            // ロールバックしようかとも考えたが、万が一、サーバーのDB書き換えが成功しているのに通信エラーなどで、
                            // 応答が得られず、ここに入ってくる可能性があり、その場合は、存在するのに、どの端末からも見えないエントリーに
                            // なってしまうリスクがあるので、ここは無視して、見えないだけの余分なエントリーが追加されてしまうほうが安全サイドと考えた。
                            invalid++
                            logger.error("failed to update item in SecureArchive: ${data.name} / ${data.id}")
                        }
                    }
                    logger.debug("selected device: ${migration.deviceInfo.name} / ${migration.deviceInfo.clientId}")
                    "Migration completed.\nImported: $imported (Invalid: $invalid) / Total: ${migration.list.size}"
                }
            } ?: return false
            task.showConfirmMessageBox("Migration", message)
            return true
        }

        override fun onCleared() {
            super.onCleared()
            server.close()
            metaDb.close()
            logger.debug("stop server")
        }
    }

    private val viewModel by viewModels<ServerViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AppScreen { ServerScreen(viewModel) }
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
}

@Composable
private fun ServerScreen(viewModel: ServerActivity.ServerViewModel) {
    val status by viewModel.statusString.collectAsState()
    val host by viewModel.selectedHost.collectAsState()
    val myAddress by viewModel.myAddressText.collectAsState()
    val busy by viewModel.isBusy.collectAsState()
    val maintenance by viewModel.isMaintenanceMode.collectAsState()
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SelectorBar(host?.displayName ?: "Host is not selected.", "Select host", viewModel::changeHost)
        Text(myAddress, Modifier.padding(top = 10.dp))
        Text("Status: $status", Modifier.padding(top = 10.dp))
        if (!maintenance) {
            ServerButton(R.string.backup, !busy, viewModel::backup)
            ServerButton(R.string.purge, !busy, viewModel::purge)
        }
        LabeledCheckbox(stringResource(R.string.maintenance), maintenance, { viewModel.isMaintenanceMode.value = it }, Modifier.padding(top = 20.dp))
        if (maintenance) {
            ServerButton(R.string.repair, !busy, viewModel::repair)
            ServerButton(R.string.migrate, !busy, viewModel::migrate)
            ServerButton(R.string.backup_db, true, viewModel::backupDB)
        }
        Box(Modifier.padding(top = 20.dp).size(48.dp), contentAlignment = Alignment.Center) {
            if (busy) CircularProgressIndicator(Modifier.size(24.dp))
        }
    }
}

@Composable
private fun ServerButton(@StringRes label: Int, enabled: Boolean, onClick: () -> Unit) {
    Button(onClick, Modifier.padding(top = 20.dp).width(200.dp), enabled = enabled) { Text(stringResource(label)) }
}
