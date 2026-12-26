package io.github.toyota32k.secureCamera.dialog

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import io.github.toyota32k.secureCamera.R
import io.github.toyota32k.secureCamera.compose.LabeledCheckbox
import io.github.toyota32k.secureCamera.settings.SlotIndex
import io.github.toyota32k.secureCamera.settings.SlotInfo
import io.github.toyota32k.secureCamera.settings.SlotSettings
import io.github.toyota32k.secureCamera.utils.appString
import io.github.toyota32k.secureCamera.utils.awaitTaskCatching
import kotlinx.coroutines.flow.MutableStateFlow

class SlotDialog(private val viewModel: SlotDialogViewModel) : TextInputDialog() {
    class SlotDialogViewModel : ViewModel() {
        val defaultSlotName = MutableStateFlow(SlotSettings.defaultSlotName)
        val currentSlotIndex = MutableStateFlow(SlotSettings.currentSlotIndex)

        class SlotParams(slotInfo:SlotInfo, @param:StringRes val label:Int, @param:StringRes val hint:Int) {
            val index = slotInfo.index
            val name = MutableStateFlow(slotInfo.slotName?:"")
            val inUse = MutableStateFlow(slotInfo.inUse)
            val sync = MutableStateFlow(slotInfo.sync)
            val secure = MutableStateFlow(slotInfo.secure)
        }
        val slotParams = listOf(
            SlotParams(SlotSettings[SlotIndex.SLOT1], R.string.slot_1_name, R.string.slot_1_name_hint),
            SlotParams(SlotSettings[SlotIndex.SLOT2], R.string.slot_2_name, R.string.slot_2_name_hint),
            SlotParams(SlotSettings[SlotIndex.SLOT3], R.string.slot_3_name, R.string.slot_3_name_hint),
            SlotParams(SlotSettings[SlotIndex.SLOT4], R.string.slot_4_name, R.string.slot_4_name_hint),
        )

        fun save() {
            SlotSettings.defaultSlotName = defaultSlotName.value
            for (params in slotParams) {
                SlotSettings[params.index] = SlotSettings[params.index].update(
                    slotName = params.name.value,
                    inUse = params.inUse.value,
                    sync = params.sync.value,
                    secure = params.secure.value)
            }
            // currentSlotFlow に編集後の内容が入るよう、各スロットを保存してから切り替える
            SlotSettings.setCurrentSlot(currentSlotIndex.value)
            SlotSettings.refreshCurrentSlot()
        }
    }

    init {
        leftButtonType = ButtonType.CANCEL
        rightButtonType = ButtonType.DONE
        gravityOption = GravityOption.CENTER
        cancellable = true
        draggable = true
        heightOption = HeightOption.AUTO_SCROLL
        widthOption = WidthOption.LIMIT(400)
        title = appString(R.string.slot_dialog_title)
    }

    override suspend fun confirmToCompletePositive(): Boolean {
        viewModel.save()
        return true
    }

    @Composable
    override fun Content() {
        val current by viewModel.currentSlotIndex.collectAsState()
        val defaultName by viewModel.defaultSlotName.collectAsState()
        Column(Modifier.fillMaxWidth()) {
            SlotRadio(stringResource(R.string.default_slot_name), current == SlotIndex.DEFAULT, true, { viewModel.currentSlotIndex.value = SlotIndex.DEFAULT })
            NameField(defaultName, { viewModel.defaultSlotName.value = it }, stringResource(R.string.default_slot_name_hint), true)
            viewModel.slotParams.forEach { params ->
                val name by params.name.collectAsState()
                val inUse by params.inUse.collectAsState()
                val sync by params.sync.collectAsState()
                val secure by params.secure.collectAsState()
                val label = stringResource(params.label)
                val inUseLabel = "$label ${stringResource(R.string.slot_in_use)}"
                Row(Modifier.fillMaxWidth().padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    SlotRadio(label, current == params.index, inUse, { viewModel.currentSlotIndex.value = params.index }, Modifier.weight(1f))
                    Text(stringResource(R.string.slot_in_use), Modifier.padding(end = 8.dp))
                    Switch(inUse, { params.inUse.value = it }, Modifier.semantics { contentDescription = inUseLabel })
                }
                NameField(name, { params.name.value = it }, stringResource(params.hint), inUse)
                Row(Modifier.padding(start = 20.dp)) {
                    LabeledCheckbox(stringResource(R.string.slot_secure), secure, { params.secure.value = it }, enabled = inUse)
                    LabeledCheckbox(stringResource(R.string.slot_sync), sync, { params.sync.value = it }, Modifier.padding(start = 16.dp), enabled = inUse)
                }
            }
        }
    }

    @Composable
    private fun SlotRadio(label: String, selected: Boolean, enabled: Boolean, onSelect: () -> Unit, modifier: Modifier = Modifier) {
        Row(
            modifier.selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onSelect).heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected, onClick = null, enabled = enabled, modifier = Modifier.padding(horizontal = 8.dp))
            Text(label, Modifier.padding(end = 8.dp), fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }

    @Composable
    private fun NameField(value: String, onChange: (String) -> Unit, hint: String, enabled: Boolean) {
        OutlinedTextField(value, onChange, Modifier.fillMaxWidth().padding(start = 20.dp), enabled = enabled, singleLine = true, placeholder = { Text(hint) })
    }

    companion object {
        suspend fun show() {
            awaitTaskCatching("slotDialog", Unit) {
                val vm = createViewModel<SlotDialogViewModel>()
                showDialog(SlotDialog(vm))
            }
        }
    }
}
