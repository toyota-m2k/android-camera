package io.github.toyota32k.secureCamera.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import io.github.toyota32k.compose.dialog.UtComposeDialog
import io.github.toyota32k.compose.dialog.UtComposeTask
import io.github.toyota32k.compose.dialog.UtComposeTaskViewModel
import io.github.toyota32k.lib.media.editor.dialog.VideoPreviewDialog
import io.github.toyota32k.lib.player.model.IChapter
import io.github.toyota32k.secureCamera.R
import io.github.toyota32k.secureCamera.compose.LabeledCheckbox
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File

/**
 * 同じダイアログが Crop&Clip にもあるが、accept/rejectではなく、
 * ファイルに保存した後、それをプロジェクトとして開き直すか、何もしないかの分岐用に使っている。
 * 単純なダイアログだし、ボタン構成が違うので共通化するより、それぞれで持った方が有利と判断。
 */
class DetailMessageDialog(private val viewModel: DetailMessageViewModel) : UtComposeDialog() {
    class DetailMessageViewModel : UtComposeTaskViewModel() {
        var label = ""
        var message = ""
        var detailMessage = ""
        val showDetailMessage = MutableStateFlow(false)
        lateinit var inputFile: File
        var chapters: List<IChapter>? = null

        fun play() {
            launchSubTask {
                VideoPreviewDialog.show(inputFile.toUri().toString(), "preview", chapters) { builder ->
                    builder.enableSeekSmall(0,0)    // step by frame
                    builder.enableSeekMedium(1000, 1000)
                }
            }
        }
    }

    init {
        gravityOption = GravityOption.CENTER
        widthOption = WidthOption.LIMIT(400)
        heightOption = HeightOption.AUTO_SCROLL
        leftButtonType = ButtonType.custom(R.string.reject, positive=false)
        rightButtonType = ButtonType.custom(R.string.accept, positive=true)
        optionButtonType = ButtonType.custom("Play", positive=true)
        optionButtonWithAccent = true
        cancellable = false
        noHeader = true
    }

    override fun onOptionButtonTapped() {
        viewModel.play()    // 閉じない
    }

    @Composable
    override fun Content() {
        val showDetail by viewModel.showDetailMessage.collectAsState()
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(viewModel.label)
            Text(viewModel.message)
            LabeledCheckbox(stringResource(R.string.show_detail), showDetail, { viewModel.showDetailMessage.value = it })
            if (showDetail) {
                Text(viewModel.detailMessage)
            }
        }
    }

    companion object {
        suspend fun showMessage(label:String, message:String, detailMessage:String, inputFile:File, chapters: List<IChapter>?):Boolean {
            return UtComposeTask.awaitResult(DetailMessageDialog::class.java.name) {
                val vm = createViewModel<DetailMessageViewModel>().also {
                    it.label = label
                    it.message = message
                    it.detailMessage = detailMessage
                    it.inputFile = inputFile
                    it.chapters = chapters
                }
                showDialog(DetailMessageDialog(vm)).status.ok
            }
        }
    }
}
