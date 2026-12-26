package io.github.toyota32k.secureCamera.dialog

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.toyota32k.compose.dialog.UtComposeDialog
import io.github.toyota32k.compose.dialog.UtComposeTask
import io.github.toyota32k.lib.media.editor.model.AspectMode
import io.github.toyota32k.lib.media.editor.model.CropMaskViewModel
import io.github.toyota32k.lib.media.editor.model.MaskCoreParams
import io.github.toyota32k.lib.media.editor.model.RealTimeBitmapScaler
import io.github.toyota32k.lib.media.editor.view.BitmapResolutionSlider
import io.github.toyota32k.lib.media.editor.view.CropMaskDefaults
import io.github.toyota32k.lib.media.editor.view.CropMaskView
import io.github.toyota32k.lib.media.editor.view.RefBitmapImage
import io.github.toyota32k.secureCamera.R
import io.github.toyota32k.utils.Disposer
import io.github.toyota32k.utils.android.RefBitmap
import io.github.toyota32k.utils.android.RefBitmapFlow
import io.github.toyota32k.utils.android.RefBitmapHolder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import java.io.Closeable
import android.util.Size as AndroidSize

/**
 * スナップショット・写真の切り抜きと解像度の変更
 */
class SnapshotDialog(private val viewModel: SnapshotViewModel) : UtComposeDialog() {
    class SnapshotViewModel : ViewModel() {
        companion object {
            // 前回の縦横比と、記憶した切り抜き範囲（アプリの実行中だけ保持する）
            private var previousAspectMode = AspectMode.FREE
            private var memorizedCoreParams: MaskCoreParams? = null
        }

        val bitmapScaler = RealTimeBitmapScaler()
        val deflating = MutableStateFlow(false)
        val croppedBitmapFlow = RefBitmapFlow(null)
        val trimmingNow = MutableStateFlow(false)
        val maskViewModel = CropMaskViewModel().apply { aspectMode.value = previousAspectMode }
        val memory = MutableStateFlow(memorizedCoreParams)

        private val croppedSize =
            combine(trimmingNow, croppedBitmapFlow, maskViewModel.cropFlows.cropWidth, maskViewModel.cropFlows.cropHeight) { trimmingNow, cropped, w, h ->
                if (trimmingNow) {
                    "$w x $h"
                } else {
                    cropped?.sizeText()
                }
            }

        val sizeText: Flow<String> = combine(croppedSize, bitmapScaler.bitmap) { cropped, baseBitmap ->
            val base = baseBitmap?.sizeText() ?: ""
            if (cropped != null) "$cropped  ($base)" else base
        }

        // recycle された後に流れてくることがあるので、例外を投げないようにする
        private fun RefBitmap.sizeText(): String? = bitmapOrNull?.let { "${it.width} x ${it.height}" }

        private val disposer = Disposer()

        fun setup(bitmap: RefBitmap, maskParams: MaskCoreParams?): SnapshotViewModel {
            bitmapScaler.setSource(bitmap)
            if (maskParams!=null) {
                maskViewModel.setParams(maskParams)
            }
            bitmapScaler.bitmap.onEach { ref ->
                ref?.bitmapOrNull?.let { maskViewModel.updateCropFlow(AndroidSize(it.width, it.height)) }
            }.launchIn(viewModelScope)
            disposer.register(bitmapScaler.observeResolution(viewModelScope), bitmapScaler, croppedBitmapFlow)
            return this
        }

        fun pushMemory() {
            previousAspectMode = maskViewModel.aspectMode.value
            val p = maskViewModel.getParams()
            memorizedCoreParams = p
            memory.value = p
        }

        fun applyMemory() {
            memory.value?.let { maskViewModel.setParams(it) }
        }

        fun startTrimming() {
            deflating.value = false
            croppedBitmapFlow.value = null
            trimmingNow.value = true
        }

        fun crop() {
            // 全体が選択されているときは、元の画像と同じ RefBitmap が返る
            croppedBitmapFlow.value = bitmapScaler.bitmap.value?.let { maskViewModel.cropBitmap(it) }
            trimmingNow.value = false
        }

        fun cancelTrimming() {
            trimmingNow.value = false
        }

        var result: CropResult? = null
        class CropResult(
            bitmap: RefBitmap?,
            var maskParams: MaskCoreParams?
        ): Closeable {
            var bitmap: RefBitmap? by RefBitmapHolder(bitmap)
            override fun close() {
                bitmap = null
            }
        }

        fun fix() {
            previousAspectMode = maskViewModel.aspectMode.value
            result = CropResult(
                bitmap = croppedBitmapFlow.value ?: bitmapScaler.bitmap.value,
                maskParams = maskViewModel.getParams()
            )
        }

        override fun onCleared() {
            super.onCleared()
            disposer.dispose()
        }
    }

    init {
        cancellable = false
        heightOption = HeightOption.FULL
        widthOption = WidthOption.FULL
        noHeader = true
        updateButtons()
    }

    private fun updateButtons() {
        if (viewModel.trimmingNow.value) {
            optionButtonType = null
            leftButtonType = ButtonType.custom(R.string.cancel, positive = false)
            rightButtonType = ButtonType.custom(R.string.crop, positive = true)
        } else {
            optionButtonType = ButtonType.custom(R.string.crop, positive = false)
            leftButtonType = ButtonType.custom(R.string.reject, positive = false)
            rightButtonType = ButtonType.custom(R.string.accept, positive = true)
        }
    }

    override fun onOptionButtonTapped() {
        viewModel.startTrimming()
        updateButtons()
    }

    override fun onNegative() {
        if (viewModel.trimmingNow.value) {
            viewModel.cancelTrimming()
            updateButtons()
        } else {
            super.onNegative()
        }
    }

    override fun onPositive() {
        if (viewModel.trimmingNow.value) {
            viewModel.crop()
            updateButtons()
        } else if (!status.finished) {
            viewModel.fix()
            super.onPositive()
        }
    }

    @Composable
    override fun Content() {
        val bitmap by viewModel.bitmapScaler.bitmap.collectAsState()
        val cropped by viewModel.croppedBitmapFlow.collectAsState()
        val trimming by viewModel.trimmingNow.collectAsState()
        val deflating by viewModel.deflating.collectAsState()
        val sizeText by viewModel.sizeText.collectAsState("")
        Box(Modifier.fillMaxSize()) {
            BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val raw = bitmap?.bitmapOrNull ?: return@BoxWithConstraints
                // 切り抜き枠のハンドルのための余白を除いた領域に、画像を最大表示する
                val margin = CropMaskDefaults.handleRadius * 2
                val w = maxWidth - margin
                val h = maxHeight - margin
                val scale = minOf(w.value / raw.width, h.value / raw.height)
                Box(Modifier.size((raw.width * scale).dp + margin, (raw.height * scale).dp + margin)) {
                    if (cropped != null) {
                        RefBitmapImage(cropped, null, Modifier.fillMaxSize(), ContentScale.Fit)
                    } else {
                        RefBitmapImage(bitmap, null, Modifier.fillMaxSize().padding(CropMaskDefaults.handleRadius), ContentScale.FillBounds)
                    }
                    if (trimming) {
                        CropMaskView(viewModel.maskViewModel, Modifier.fillMaxSize())
                    }
                }
            }
            Text(sizeText, Modifier.align(Alignment.BottomStart).background(Color(0x80000000)).padding(4.dp), color = Color.White)
            Column(Modifier.align(Alignment.TopEnd), horizontalAlignment = Alignment.End) {
                Row(Modifier.background(MaterialTheme.colorScheme.onPrimary), verticalAlignment = Alignment.CenterVertically) {
                    if (trimming) {
                        AspectMenu()
                        val memory by viewModel.memory.collectAsState()
                        ToolButton(R.drawable.ic_memory_plus, "Memorize the crop area") { viewModel.pushMemory() }
                        ToolButton(R.drawable.ic_memory, "Restore the memorized crop area", enabled = memory != null) { viewModel.applyMemory() }
                        ToolButton(R.drawable.ic_full, "Reset the crop area") { viewModel.maskViewModel.resetCrop() }
                    }
                    ToolButton(R.drawable.ic_deflate, "Change resolution") { viewModel.deflating.value = !deflating }
                }
                if (deflating) {
                    BitmapResolutionSlider(viewModel.bitmapScaler, Modifier.width(300.dp))
                }
            }
        }
    }

    @Composable
    private fun ToolButton(@DrawableRes icon: Int, description: String, enabled: Boolean = true, onClick: () -> Unit) {
        IconButton(onClick, Modifier.size(48.dp).alpha(if (enabled) 1f else 0.4f), enabled = enabled) {
            Icon(painterResource(icon), description, tint = MaterialTheme.colorScheme.primary)
        }
    }

    @Composable
    private fun AspectMenu() {
        val aspect by viewModel.maskViewModel.aspectMode.collectAsState()
        var expanded by remember { mutableStateOf(false) }
        Box {
            TextButton({ expanded = true }, Modifier.width(60.dp)) { Text(aspect.label, maxLines = 1) }
            DropdownMenu(expanded, { expanded = false }) {
                listOf(AspectMode.FREE, AspectMode.ASPECT_4_3, AspectMode.ASPECT_16_9).forEach {
                    DropdownMenuItem({ Text(it.label) }, {
                        expanded = false
                        viewModel.maskViewModel.aspectMode.value = it
                    })
                }
            }
        }
    }

    companion object {
        /**
         * @return 編集結果。使い終わったら close() すること。キャンセルなら null
         */
        suspend fun showBitmap(source: RefBitmap, maskParams: MaskCoreParams?=null): SnapshotViewModel.CropResult? {
            return UtComposeTask.awaitResult("SnapshotDialog") {
                val vm = createViewModel<SnapshotViewModel>().setup(source, maskParams)
                if (showDialog(SnapshotDialog(vm)).status.ok) {
                    vm.result
                } else {
                    null
                }
            }
        }
    }
}
