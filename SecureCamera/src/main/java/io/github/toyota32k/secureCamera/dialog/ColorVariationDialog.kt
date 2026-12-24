package io.github.toyota32k.secureCamera.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import io.github.toyota32k.compose.dialog.UtComposeDialog
import io.github.toyota32k.compose.themes.BuiltInThemes
import io.github.toyota32k.compose.themes.ContrastLevel
import io.github.toyota32k.compose.themes.NightMode
import io.github.toyota32k.secureCamera.R
import io.github.toyota32k.secureCamera.compose.DropdownField
import io.github.toyota32k.secureCamera.settings.Settings
import io.github.toyota32k.secureCamera.utils.appString
import io.github.toyota32k.secureCamera.utils.awaitTaskCatching
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * テーマ（配色・コントラスト・Day & Night）を選択するダイアログ
 */
class ColorVariationDialog(private val viewModel: ColorVariationViewModel) : UtComposeDialog() {
    class ColorVariationViewModel : ViewModel() {
        val settings = MutableStateFlow(Settings.Design.themeSettings.value)
        fun save() {
            Settings.Design.update(settings.value)
        }
    }

    init {
        title = appString(R.string.color_variation)
        heightOption = HeightOption.COMPACT
        widthOption = WidthOption.LIMIT(400)
        leftButtonType = ButtonType.CANCEL
        rightButtonType = ButtonType.OK
        gravityOption = GravityOption.RIGHT_TOP
        draggable = true
    }

    @Composable
    override fun Content() {
        val flow = viewModel.settings
        val settings by flow.collectAsState()
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DropdownField(stringResource(R.string.day_night_hint), NightMode.entries, settings.nightMode, { v -> flow.update { it.copy(nightMode = v) } }, Modifier.fillMaxWidth()) { it.name }
            DropdownField(stringResource(R.string.color_contrast_hint), ContrastLevel.entries, settings.contrast, { v -> flow.update { it.copy(contrast = v) } }, Modifier.fillMaxWidth()) { it.name }
            DropdownField(stringResource(R.string.theme_hint), BuiltInThemes.all, settings.theme, { v -> flow.update { it.copy(theme = v) } }, Modifier.fillMaxWidth()) { it.name }
        }
    }

    companion object {
        /** OK で閉じたら、設定を保存して画面に反映する。 */
        suspend fun show() {
            awaitTaskCatching(ColorVariationDialog::class.java.name, Unit) {
                val vm = createViewModel<ColorVariationViewModel>()
                if (showDialog(ColorVariationDialog(vm)).status.ok) {
                    vm.save()
                }
            }
        }
    }
}
