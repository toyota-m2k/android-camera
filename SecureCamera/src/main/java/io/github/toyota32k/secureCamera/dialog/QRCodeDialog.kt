package io.github.toyota32k.secureCamera.dialog

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.zxing.BarcodeFormat
import com.google.zxing.client.android.Intents
import com.journeyapps.barcodescanner.BarcodeCallback
import com.journeyapps.barcodescanner.BarcodeResult
import com.journeyapps.barcodescanner.DecoratedBarcodeView
import com.journeyapps.barcodescanner.DefaultDecoderFactory
import com.journeyapps.barcodescanner.camera.CenterCropStrategy
import io.github.toyota32k.compose.dialog.UtComposeDialog
import io.github.toyota32k.compose.dialog.UtComposeTaskViewModel
import io.github.toyota32k.secureCamera.R
import io.github.toyota32k.secureCamera.SCApplication
import io.github.toyota32k.secureCamera.utils.awaitTaskCatching
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * QR コードを読み取るダイアログ（Compose 版）
 */
class QRCodeDialog(title: String) : UtComposeDialog() {
    companion object {
        fun hasCamera(context:Context):Boolean {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            return cm.cameraIdList.isNotEmpty()
        }

        /**
         * QR コードを読み取って、その文字列を返す。キャンセルされたら（またはエラーなら）null。
         * @param preCheck 読み取った文字列を受け付けるか（false なら読み取りを続ける）
         */
        suspend fun show(title:String?, prompt:String?, preCheck:(String)->Boolean):String? {
            return awaitTaskCatching("PairingTask", null) {
                val vm = createViewModel<QRCodeViewModel>()
                if (prompt != null) vm.promptMessage = prompt
                vm.preCheck = preCheck
                val dlg = showDialog(QRCodeDialog(title ?: "QR Code"))
                if (dlg.status.positive) vm.resultText else null
            }
        }
    }

    class QRCodeViewModel : UtComposeTaskViewModel(), BarcodeCallback {
        var promptMessage:String = "Hold your camera on QR code."
        val decodedText = MutableStateFlow("")
        var preCheck: ((String)->Boolean)? = null
        /** 受け付ける文字列を読み取ったら true になる */
        val completed = MutableStateFlow(false)

        private val cameraManager get() = SCApplication.instance.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val numberOfCameras: Int get() = cameraManager.cameraIdList.size

        private val initialCameraIndex: Int
            get() {
                val count = numberOfCameras
                if (count == 0) return -1
                if (count == 1) return 0
                val cameraIdList = cameraManager.cameraIdList
                for ((index, cameraId) in cameraIdList.withIndex()) {
                    val characteristics = cameraManager.getCameraCharacteristics(cameraId)
                    val facing = characteristics.get(CameraCharacteristics.LENS_FACING)
                    if (facing == CameraCharacteristics.LENS_FACING_BACK) {
                        return index
                    }
                }
                return 0 // 見つからなければ0番目を返す
            }

        /**
         * 使用中のカメラ（初期状態は背面カメラ）
         */
        var currentCameraIndex:Int = -1
            get() {
                if(field !in 0..<numberOfCameras) {
                    field = initialCameraIndex
                }
                return field
            }
            private set

        fun nextCameraIndex():Int {
            currentCameraIndex++
            if (currentCameraIndex>=numberOfCameras) {
                currentCameraIndex = 0
            }
            return currentCameraIndex
        }

        var resultText:String? = null
            private set

        override fun barcodeResult(result: BarcodeResult?) {
            if (resultText!=null) return
            val tx = result?.text
            if(tx.isNullOrBlank()) return
            decodedText.value = tx
            if (preCheck?.invoke(tx) ?: true) {
                resultText = tx
                completed.value = true
            }
        }
    }

    init {
        this.title = title
        rightButtonType = ButtonType.CANCEL
        widthOption = WidthOption.FULL
        heightOption = HeightOption.FULL
        cancellable = true
    }

    private enum class ScanType(val code: Int) {
        @Suppress("unused") Straight(0),
        @Suppress("unused") Inverted(1),
        Mixed(2)
    }

    @Composable
    override fun Content() {
        val vm = viewModel<QRCodeViewModel>()
        val decodedText by vm.decodedText.collectAsState()
        val completed by vm.completed.collectAsState()
        var scanner by remember { mutableStateOf<DecoratedBarcodeView?>(null) }

        LaunchedEffect(completed) {
            if (completed) onPositive()
        }

        // 画面の pause / resume に合わせてカメラを止める・再開する
        val lifecycleOwner = LocalLifecycleOwner.current
        DisposableEffect(lifecycleOwner, scanner) {
            val view = scanner
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_PAUSE -> view?.pause()
                    Lifecycle.Event.ON_RESUME -> view?.resume()
                    else -> {}
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
            }
        }

        Box(Modifier.fillMaxSize()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    DecoratedBarcodeView(context).apply {
                        val intent = Intent().apply {
                            putExtra(Intents.Scan.PROMPT_MESSAGE, vm.promptMessage)
                            putExtra(Intents.Scan.CHARACTER_SET, "UTF-8")
                            putExtra(Intents.Scan.SCAN_TYPE, ScanType.Mixed.code)
                            putExtra(Intents.Scan.CAMERA_ID, vm.currentCameraIndex)
                        }
                        barcodeView.setPreviewScalingStrategy(CenterCropStrategy())
                        barcodeView.decoderFactory = DefaultDecoderFactory(listOf(BarcodeFormat.QR_CODE))
                        initializeFromIntent(intent)
                        decodeContinuous(vm)
                        resume()
                        scanner = this
                    }
                },
                onRelease = { it.pauseAndWait() },
            )
            if (vm.numberOfCameras > 1) {
                IconButton(
                    onClick = {
                        scanner?.apply {
                            pauseAndWait()
                            barcodeView.cameraSettings.requestedCameraId = vm.nextCameraIndex()
                            decodeContinuous(vm)
                            resume()
                        }
                    },
                    modifier = Modifier.align(Alignment.TopEnd),
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = MaterialTheme.colorScheme.onSurface,
                        contentColor = MaterialTheme.colorScheme.surface,
                    ),
                ) {
                    Icon(painterResource(R.drawable.ic_flip_camera), contentDescription = stringResource(R.string.flip_camera))
                }
            }
            if (decodedText.isNotBlank()) {
                Text(
                    decodedText,
                    maxLines = 5,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.onSurface)
                        .padding(4.dp),
                )
            }
        }
    }
}
