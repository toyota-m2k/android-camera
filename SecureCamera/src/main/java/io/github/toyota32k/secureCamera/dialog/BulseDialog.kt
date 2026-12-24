package io.github.toyota32k.secureCamera.dialog

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import io.github.toyota32k.compose.dialog.UtComposeDialog
import io.github.toyota32k.compose.dialog.UtComposeTask
import io.github.toyota32k.logger.UtLog
import io.github.toyota32k.secureCamera.R
import io.github.toyota32k.secureCamera.compose.AppColors
import io.github.toyota32k.secureCamera.compose.LabeledCheckbox
import io.github.toyota32k.secureCamera.db.MetaDB
import kotlinx.coroutines.flow.MutableStateFlow

class BulseDialog(private val viewModel: BulseViewModel) : UtComposeDialog() {
    class BulseViewModel : ViewModel() {
        val agree = MutableStateFlow(false)
    }

    init {
        noFooter = true
        noHeader = true
        cancellable = true
        gravityOption = GravityOption.CENTER
        widthOption = WidthOption.LIMIT(400)
        heightOption = HeightOption.AUTO_SCROLL     // 横向きでもボタンまで届くようにする
        bodyPadding = PaddingValues(0.dp)
    }

    @Composable
    override fun Content() {
        val agree by viewModel.agree.collectAsState()
        Column(Modifier.fillMaxWidth().background(Color.Black), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(painterResource(R.drawable.ic_skull), null, Modifier.padding(vertical = 20.dp).size(50.dp), tint = AppColors.skull)
            Text(
                stringResource(R.string.msg_confirm),
                Modifier.padding(20.dp),
                color = AppColors.warning,
                fontSize = 30.sp,
                lineHeight = 36.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            CompositionLocalProvider(LocalContentColor provides Color.White) {
                LabeledCheckbox(stringResource(R.string.agree_statement), agree, { viewModel.agree.value = it }, Modifier.padding(top = 20.dp))
            }
            Row(
                Modifier.padding(top = 20.dp).fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally),
            ) {
                Button(onClick = { onNegative() }) { Text(stringResource(R.string.reject)) }
                OutlinedButton(
                    onClick = {
                        logger.debug { "bulse" }
                        onPositive()
                    },
                    enabled = agree,
                ) { Text(stringResource(R.string.accept)) }
            }
        }
    }

    companion object {
        private val logger = UtLog("Bulse", null, BulseDialog::class.java)
        fun bulse() {
            UtComposeTask.launch("Bulse") {
                val vm = createViewModel<BulseViewModel>()
                if (showDialog(BulseDialog(vm)).status.ok) {
                    MetaDB.bulse()
                }
            }
        }
    }
}
