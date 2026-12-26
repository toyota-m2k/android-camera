package io.github.toyota32k.secureCamera.dialog

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.toyota32k.compose.dialog.UtComposeDialog
import io.github.toyota32k.compose.dialog.UtComposeTask

/** 長いテキストを表示するダイアログ */
class ReportTextDialog(private val label: String, private val message: String) : UtComposeDialog() {
    init {
        gravityOption = GravityOption.CENTER
        widthOption = WidthOption.FULL
        heightOption = HeightOption.FULL
        rightButtonType = ButtonType.CLOSE
        noHeader = true
    }

    @Composable
    override fun Content() {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp)) {
            if (label.isNotBlank()) {
                Text(label, Modifier.padding(bottom = 10.dp))
            }
            Text(message)
        }
    }

    companion object {
        fun show(label:String, message:String) {
            UtComposeTask.launch(ReportTextDialog::class.java.name) {
                showDialog(ReportTextDialog(label, message))
            }
        }
    }
}
