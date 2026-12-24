package io.github.toyota32k.monitor

import android.Manifest
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.view.ViewGroup
import android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.camera.core.Camera
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.lifecycleScope
import io.github.toyota32k.compose.dialog.UtComposeDialogHost
import io.github.toyota32k.compose.dialog.UtComposeTask
import io.github.toyota32k.compose.dialog.requestPermission
import io.github.toyota32k.lib.camera.TcCamera
import io.github.toyota32k.lib.camera.TcCameraManager
import io.github.toyota32k.lib.camera.TcFacing
import io.github.toyota32k.lib.camera.gesture.CameraGestureManager
import io.github.toyota32k.lib.camera.gesture.ICameraGestureOwner
import io.github.toyota32k.logger.UtLog
import io.github.toyota32k.utils.UtLib
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity(), ICameraGestureOwner {
    private val logger = UtLog("MAIN")

    class MainViewModel : ViewModel() {
        val frontCameraSelected = MutableStateFlow(true)
        /** カメラの権限が与えられ、TcCameraManager の準備ができた */
        val cameraPrepared = MutableStateFlow(false)
    }

    private val cameraManager: TcCameraManager by lazy { TcCameraManager.initialize(this) }
    private var currentCamera: TcCamera? = null
    private val viewModel by viewModels<MainViewModel>()
    private lateinit var cameraGestureManager: CameraGestureManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        UtLib.initialize(applicationContext)
        enableEdgeToEdge()
        hideSystemBars()

        // libCamera には PreviewView を渡す必要があるので、ここで作って Compose に埋め込む
        previewView = PreviewView(this)
        setContent {
            MonitorTheme {
                UtComposeDialogHost {
                    CameraPreview(previewView)
                }
            }
        }

        requestCamera()
        lifecycleScope.launch {
            viewModel.cameraPrepared.first { it }
            viewModel.frontCameraSelected.collect { startCamera(TcFacing.ofFront(it)) }
        }

        cameraGestureManager = CameraGestureManager.Builder()
            .enableZoomGesture()
            .enableFocusGesture()
            .longTapCustomAction(this::settingDialog)
            .build(this)
        window.addFlags(FLAG_KEEP_SCREEN_ON)
    }

    /**
     * カメラの権限を要求し、TcCameraManager を準備する。
     * 権限の要求中に Activity が作り直されることがあるので、結果は ViewModel に入れる。
     */
    private fun requestCamera() {
        if (viewModel.cameraPrepared.value) return
        val viewModel = this.viewModel
        val cameraManager = this.cameraManager
        UtComposeTask.launch("MainActivity.requestCamera") {
            if (requestPermission(Manifest.permission.CAMERA)) {
                cameraManager.apply {
                    prepare()
                    // 可能なら HDR を要求する
                    requestHDR(TcFacing.FRONT, true)
                    requestHDR(TcFacing.BACK, true)
                }
                viewModel.cameraPrepared.value = true
            }
        }
    }

    private fun hideSystemBars() {
        WindowInsetsControllerCompat(window, window.decorView).let { controller ->
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private fun settingDialog():Boolean {
        SettingDialog.show(viewModel.frontCameraSelected)
        return true
    }

    private fun startCamera(cameraFacing: TcFacing) {
        try {
            val modes = cameraManager.cameraExtensions.capabilitiesOf(cameraFacing).fold(StringBuffer()) { acc, mode->
                if(acc.isNotEmpty()) {
                    acc.append(",")
                }
                acc.append(mode.toString())
                acc
            }.insert(0,"capabilities = ").toString()
            logger.debug(modes)

            currentCamera = cameraManager.createCamera(this) { builder->
                builder
                .selectCamera(cameraFacing)
                .standardPreview(previewView)
            }
        } catch (e: Throwable) {
            logger.error(e)
        }
    }

    // ICameraGestureOwner
    override val context: Context
        get() = this
    override val gestureScope: CoroutineScope
        get() = this.lifecycleScope
    override lateinit var previewView: PreviewView
        private set
    override val camera: Camera?
        get() = currentCamera?.camera
}

@Composable
private fun CameraPreview(previewView: PreviewView) {
    AndroidView(
        factory = { previewView.apply { (parent as? ViewGroup)?.removeView(this) } },
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.systemBars),
    )
}

/** 端末の壁紙の色に合わせたテーマ（Android 11 以前は標準の配色） */
@Composable
private fun MonitorTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    val colorScheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        else -> if (dark) darkColorScheme() else lightColorScheme()
    }
    MaterialTheme(colorScheme = colorScheme, content = content)
}
