package io.github.toyota32k.secureCamera.dialog

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import io.github.toyota32k.compose.dialog.UtComposeDialog
import io.github.toyota32k.compose.dialog.UtComposeTask
import io.github.toyota32k.secureCamera.R
import io.github.toyota32k.secureCamera.compose.InlineDatePicker
import io.github.toyota32k.secureCamera.compose.LabeledCheckbox
import io.github.toyota32k.secureCamera.compose.LabeledRadioButton
import io.github.toyota32k.secureCamera.settings.Settings
import io.github.toyota32k.secureCamera.utils.DPDate
import io.github.toyota32k.secureCamera.utils.appString
import kotlinx.coroutines.flow.MutableStateFlow

class PlayListSettingDialog(private val viewModel: PlayListSettingViewModel) : UtComposeDialog() {
    class PlayListSettingViewModel : ViewModel() {
        enum class EditingMode {
            None, EditingStart, EditingEnd,
        }
        var minDate: DPDate = DPDate.Invalid
        var maxDate: DPDate = DPDate.Today
        val orderByDate = MutableStateFlow(false)   // ascendant:false / descendant:true
        val enableStartDate = MutableStateFlow(false)
        val enableEndDate = MutableStateFlow(false)
        val startDate = MutableStateFlow(DPDate.Today)
        val endDate = MutableStateFlow(DPDate.Today)
        val cloudTestMode = MutableStateFlow(false)
        val onlyUnBackedUpItems = MutableStateFlow(false)
        val editingMode = MutableStateFlow(EditingMode.None)
        val allowDelete = MutableStateFlow(false)

        fun toggleEditingMode(mode: EditingMode) {
            editingMode.value = if (editingMode.value == mode) EditingMode.None else mode
        }

        private fun normalizeDateRange() {
            if(startDate.value.isValid && endDate.value.isValid && startDate.value>endDate.value) {
                val d = startDate.value
                startDate.value = endDate.value
                endDate.value = d
            }
        }
        fun load(minDate: DPDate, maxDate: DPDate) {
            this.minDate = minDate
            this.maxDate = maxDate
            orderByDate.value = Settings.PlayListSetting.sortOrder
            enableStartDate.value = Settings.PlayListSetting.enableStartDate
            enableEndDate.value = Settings.PlayListSetting.enableEndDate
            startDate.value = if(Settings.PlayListSetting.startDate.isValid) {
                if(minDate>Settings.PlayListSetting.startDate) minDate else Settings.PlayListSetting.startDate
            } else minDate
            endDate.value = if(Settings.PlayListSetting.endDate.isValid) {
                if(maxDate<Settings.PlayListSetting.endDate) maxDate else Settings.PlayListSetting.endDate
            } else maxDate
            normalizeDateRange()
            onlyUnBackedUpItems.value = Settings.PlayListSetting.onlyUnBackedUpItems
            cloudTestMode.value = Settings.PlayListSetting.cloudTestMode
            allowDelete.value = Settings.PlayListSetting.allowDelete
        }

        fun save() {
            normalizeDateRange()
            Settings.PlayListSetting.sortOrder = orderByDate.value
            Settings.PlayListSetting.enableStartDate = enableStartDate.value
            Settings.PlayListSetting.enableEndDate = enableEndDate.value
            Settings.PlayListSetting.startDate = startDate.value
            Settings.PlayListSetting.endDate = endDate.value
            Settings.PlayListSetting.cloudTestMode = cloudTestMode.value
            Settings.PlayListSetting.onlyUnBackedUpItems = onlyUnBackedUpItems.value
            Settings.PlayListSetting.allowDelete = allowDelete.value
        }
    }

    init {
        leftButtonType = ButtonType.CANCEL
        rightButtonType = ButtonType.DONE
        gravityOption = GravityOption.CENTER
        widthOption = WidthOption.LIMIT(400)
        heightOption = HeightOption.AUTO_SCROLL
        title = appString(R.string.playlist_setting_title)
    }

    override fun onPositive() {
        viewModel.save()
        super.onPositive()
    }

    @Composable
    override fun Content() {
        val orderByDate by viewModel.orderByDate.collectAsState()
        val onlyUnBackedUp by viewModel.onlyUnBackedUpItems.collectAsState()
        val allowDelete by viewModel.allowDelete.collectAsState()
        val cloudTestMode by viewModel.cloudTestMode.collectAsState()
        Column(Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.order_by_date))
            LabeledRadioButton(stringResource(R.string.order_by_date_asc), !orderByDate, { viewModel.orderByDate.value = false })
            LabeledRadioButton(stringResource(R.string.order_by_date_desc), orderByDate, { viewModel.orderByDate.value = true })
            DateItem(stringResource(R.string.start_date), viewModel.enableStartDate, viewModel.startDate, PlayListSettingViewModel.EditingMode.EditingStart)
            DateItem(stringResource(R.string.end_date), viewModel.enableEndDate, viewModel.endDate, PlayListSettingViewModel.EditingMode.EditingEnd)
            LabeledCheckbox(stringResource(R.string.only_unbacked_up_items), onlyUnBackedUp, { viewModel.onlyUnBackedUpItems.value = it })
            LabeledCheckbox(stringResource(R.string.allow_delete), allowDelete, { viewModel.allowDelete.value = it })
            LabeledCheckbox(stringResource(R.string.cloud_test_mode), cloudTestMode, { viewModel.cloudTestMode.value = it })
        }
    }

    @Composable
    private fun DateItem(label: String, enableFlow: MutableStateFlow<Boolean>, dateFlow: MutableStateFlow<DPDate>, mode: PlayListSettingViewModel.EditingMode) {
        val enabled by enableFlow.collectAsState()
        val date by dateFlow.collectAsState()
        val editing by viewModel.editingMode.collectAsState()
        LabeledCheckbox(label, enabled, { enableFlow.value = it })
        if (enabled) {
            TextButton({ viewModel.toggleEditingMode(mode) }) { Text(date.toString(), fontSize = 18.sp) }
            if (editing == mode) {
                InlineDatePicker(date, {
                    dateFlow.value = it
                    viewModel.editingMode.value = PlayListSettingViewModel.EditingMode.None
                })
            }
        }
    }

    companion object {
        suspend fun show(minDate:DPDate, maxDate:DPDate):Boolean {
            return UtComposeTask.awaitResult("playListSettingDialog.show") {
                val vm = createViewModel<PlayListSettingViewModel>().apply { load(minDate, maxDate) }
                showDialog(PlayListSettingDialog(vm)).status.ok
            }
        }
    }
}
