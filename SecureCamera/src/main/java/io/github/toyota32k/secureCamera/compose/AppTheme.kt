package io.github.toyota32k.secureCamera.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import io.github.toyota32k.compose.dialog.UtComposeDialogHost
import io.github.toyota32k.compose.themes.UtTheme
import io.github.toyota32k.secureCamera.settings.Settings

/** テーマによらず使う色 */
object AppColors {
    val rec = Color(0xFFF50057)             // pink_a400
    val noRec = Color(0xFFFFB74D)           // orange_300
    val stop = Color(0xFF2979FF)            // blue_a400
    val skull = Color(0xFF7E57C2)           // deep_purple_400
    val warning = Color(0xFFFFFF8D)         // yellow_a100
}

/**
 * アプリのテーマ。設定（Settings.Design）が変わると、すぐに反映する。
 *
 * ウィンドウの背景（XML のテーマ）は端末の昼夜に従うので、画面全体に背景色を塗る。
 */
@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val settings by Settings.Design.themeSettings.collectAsState()
    UtTheme(settings) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground, content = content)
        }
    }
}

/**
 * Activity の画面全体：テーマとダイアログの表示場所。
 * Worker の進捗などは前面の Activity に表示されるので、すべての Activity でこれを使う。
 */
@Composable
fun AppScreen(content: @Composable () -> Unit) {
    AppTheme {
        UtComposeDialogHost(content = content)
    }
}
