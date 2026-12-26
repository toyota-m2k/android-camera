package io.github.toyota32k.monitor

import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.toyota32k.compose.dialog.UtComposeDialog
import io.github.toyota32k.compose.dialog.UtComposeTask
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * 前面・背面カメラを選択するダイアログ。選択が変わったら閉じる。
 */
class SettingDialog(private val initialFront: Boolean) : UtComposeDialog() {
    init {
        noHeader = true
        noFooter = true
        cancellable = true
        heightOption = HeightOption.COMPACT
        widthOption = WidthOption.COMPACT
        gravityOption = GravityOption.CENTER
    }

    @Composable
    override fun Content() {
        val front = if (status.positive) !initialFront else initialFront
        SingleChoiceSegmentedButtonRow {
            listOf(true to R.string.front, false to R.string.rear).forEachIndexed { index, (value, label) ->
                SegmentedButton(
                    selected = front == value,
                    onClick = { if (value != initialFront) onPositive() },
                    shape = SegmentedButtonDefaults.itemShape(index, 2),
                    modifier = Modifier.widthIn(min = 150.dp),
                ) {
                    Text(stringResource(label))
                }
            }
        }
    }

    companion object {
        fun show(frontCamera: MutableStateFlow<Boolean>) {
            UtComposeTask.launch(SettingDialog::class.java.name) {
                val initialFront = frontCamera.value
                if (showDialog(SettingDialog(initialFront)).status.ok) {
                    frontCamera.value = !initialFront
                }
            }
        }
    }
}
