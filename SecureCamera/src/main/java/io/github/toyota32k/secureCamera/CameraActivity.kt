package io.github.toyota32k.secureCamera

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.os.Bundle
import android.view.KeyEvent
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.camera.core.Camera
import androidx.camera.core.ExperimentalZeroShutterLag
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import io.github.toyota32k.compose.dialog.UtComposeTask
import io.github.toyota32k.compose.dialog.requestPermissions
import io.github.toyota32k.lib.camera.TcAspect
import io.github.toyota32k.lib.camera.TcCamera
import io.github.toyota32k.lib.camera.TcCameraManager
import io.github.toyota32k.lib.camera.TcCameraManipulator
import io.github.toyota32k.lib.camera.TcFacing
import io.github.toyota32k.lib.camera.gesture.ICameraGestureOwner
import io.github.toyota32k.lib.camera.usecase.ITcUseCase
import io.github.toyota32k.lib.camera.usecase.TcImageCapture
import io.github.toyota32k.lib.camera.usecase.TcVideoCapture
import io.github.toyota32k.logger.UtLog
import io.github.toyota32k.secureCamera.ScDef.PHOTO_EXTENSION
import io.github.toyota32k.secureCamera.ScDef.PHOTO_PREFIX
import io.github.toyota32k.secureCamera.ScDef.VIDEO_EXTENSION
import io.github.toyota32k.secureCamera.ScDef.VIDEO_PREFIX
import io.github.toyota32k.secureCamera.compose.AppScreen
import io.github.toyota32k.secureCamera.db.MetaDB
import io.github.toyota32k.secureCamera.db.ScDB
import io.github.toyota32k.secureCamera.dialog.SettingDialog
import io.github.toyota32k.secureCamera.settings.Settings
import io.github.toyota32k.secureCamera.settings.SlotSettings
import io.github.toyota32k.secureCamera.utils.hideSystemBars
import io.github.toyota32k.secureCamera.utils.setSecureMode
import io.github.toyota32k.utils.gesture.Direction
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class CameraActivity : ComponentActivity(), ICameraGestureOwner {
    private val logger = UtLog("CAMERA")
    class CameraViewModel(application: Application) : AndroidViewModel(application) {
        val cameraManager: TcCameraManager by lazy { TcCameraManager.initialize(application) }
        val metaDb : ScDB = MetaDB[SlotSettings.currentSlotIndex]

        val frontCameraSelected = MutableStateFlow(true)
        val showControlPanel = MutableStateFlow(true)
//        val fullControlPanel = MutableStateFlow(true)
        val recordingState = MutableStateFlow(TcVideoCapture.RecordingState.NONE)

//        val expandPanelCommand = LiteCommand<Boolean> { fullControlPanel.value = it }
//        val showPanelCommand = LiteCommand<Boolean> { showControlPanel.value = it }


        private var mImageCapture: TcImageCapture? = null
        val imageCapture
            get() = mImageCapture ?: cameraManager.imageCaptureBuilder(TcFacing.ofFront(frontCameraSelected.value))
                .apply {
                    if(Settings.Camera.preferQuality) {
                        maximizeQuality()
                    } else {
                        zeroLag()
                    }
                    val aspect = Settings.Camera.aspect
                    if (aspect != TcAspect.Default) {
                        preferAspectRatio(aspect)
                    }
                    val resolution = Settings.Camera.resolution
                    if (resolution != SettingDialog.SettingViewModel.Resolution.HIGH) {
                        resolution(if(aspect == TcAspect.Ratio4_3) resolution.narrow else resolution.wide)
                    }
                }
                .build().apply { mImageCapture = this }

        // val videoCapture by lazy { TcVideoCapture.Builder().useFixedPoolExecutor().build() }

        // 一旦カメラに接続（bindToLifecycle）した VideoCapture は、unbindAll()しても、別のカメラに接続し直すと例外が出る。
        // > IllegalStateException: Surface was requested when the Recorder had been initialized with state IDLING
        // これを回避するため、カメラを切り替える場合は、TcVideoCapture を作り直すことにする。
        // つまり、録画中にカメラを切り替える操作は（システム的に）不可能。
        private var mVideoCapture: TcVideoCapture? = null
        val videoCapture: TcVideoCapture
            get() = mVideoCapture ?: cameraManager.videoCaptureBuilder(TcFacing.ofFront(frontCameraSelected.value))
                .useFixedPoolExecutor()
                .recordingStateFlow(recordingState)
                .apply {
                    val aspect = Settings.Camera.aspect
                    if (Settings.Camera.aspect!=TcAspect.Default) {
                        preferAspectRatio(aspect)
                    }
                    val resolution = Settings.Camera.resolution
                    if (resolution!=SettingDialog.SettingViewModel.Resolution.HIGH) {
                        limitResolution(resolution.video)
                    }
                }
                .build().apply { mVideoCapture = this }

        /**
         * VideoCaptureの再作成を予約。
         */
        fun resetCameraCaptureOnFlipCamera() {
            mVideoCapture?.dispose()
            mVideoCapture = null
            mImageCapture = null
        }

        override fun onCleared() {
            super.onCleared()
            videoCapture.dispose()
            metaDb.close()
        }

        val pictureTakingStatus = MutableStateFlow(false)
        fun takePicture(logger:UtLog) {
            viewModelScope.launch {
                pictureTakingStatus.value = true
                try {
                    val bitmap = imageCapture.takePicture() ?: return@launch
                    val file = newImageFile()
                    file.outputStream().use {
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 100, it)
                        it.flush()
                    }
                    metaDb.register(file.name)
                } catch(e:Throwable) {
                    logger.error(e)
                } finally {
                    delay(200)
                    pictureTakingStatus.value = false
                }
            }
        }

        private fun newVideoFile(): File {
            return metaDb.createVideoFile()
        }
        private fun newImageFile(): File {
            return metaDb.createPhotoFile()
        }

        @SuppressLint("MissingPermission")
        fun takeVideo() {
            val recording = when (recordingState.value) {
                TcVideoCapture.RecordingState.NONE -> {
                    val file = newVideoFile()
                    videoCapture.takeVideoInFile(file) {
                        CoroutineScope(Dispatchers.IO).launch {
                            delay(1000)
                            val len = file.length()
                            metaDb.register(file.name)
                            if(len != file.length()) {
                                metaDb.register(file.name)
                            }
                        }
                    }
                    true
                }
                TcVideoCapture.RecordingState.STARTED -> {
                    videoCapture.pause()
                    false
                }
                TcVideoCapture.RecordingState.PAUSING -> {
                    videoCapture.resume()
                    true
                }
            }
            if(recording && Settings.Camera.hidePanelOnStart) {
                // hidePanelOnStart == true の場合は、録画開始から５秒後にコントロールパネルを非表示にする
                viewModelScope.launch {
                    delay(5000)
                    if(recordingState.value == TcVideoCapture.RecordingState.STARTED) {
                        showControlPanel.value = false
                    }
                }
            }
        }
        fun finalizeVideo() {
            if(recordingState.value != TcVideoCapture.RecordingState.NONE) {
                videoCapture.stop()
            }
        }

        val exposureCompensationAvailable = MutableStateFlow(false)
        val exposureCompensationIndex = MutableStateFlow(0f)
        val showExposureSlider = MutableStateFlow(false)
        var exposureMin = 0f
        var exposureMax = 0f

        /** フォーカスを合わせた位置（PreviewView 内の座標）。合わせるたびに新しいインスタンスになる */
        class FocusPoint(val x: Float, val y: Float)
        val focusPoint = MutableStateFlow<FocusPoint?>(null)

        /** カメラの権限が与えられ、TcCameraManager の準備ができた */
        val cameraPrepared = MutableStateFlow(false)

        /**
         * カメラの権限を要求し、TcCameraManager を準備する。
         */
        fun prepareCamera(logger: UtLog) {
            if (cameraPrepared.value) return
            UtComposeTask.launch("CameraActivity.prepareCamera") {
                val permitted = requestPermissions {
                    add(Manifest.permission.CAMERA)
                    add(Manifest.permission.RECORD_AUDIO)
                }
                if (!permitted) return@launch
                cameraManager.prepare()

                logger.debug("Supported Qualities ------------------------------------")
                cameraManager.supportedQualityList(TcFacing.FRONT).forEach {
                    logger.debug("FRONT: $it")
                }
                cameraManager.supportedQualityList(TcFacing.BACK).forEach {
                    logger.debug("BACK: $it")
                }

                logger.debug("Supported Modes ------------------------------------")
                cameraManager.cameraExtensions.capabilitiesOf(TcFacing.FRONT).forEach {
                    logger.debug("FRONT: $it")
                }
                cameraManager.cameraExtensions.capabilitiesOf(TcFacing.BACK).forEach {
                    logger.debug("BACK: $it")
                }
                cameraPrepared.value = true
            }
        }
    }

    private val viewModel by viewModels<CameraViewModel>()
    private val cameraManager: TcCameraManager get() = viewModel.cameraManager
    private var currentCamera: TcCamera? = null
    private val cameraManipulator : TcCameraManipulator by lazy { TcCameraManipulator(this, TcCameraManipulator.FocusActionBy.Tap, rapidTap = true) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
            WindowManager.LayoutParams.FLAG_SECURE)
        window.hideSystemBars()

        // libCamera には PreviewView を渡す必要があるので、ここで作って Compose に埋め込む
        previewView = PreviewView(this)
        setContent {
            AppScreen {
                CameraScreen(viewModel, previewView, cameraActions)
            }
        }

        viewModel.prepareCamera(logger)
        lifecycleScope.launch {
            viewModel.cameraPrepared.first { it }
            startCamera(TcFacing.ofFront(viewModel.frontCameraSelected.value))
        }
    }

    private val cameraActions = object : CameraActions {
        override fun setTorch(on: Boolean) = cameraManager.torch.put(on)
        override fun takePicture() = viewModel.takePicture(logger)
        override fun takeVideo() = viewModel.takeVideo()
        override fun finalizeVideo() = viewModel.finalizeVideo()
        override fun toggleCamera() = this@CameraActivity.toggleCamera()
        override fun showExposureSlider() = this@CameraActivity.showExposureSlider()
        override fun setExposure(index: Float) = this@CameraActivity.setExposure(index)
    }

    private fun showExposureSlider() {
        val camera = currentCamera ?: return
        if(!viewModel.exposureCompensationAvailable.value) return
        viewModel.exposureMin = camera.exposureIndex.min.toFloat()
        viewModel.exposureMax = camera.exposureIndex.max.toFloat()
        setExposure(viewModel.exposureCompensationIndex.value)
        viewModel.showExposureSlider.value = true
    }

    private fun setExposure(index: Float) {
        val camera = currentCamera ?: return
        val value = index.coerceIn(viewModel.exposureMin, viewModel.exposureMax)
        viewModel.exposureCompensationIndex.value = value
        lifecycleScope.launch {
            camera.exposureIndex.setIndex(value.roundToInt())
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if(isFinishing) {
            cameraManager.unbind()
        }
    }

    private fun toggleCamera() {
        val current = currentCamera?.isFrontCamera ?: return
        changeCamera(!current)
    }

    private fun changeCamera(isFront:Boolean) {
        val camera = currentCamera ?: return
        if(camera.isFrontCamera!=isFront) {
            lifecycleScope.launch {
                startCamera(TcFacing.ofFront(isFront))
            }
        }
    }

    private fun startCamera(cameraFacing: TcFacing) {
        try {
            viewModel.resetCameraCaptureOnFlipCamera()
            cameraManager.requestHDR(cameraFacing, Settings.Camera.preferHDR)
            val modes = cameraManager.cameraExtensions.capabilitiesOf(cameraFacing).fold(StringBuffer()) { acc, mode->
                if(acc.isNotEmpty()) {
                    acc.append(",")
                }
                acc.append(mode.toString())
                acc
            }.insert(0,"capabilities = ").toString()
            logger.debug(modes)
            @ExperimentalZeroShutterLag // region UseCases
            currentCamera = cameraManager.createCamera(this) { builder->
                    builder
                    .selectCamera(cameraFacing)
                    .standardPreview(previewView)
                    .imageCapture(viewModel.imageCapture)
                    .videoCapture(viewModel.videoCapture)
                }
                .apply {
                    viewModel.exposureCompensationAvailable.value = exposureIndex.isSupported
                    cameraManipulator.attachCamera(this@CameraActivity, camera, previewView) {
                        onFlickVertical {
                            viewModel.showControlPanel.value = it.direction == Direction.Start
                        }
                        onFlickHorizontal {
                            viewModel.showControlPanel.value = it.direction == Direction.Start
                        }
                        onLongTap { window.setSecureMode() }
                        onFocusedAt {
                            logger.debug("onFocusedAt: (${it.x}, ${it.y})")
                            viewModel.focusPoint.value = CameraViewModel.FocusPoint(it.x, it.y)
                        }
                    }
                }
        } catch (e: Throwable) {
            logger.error(e)
        }
    }

    private fun execSelfieAction() {
        when(Settings.Camera.selfieAction) {
            Settings.Camera.TAP_PHOTO -> viewModel.takePicture(logger)
            Settings.Camera.TAP_VIDEO -> viewModel.takeVideo()
            else -> {}
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
            execSelfieAction()
            return true
        }
        return super.onKeyDown(keyCode, event)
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

interface CameraActions {
    fun setTorch(on: Boolean)
    fun takePicture()
    fun takeVideo()
    fun finalizeVideo()
    fun toggleCamera()
    fun showExposureSlider()
    fun setExposure(index: Float)
}

@Composable
private fun CameraScreen(viewModel: CameraActivity.CameraViewModel, previewView: PreviewView, actions: CameraActions) {
    val showControlPanel by viewModel.showControlPanel.collectAsState()
    val recordingState by viewModel.recordingState.collectAsState()
    val takingPicture by viewModel.pictureTakingStatus.collectAsState()
    val showExposure by viewModel.showExposureSlider.collectAsState()

    // カメラのプレビューは、カットアウトをあえて除けない
    BoxWithConstraints(Modifier.fillMaxSize().systemBarsPadding(), contentAlignment = Alignment.Center) {
        val aspect = remember { Settings.Camera.aspect }
        val previewModifier = when (aspect) {
            TcAspect.Ratio4_3 -> Modifier.size(fitAspect(maxWidth, maxHeight, 4, 3))
            TcAspect.Ratio16_9 -> Modifier.size(fitAspect(maxWidth, maxHeight, 16, 9))
            else -> Modifier.fillMaxSize()
        }
        Box(previewModifier) {
            AndroidView(
                factory = { previewView.apply { (parent as? ViewGroup)?.removeView(this) } },
                modifier = Modifier.fillMaxSize(),
            )
            FocusIndicator(viewModel)
        }

        if (takingPicture) {
            Icon(painterResource(R.drawable.ic_photo), null, Modifier.size(48.dp), tint = Color.White)
        }

        // コントロールパネルを隠して録画しているときの印
        if (!showControlPanel && recordingState == TcVideoCapture.RecordingState.STARTED) {
            Icon(painterResource(R.drawable.ic_video_stop), null, Modifier.align(Alignment.BottomEnd).padding(10.dp).size(15.dp), tint = Color.Unspecified)
        }

        // 露出パネルの外側をタップしたら閉じる
        if (showExposure) {
            Box(
                Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, indication = null) {
                    viewModel.showExposureSlider.value = false
                }
            )
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), horizontalAlignment = Alignment.End) {
            if (showExposure) {
                ExposurePanel(viewModel, actions)
            }
            if (showControlPanel) {
                ControlPanel(viewModel, actions, recordingState, Modifier.padding(end = 25.dp, bottom = 10.dp), !showExposure)
            } else if (showExposure) {
                Spacer(Modifier.height(66.dp))
            }
        }
    }
}

private fun fitAspect(maxWidth: Dp, maxHeight: Dp, longSideRatio: Int, shortSideRatio: Int): DpSize {
    val cw = maxHeight * longSideRatio / shortSideRatio
    val ch = maxWidth * shortSideRatio / longSideRatio
    return if (cw < maxWidth) DpSize(cw, maxHeight) else DpSize(maxWidth, ch)
}

/** フォーカスを合わせた位置に、3 秒間表示する */
@Composable
private fun FocusIndicator(viewModel: CameraActivity.CameraViewModel) {
    val point by viewModel.focusPoint.collectAsState()
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(point) {
        if (point == null) return@LaunchedEffect
        alpha.animateTo(1f, tween(300))
        delay(3000)
        alpha.animateTo(0f, tween(300))
        viewModel.focusPoint.value = null
    }
    val p = point ?: return
    Icon(
        painterResource(R.drawable.ic_focus), null,
        Modifier
            .offset { IntOffset((p.x - 30.dp.toPx()).roundToInt(), (p.y - 30.dp.toPx()).roundToInt()) }
            .size(60.dp)
            .graphicsLayer { this.alpha = alpha.value },
        tint = Color.White,
    )
}

@Composable
private fun ControlPanel(
    viewModel: CameraActivity.CameraViewModel,
    actions: CameraActions,
    recordingState: TcVideoCapture.RecordingState,
    modifier: Modifier,
    enabled: Boolean,
) {
    val torchOn by viewModel.cameraManager.torch.isTouchOn.collectAsState(false)
    val torchAvailable by viewModel.cameraManager.torch.isTorchAvailable.collectAsState(false)
    Row(modifier.background(MaterialTheme.colorScheme.surface.copy(alpha = 0.5f)).pointerInput(Unit) { detectTapGestures { } }.padding(4.dp)) {
        val torchModifier = Modifier.alpha(if (torchAvailable) 1f else 0.2f)
        if (torchOn) {
            PanelButton(R.drawable.ic_lamp_on, R.string.desc_lamp_on, torchModifier, Color.Unspecified, enabled && torchAvailable) { actions.setTorch(false) }
        } else {
            PanelButton(R.drawable.ic_lamp_off, R.string.desc_lamp_off, torchModifier, enabled = enabled && torchAvailable) { actions.setTorch(true) }
        }
        PanelButton(R.drawable.ic_brightness, R.string.desc_exposure, enabled = enabled, onClick = actions::showExposureSlider)
        PanelButton(R.drawable.ic_camera, R.string.desc_photo, enabled = enabled, onClick = actions::takePicture)
        when (recordingState) {
            TcVideoCapture.RecordingState.NONE -> {
                PanelButton(R.drawable.ic_video_rec, R.string.desc_video_rec, enabled = enabled, onClick = actions::takeVideo)
                PanelButton(R.drawable.ic_flip, R.string.desc_flip_camera, enabled = enabled, onClick = actions::toggleCamera)
            }
            TcVideoCapture.RecordingState.STARTED -> {
                PanelButton(R.drawable.ic_video_stop, R.string.desc_video_stop, tint = Color.Unspecified, enabled = enabled, onClick = actions::finalizeVideo)
                PanelButton(R.drawable.ic_video_pause, R.string.desc_video_pause, enabled = enabled, onClick = actions::takeVideo)
            }
            TcVideoCapture.RecordingState.PAUSING -> {
                PanelButton(R.drawable.ic_video_stop, R.string.desc_video_stop, tint = Color.Unspecified, enabled = enabled, onClick = actions::finalizeVideo)
                Box {
                    // 赤い円の上に、一時停止の印を重ねる
                    PanelButton(R.drawable.ic_video_resume, R.string.desc_video_resume, tint = Color.Unspecified, enabled = enabled, onClick = actions::takeVideo)
                    Icon(painterResource(R.drawable.ic_video_pause), null, Modifier.align(Alignment.Center).size(36.dp), tint = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

@Composable
private fun PanelButton(@DrawableRes icon: Int, @StringRes description: Int, modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.onSurface, enabled: Boolean = true, onClick: () -> Unit) {
    IconButton(onClick, modifier.size(48.dp), enabled = enabled) {
        Icon(painterResource(icon), stringResource(description).trim(), Modifier.size(36.dp), tint = tint)
    }
}

/** 露出補正 */
@Composable
private fun ExposurePanel(viewModel: CameraActivity.CameraViewModel, actions: CameraActions) {
    val index by viewModel.exposureCompensationIndex.collectAsState()
    val min = viewModel.exposureMin
    val max = viewModel.exposureMax
    Column(Modifier.fillMaxWidth().pointerInput(Unit) { detectTapGestures { } }.padding(horizontal = 48.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            index.roundToInt().toString(),
            Modifier.background(MaterialTheme.colorScheme.inverseSurface, CircleShape).padding(horizontal = 12.dp, vertical = 4.dp),
            color = MaterialTheme.colorScheme.inverseOnSurface,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilledIconButton({ actions.setExposure(index - 1f) }, Modifier.size(48.dp)) { Icon(painterResource(R.drawable.ic_minus), "-") }
            Slider(
                index, { if (it.roundToInt() != index.roundToInt()) actions.setExposure(it.roundToInt().toFloat()) },
                Modifier.weight(1f).padding(horizontal = 8.dp),
                valueRange = min..max,
            )
            FilledIconButton({ actions.setExposure(index + 1f) }, Modifier.size(48.dp)) { Icon(painterResource(R.drawable.ic_plus), "+") }
        }
    }
}
