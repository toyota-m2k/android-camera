package io.github.toyota32k.secureCamera.dialog

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import io.github.toyota32k.compose.dialog.UtComposeDialog
import io.github.toyota32k.compose.dialog.UtComposeTaskViewModel
import io.github.toyota32k.compose.dialog.showOkCancelMessageBox
import io.github.toyota32k.media.lib.io.toAndroidFile
import io.github.toyota32k.media.lib.processor.Analyzer
import io.github.toyota32k.secureCamera.R
import io.github.toyota32k.secureCamera.SCApplication
import io.github.toyota32k.secureCamera.client.OkHttpInputFile
import io.github.toyota32k.secureCamera.client.auth.Authentication
import io.github.toyota32k.secureCamera.compose.ToggleGroup
import io.github.toyota32k.secureCamera.db.CloudStatus
import io.github.toyota32k.secureCamera.db.DBChange
import io.github.toyota32k.secureCamera.db.ItemEx
import io.github.toyota32k.secureCamera.db.Mark
import io.github.toyota32k.secureCamera.db.MetaDB
import io.github.toyota32k.secureCamera.db.Rating
import io.github.toyota32k.secureCamera.settings.SlotSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

class ItemDialog(private val viewModel: ItemViewModel) : UtComposeDialog() {
    class ItemViewModel : UtComposeTaskViewModel() {
        lateinit var item:MutableStateFlow<ItemEx>
        val metaDb = MetaDB[SlotSettings.currentSlotIndex]
        val enableSyncWithSA = SlotSettings.currentSlotFlow.value.sync

        enum class NextAction {
            None,
            EditItem,
            PurgeLocal,
            RestoreLocal,
            Repair,
            Delete,
            Merge,
        }

        /** ダイアログを閉じた後に実行する処理 */
        var nextAction = NextAction.None

        val rating = MutableStateFlow(Rating.RatingNone)
        val mark = MutableStateFlow(Mark.None)

        init {
            DBChange.observable.onEach {
                if (it.type == DBChange.Type.Update && it.itemId == item.value.id) {
                    // Update the item if it has changed in the database
                    val newItem = metaDb.itemExAt(it.itemId)
                    if (newItem!=null) {
                        item.value = newItem
                    }
                }
            }.launchIn(viewModelScope)
        }

        fun initFor(item:ItemEx) {
            this.item = MutableStateFlow(item)
            rating.value = item.rating
            mark.value = item.mark
        }

        suspend fun saveIfNeed():Boolean {
            return if(item.value.rating!=rating.value || item.value.mark != mark.value) {
                item.value = metaDb.updateMarkRating(item.value, mark.value, rating.value)
                true
            } else false
        }

        fun backup() {
            metaDb.backupToCloud(item.value)
        }

        fun showInformation() {
            CoroutineScope(Dispatchers.IO).launch {
                val item = item.value
                val inFile = if (item.cloud.isFileInLocal) {
                    metaDb.fileOf(item).toAndroidFile()
                } else {
                    val host = Authentication.authAndMessage() ?: return@launch
                    OkHttpInputFile(SCApplication.instance, metaDb.urlOf(item, host))
                }
                val summary = Analyzer.analyze(inFile)
                ReportTextDialog.show(item.name, summary.toString())
            }
        }

        override fun onCleared() {
            super.onCleared()
            metaDb.close()
        }
    }

    init {
        draggable = true
        scrollable = true
        widthOption = WidthOption.COMPACT
        heightOption = HeightOption.AUTO_SCROLL
        gravityOption = GravityOption.CENTER
        noHeader = true
        leftButtonType = ButtonType.CANCEL
        rightButtonType = ButtonType.OK
    }

    private fun closeAndDo(action: ItemViewModel.NextAction) {
        viewModel.nextAction = action
        onPositive()
    }

    private fun delete() {
        viewModel.launchSubTask {
            if (showOkCancelMessageBox("Delete Item", "Are you sure to delete this item?")) {
                closeAndDo(ItemViewModel.NextAction.Delete)
            }
        }
    }

    @Composable
    override fun Content() {
        val item by viewModel.item.collectAsState()
        val rating by viewModel.rating.collectAsState()
        val mark by viewModel.mark.collectAsState()
        val sync = viewModel.enableSyncWithSA
        // 幅は、レーティングの選択ボタンに合わせる
        Column(Modifier.width(280.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(item.nameForDisplay, Modifier.weight(1f))
                if (item.isVideo) {
                    ToolButton(R.drawable.ic_merge, "Merge") { closeAndDo(ItemViewModel.NextAction.Merge) }
                }
                ToolButton(R.drawable.ic_information, "Information") { viewModel.showInformation() }
                ToolButton(R.drawable.ic_trash, "Delete") { delete() }
            }
            Text(stringResource(R.string.rating_label), Modifier.padding(top = 10.dp))
            // 選択中のボタンをもう一度タップすると、選択を解除する
            ToggleGroup(
                Rating.entries.filter { it != Rating.RatingNone }, rating,
                { viewModel.rating.value = if (it == rating) Rating.RatingNone else it },
            ) { Icon(painterResource(it.icon), it.name) }
            Text(stringResource(R.string.mark_label), Modifier.padding(top = 10.dp))
            ToggleGroup(
                Mark.entries.filter { it != Mark.None }, mark,
                { viewModel.mark.value = if (it == mark) Mark.None else it },
                Modifier.align(Alignment.CenterHorizontally),
            ) { Icon(painterResource(it.iconId), it.name) }

            val center = Modifier.align(Alignment.CenterHorizontally)
            ActionButton(R.drawable.ic_edit, R.string.edit_video_title, center, 20.dp) { closeAndDo(ItemViewModel.NextAction.EditItem) }
            if (item.cloud == CloudStatus.Local && sync) {
                ActionButton(R.drawable.ic_upload, R.string.backup_title, center) { viewModel.backup() }
            }
            if (item.cloud == CloudStatus.Uploaded) {
                ActionButton(R.drawable.ic_wiper, R.string.purge_title, center) { closeAndDo(ItemViewModel.NextAction.PurgeLocal) }
            }
            if (item.cloud == CloudStatus.Cloud) {
                ActionButton(R.drawable.ic_download, R.string.restore_title, center) { closeAndDo(ItemViewModel.NextAction.RestoreLocal) }
            }
            if (item.cloud != CloudStatus.Cloud && sync) {
                ActionButton(R.drawable.ic_repair, R.string.repair_title, center) { closeAndDo(ItemViewModel.NextAction.Repair) }
            }
        }
    }

    @Composable
    private fun ToolButton(@DrawableRes icon: Int, description: String, onClick: () -> Unit) {
        IconButton(onClick) {
            Icon(painterResource(icon), description, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    @Composable
    private fun ActionButton(@DrawableRes icon: Int, @StringRes label: Int, modifier: Modifier, top: Dp = 5.dp, onClick: () -> Unit) {
        OutlinedButton(onClick, modifier.padding(top = top).widthIn(min = 150.dp)) {
            Icon(painterResource(icon), null, Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text(stringResource(label))
        }
    }
}
