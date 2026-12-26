package io.github.toyota32k.secureCamera

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import io.github.toyota32k.logger.UtLog
import io.github.toyota32k.secureCamera.compose.AppColors
import io.github.toyota32k.secureCamera.compose.AppScreen
import io.github.toyota32k.secureCamera.compose.SelectorBar
import io.github.toyota32k.secureCamera.dialog.BulseDialog
import io.github.toyota32k.secureCamera.dialog.ColorVariationDialog
import io.github.toyota32k.secureCamera.dialog.PasswordDialog
import io.github.toyota32k.secureCamera.dialog.SettingDialog
import io.github.toyota32k.secureCamera.dialog.SlotDialog
import io.github.toyota32k.secureCamera.settings.SlotSettings
import io.github.toyota32k.secureCamera.utils.PackageUtil
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlin.reflect.KClass

class MainActivity : ComponentActivity() {
    companion object {
        val logger = UtLog("MAIN")
    }

    class MainViewModel : ViewModel() {
        val busy = MutableStateFlow(false)
        /** 開く画面（ダイアログの表示中に回転しても失われないよう、Activity が受け取るまで保持する） */
        val nextActivity = MutableStateFlow<KClass<out Activity>?>(null)

        /** 処理（ダイアログの表示）が終わるまで、ボタンを無効にする */
        fun runBusy(action: suspend () -> Unit) {
            busy.value = true
            viewModelScope.launch {
                try {
                    action()
                } catch (e: Throwable) {
                    logger.error(e)
                } finally {
                    busy.value = false
                }
            }
        }

        fun setupSlots() = runBusy { SlotDialog.show() }

        fun startCamera() {
            nextActivity.value = CameraActivity::class
        }

        fun startPlayer() = runBusy {
            if (PasswordDialog.checkPassword("Player", canceller=null, slot = SlotSettings.currentSlotIndex)) {
                nextActivity.value = PlayerActivity::class
            } else {
                logger.error("Incorrect Password")
            }
        }

        fun startServer() = runBusy {
            if (PasswordDialog.checkPassword("Server", canceller=null)) {
                nextActivity.value = ServerActivity::class
            }
        }

        fun setting() = runBusy { SettingDialog.show() }
        fun colorVariation() = runBusy { ColorVariationDialog.show() }
        fun bulse() = runBusy { BulseDialog.bulse() }
    }

    private val viewModel by viewModels<MainViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AppScreen { MainScreen(viewModel) }
        }
        viewModel.nextActivity.filterNotNull().onEach {
            viewModel.nextActivity.value = null
            startActivity(Intent(this, it.java))
        }.launchIn(lifecycleScope)
    }
}

@Composable
private fun MainScreen(viewModel: MainActivity.MainViewModel) {
    val context = LocalContext.current
    val busy by viewModel.busy.collectAsState()
    val slot by SlotSettings.currentSlotFlow.collectAsState()
    var showMenu by remember { mutableStateOf(false) }
    val enabled = !busy && !showMenu
    val buttonModifier = Modifier.padding(top = 10.dp).width(200.dp)
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "${PackageUtil.appName(context)} v${PackageUtil.getVersion(context)} ${if (BuildConfig.DEBUG) "(d)" else ""}",
            fontSize = 20.sp, fontWeight = FontWeight.Bold,
        )
        SelectorBar(
            slot.safeSlotName, stringResource(R.string.slot_dialog_title), viewModel::setupSlots,
            Modifier.padding(vertical = 10.dp).width(200.dp), Modifier.weight(1f), 18.sp, enabled,
        )
        Button(viewModel::startCamera, buttonModifier, enabled) { Text(stringResource(R.string.camera)) }
        Button(viewModel::startPlayer, buttonModifier, enabled) { Text(stringResource(R.string.player)) }
        Button(viewModel::startServer, buttonModifier.padding(top = 10.dp), enabled) { Text(stringResource(R.string.server)) }
        Box {
            LongPressButton(stringResource(R.string.settings), viewModel::setting, { showMenu = true }, buttonModifier, enabled)
            SettingMenu(showMenu, { showMenu = false }, viewModel)
        }
    }
}

/** 長押しに対応したボタン（見た目は Button と同じ） */
@Composable
private fun LongPressButton(label: String, onClick: () -> Unit, onLongPress: () -> Unit, modifier: Modifier, enabled: Boolean) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier
            .height(40.dp)
            .clip(CircleShape)
            .background(if (enabled) colors.primary else colors.onSurface.copy(alpha = 0.1f))
            .combinedClickable(enabled = enabled, role = Role.Button, onClick = onClick, onLongClick = onLongPress),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (enabled) colors.onPrimary else colors.onSurface.copy(alpha = 0.38f), style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun SettingMenu(expanded: Boolean, onDismiss: () -> Unit, viewModel: MainActivity.MainViewModel) {
    var dangerous by remember(expanded) { mutableStateOf(false) }
    DropdownMenu(expanded, onDismiss) {
        if (!dangerous) {
            MenuItem(R.string.system_settings, R.drawable.ic_setting) { onDismiss(); viewModel.setting() }
            MenuItem(R.string.color_settings, R.drawable.ic_palette) { onDismiss(); viewModel.colorVariation() }
            MenuItem(R.string.dangerous_settings, R.drawable.ic_radiation, Color.Unspecified) { dangerous = true }
        } else {
            MenuItem(R.string.bulse, R.drawable.ic_skull, AppColors.skull) { onDismiss(); viewModel.bulse() }
        }
    }
}

@Composable
private fun MenuItem(@StringRes label: Int, @DrawableRes icon: Int, tint: Color = MaterialTheme.colorScheme.onSurfaceVariant, onClick: () -> Unit) {
    DropdownMenuItem({ Text(stringResource(label)) }, onClick, leadingIcon = { Icon(painterResource(icon), null, tint = tint) })
}
