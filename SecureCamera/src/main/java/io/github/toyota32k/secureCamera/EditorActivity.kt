package io.github.toyota32k.secureCamera

import android.app.Application
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.application
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import io.github.toyota32k.compose.dialog.UtComposeTask
import io.github.toyota32k.compose.dialog.showOkCancelMessageBox
import io.github.toyota32k.lib.media.editor.dialog.SliderPartition
import io.github.toyota32k.lib.media.editor.dialog.SliderPartitionDialog
import io.github.toyota32k.lib.media.editor.handler.save.GenericSaveFileHandler
import io.github.toyota32k.lib.media.editor.handler.save.ISourceToInputMediaFile
import io.github.toyota32k.lib.media.editor.handler.split.GenericSplitHandler
import io.github.toyota32k.lib.media.editor.model.IMediaSourceWithMutableChapterList
import io.github.toyota32k.lib.media.editor.model.IMultiOutputFileSelector
import io.github.toyota32k.lib.media.editor.model.IMultiSplitResult
import io.github.toyota32k.lib.media.editor.model.IOutputFileProvider
import io.github.toyota32k.lib.media.editor.model.ISaveResult
import io.github.toyota32k.lib.media.editor.model.IVideoSaveResult
import io.github.toyota32k.lib.media.editor.model.IVideoSourceInfo
import io.github.toyota32k.lib.media.editor.model.MaskCoreParams
import io.github.toyota32k.lib.media.editor.model.MediaEditorModel
import io.github.toyota32k.lib.media.editor.model.VideoSaveMode
import io.github.toyota32k.lib.media.editor.view.EditorPlayerView
import io.github.toyota32k.lib.media.editor.view.rememberEditorZoomState
import io.github.toyota32k.lib.player.model.IChapter
import io.github.toyota32k.lib.player.model.IMediaMetadataRetrieverSource
import io.github.toyota32k.lib.player.model.IMediaSource
import io.github.toyota32k.lib.player.model.IMediaSourcePreparer
import io.github.toyota32k.lib.player.model.IMutableChapterList
import io.github.toyota32k.lib.player.model.PlayerControllerModel
import io.github.toyota32k.lib.player.model.Range
import io.github.toyota32k.lib.player.model.VisibleAreaParams
import io.github.toyota32k.lib.player.model.chapter.MutableChapterList
import io.github.toyota32k.logger.UtLog
import io.github.toyota32k.media.lib.io.AndroidFile
import io.github.toyota32k.media.lib.io.HttpInputFile
import io.github.toyota32k.media.lib.io.IInputMediaFile
import io.github.toyota32k.media.lib.io.IOutputMediaFile
import io.github.toyota32k.media.lib.io.toAndroidFile
import io.github.toyota32k.media.lib.processor.Analyzer
import io.github.toyota32k.media.lib.report.Summary
import io.github.toyota32k.media.lib.types.RangeMs
import io.github.toyota32k.secureCamera.client.NetClient
import io.github.toyota32k.secureCamera.client.OkHttpInputFile
import io.github.toyota32k.secureCamera.client.auth.Authentication
import io.github.toyota32k.secureCamera.compose.AppScreen
import io.github.toyota32k.secureCamera.compose.SafeGuard
import io.github.toyota32k.secureCamera.db.ItemEx
import io.github.toyota32k.secureCamera.db.MetaDB
import io.github.toyota32k.secureCamera.dialog.DetailMessageDialog
import io.github.toyota32k.secureCamera.dialog.PasswordDialog
import io.github.toyota32k.secureCamera.dialog.ReportTextDialog
import io.github.toyota32k.secureCamera.settings.Settings
import io.github.toyota32k.secureCamera.settings.SlotSettings
import io.github.toyota32k.secureCamera.utils.FileUtil.safeDeleteFile
import io.github.toyota32k.secureCamera.utils.hideSystemBars
import io.github.toyota32k.secureCamera.utils.setSecureMode
import io.github.toyota32k.utils.TimeSpan
import io.github.toyota32k.utils.android.RefBitmap
import io.github.toyota32k.utils.android.UtJavaFile
import java.io.File
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class EditorActivity : ComponentActivity() {
    class EditorViewModel(application: Application) : AndroidViewModel(application), ISourceToInputMediaFile {
        val metaDb = MetaDB[SlotSettings.currentSlotIndex]
        val okhttpDataSource = OkHttpDataSource.Factory(NetClient.motherClient)
        val mediaDataSourceFactory = DefaultDataSource.Factory(application, okhttpDataSource)
        val editorModel = MediaEditorModel.Builder(application, viewModelScope) {
            supportChapter()
            dataSourceFactory(mediaDataSourceFactory)
            customOkHttpClient(NetClient.motherClient)
            supportSnapshot(this@EditorViewModel::onSnapshot)
            enableRotateLeft()
            enableRotateRight()
            enableSeekSmall(0,0, 100)       // frame seek (ca. 1/30 sec)
            enableSeekMedium(-1, -1, 100)   // seek by key-frame (ca. 1 sec)
            enableSeekLarge(5000, 10000, 100)
            enableSliderLock(true)
            counterInMs()
            snapshotSource(PlayerControllerModel.SnapshotSource.CAPTURE_PLAYER, selectable = true)
            supportMagnifySlider { orgModel, duration->
                val sp = SliderPartitionDialog.show(SliderPartition.fromModel(orgModel, duration))
                if (sp==null) orgModel else sp.toModel()
            }
            itemErrorRecoveringHandler(::recoverItemError)
        }
        .supportChapterEditor()
        .supportCrop()
        .setSaveFileHandler( GenericSaveFileHandler(application, true, sourceToInputMediaFile = this))
        .supportSplit(GenericSplitHandler(application, true, sourceToInputMediaFile = this))
        .setOutputFileProvider(FileProvider())
        .setOutputFileSelector(FileSelector())
        .enableBuiltInMagnifySlider()
        .build()

        private suspend fun recoverItemError(e:Throwable, item: IMediaSource): IMediaSource? {
            val cause = e.cause ?: return null
            if (cause is HttpDataSource.InvalidResponseCodeException) {
                if (cause.responseCode == 401) {
                    return item
                }
            }
            return null
        }

        private fun stringInKb(size: Long): String {
            return if (size<0) "uav" else String.format(Locale.US, "%,d KB", size / 1000L)
        }

        private class InputMediaFileCache {
            private var cachedInputFile: OkHttpInputFile? = null
            private var currentUri:String? = null

            private fun createOkHttpMediaFile(context:Context, uri:String): OkHttpInputFile {
                return cachedInputFile ?: OkHttpInputFile(context, uri).apply {
                    addRef()
                    cachedInputFile = this
                }
            }

            fun release() {
                synchronized(this) {
                    cachedInputFile?.release()
                    cachedInputFile = null
                    currentUri = null
                }
            }

            fun get(context:Context, uri:String): IInputMediaFile {
                if (uri != currentUri) {
                    release()
                }
                currentUri = uri
                return uri.toUri().run {
                    when (scheme?.lowercase()) {
                        "http", "https" -> createOkHttpMediaFile(context, uri)
                        else -> toAndroidFile(context)
                    }
                }
            }
        }
        private val inputMediaFileCache = InputMediaFileCache()

        fun getInputMediaFile(uri:String): IInputMediaFile {
            return inputMediaFileCache.get(application, uri)
        }

        // ISourceToInputMediaFile impl
        override fun toInputMediaFile(source: IMediaSource): IInputMediaFile {
            return getInputMediaFile(source.uri)
        }

        fun safeOverwrite(srcFile: File, dstFile:File):Boolean {
            if (!dstFile.exists()) {
                // 出力ファイルが存在しなければ、単なるリネームでok
                return try {
                    srcFile.renameTo(dstFile)
                    true
                } catch(e: Throwable) {
                    logger.error(e, "cannot overwrite by rename")
                    false
                }
            }
            // dstをバックアップ
            val bakFile = File(application.cacheDir ?: throw java.lang.IllegalStateException("no cacheDir"), "tc-backup").apply { safeDeleteFile(this) }
            try {
                dstFile.renameTo(bakFile)
            } catch (e:Throwable) {
                logger.error(e, "cannot backup")
                return false
            }
            safeDeleteFile(dstFile) // すでに存在しないはずだが念のため

            // src を dstにリネーム
            try {
                srcFile.renameTo(dstFile)
                return true
            } catch(e:Throwable) {
                logger.error(e, "cannot rename")
                try {
                    // リネームに失敗したらコピーも試す
                    srcFile.copyTo(dstFile)
                    return true
                } catch (e:Throwable) {
                    // リネームもコピーも失敗したら、backup ファイルから復元する。
                    logger.error(e, "cannot copy")
                    bakFile.renameTo(dstFile)
                    return false
                }
            } finally {
                safeDeleteFile(bakFile)
            }
        }

        val finishEditing = MutableStateFlow<ItemEx?>(null)

        enum class LoadingState { LOADING, READY, FAILED }
        /** 編集対象の読み込み状態 */
        val loadingState = MutableStateFlow(LoadingState.LOADING)
        private var loadingStarted = false

        /** 編集対象を読み込む（Activity が作り直されても、読み込むのは 1 回だけ） */
        fun load(name: String?) {
            if (loadingStarted) return
            loadingStarted = true
            viewModelScope.launch {
                loadingState.value = try {
                    if (name != null && loadEditingParams(name)) LoadingState.READY else LoadingState.FAILED
                } catch (e: Throwable) {
                    logger.error(e)
                    LoadingState.FAILED
                }
            }
        }

        private fun clearDirty() {
            editorModel.chapterEditorHandler.clearDirty()
        }

        private suspend fun replaceVideoFile(outFile: UtJavaFile, replacingItem:ItemEx, newChapterList:List<IChapter>) {
            val targetFile = metaDb.fileOf(replacingItem)
            val newFile = outFile.path
            if (safeOverwrite(newFile, targetFile)) {
                // onPause で、saveChapterされないようダーティフラグをクリアしておく
                clearDirty()

                // DBを更新
                finishEditing.value = metaDb.updateFile(replacingItem, newChapterList)
                logger.debug("overwritten.")
            } else {
                logger.error("cannot overwrite")
            }
        }

        private suspend fun addVideoFileAt(pos:Long, headTime:Long, outFile: UtJavaFile, newChapterList:List<IChapter>) {
            val date = headTime + pos
            val file = metaDb.createVideoFile(Date(date))
            safeOverwrite(outFile.path, file)
            val newItem = metaDb.register(file.name)!!
            metaDb.setChaptersFor(newItem, newChapterList)

        }

        suspend fun onVideoSaved(result:ISaveResult) {
            if (!result.succeeded) return
            withContext(Dispatchers.IO) {
                savingLock.withLock {
                    val result = result as IVideoSaveResult
                    val outFile = (result.outputFile as AndroidFile).utFile as UtJavaFile
                    val soughtMap = result.convertResult.soughtMap
                        ?: throw IllegalStateException("no sought map")
                    val newChapterList =
                        editorModel.chapterEditorHandler.correctChapterList(soughtMap)
                    try {
                        val replacingItem = targetItem ?: throw IllegalStateException("no target")
                        val headTime = replacingItem.creationDate

                        // 確認ダイアログ
                        val srcLen = result.convertResult.report?.input?.size ?: -1
                        val dstLen = result.convertResult.report?.output?.size ?: -1
                        if (DetailMessageDialog.showMessage(
                                "Completed.",
                                "${stringInKb(srcLen)} → ${stringInKb(dstLen)}",
                                result.convertResult.report?.toString() ?: "no information",
                                outFile.path,
                                newChapterList
                            )
                        ) {
                            val sourceInfo = result.sourceInfo as IVideoSourceInfo
                            if (sourceInfo.saveMode == VideoSaveMode.ALL) {
                                // 全体を保存した場合は、リプレース
                                replaceVideoFile(outFile, replacingItem, newChapterList)
                            } else {
                                // 一部を抽出した場合は、新規追加
                                val pos = sourceInfo.trimmingRanges.firstOrNull()?.startMs ?: 0L
                                addVideoFileAt(pos, headTime, outFile, newChapterList)
                            }
                        }
                    } finally {
                        outFile.safeDelete()
                    }
                }
            }
        }

        suspend fun onVideoSplit(result:IMultiSplitResult, files:MutableMap<AndroidFile,Long>) {
            withContext(Dispatchers.IO) {
                savingLock.withLock {
                    val count = result.results.size
                    try {
                        val replacingItem = targetItem ?: throw IllegalStateException("no target")
                        val headTime = replacingItem.creationDate
                        if (result.succeeded && UtComposeTask.awaitResult("splittingMessageTask") {
                                showOkCancelMessageBox(
                                    "Split File",
                                    "Split into $count files.\nAre you sure to replace these files?"
                                )
                            }) {
                            var firstItem: ItemEx? = null
                            for (i in 0 until count) {
                                val r = result.results[i]
                                val output = (r.outputFile as AndroidFile).utFile as UtJavaFile
                                val (name, file) = if (i == 0) {
                                    // 先頭は上書き
                                    replacingItem.name to metaDb.fileOf(replacingItem)
                                } else {
                                    val pos = files[r.outputFile]
                                        ?: throw IllegalStateException("no position")
                                    val date = headTime + pos
                                    val file = metaDb.createVideoFile(Date(date))
                                    file.name to file
                                }
                                safeOverwrite(output.path, file)
                                val soughtMap =
                                    r.soughtMap ?: throw IllegalStateException("no sought map")
                                val newChapterList =
                                    editorModel.chapterEditorHandler.correctChapterList(soughtMap)

                                if (firstItem == null) {
                                    // 先頭アイテムはリプレース
                                    firstItem = metaDb.updateFile(replacingItem, newChapterList)
                                } else {
                                    val newItem = metaDb.register(name)!!
                                    metaDb.setChaptersFor(newItem, newChapterList)
                                }
                            }
                            // onPause で、saveChapterされないようダーティフラグをクリアしておく
                            clearDirty()
                            // 先頭itemを選択した状態でエディタを終了
                            finishEditing.value = firstItem
                        }
                    } catch(e: Throwable) {
                        logger.error(e)
                    } finally {
                        for (f in files.keys) {
                            f.safeDelete()
                        }
                    }
                }
            }
        }

        val playerControllerModel get() = editorModel.playerControllerModel
        val playerModel get() = playerControllerModel.playerModel
        val videoSource:VideoSource? get() = playerModel.currentSource.value as? VideoSource
        val targetItem:ItemEx? get() = videoSource?.item
//        val targetFile:File? get() = targetItem?.run { metaDb.fileOf(this) }
//        val targetUri:String? get() = videoSource?.uri
        private inner class FileProvider: IOutputFileProvider {
            override suspend fun getOutputFile(
                mimeType: String,
                inputFile: IInputMediaFile
            ): AndroidFile {
                return File(application.cacheDir ?: throw java.lang.IllegalStateException("no cacheDir"), "tc-output").toAndroidFile()
            }

            override suspend fun finalize(result: ISaveResult): ISaveResult {
                onVideoSaved(result)
                return result
            }
        }


        private inner class FileSelector: IMultiOutputFileSelector {
            val files = mutableMapOf<AndroidFile,Long>()
            override suspend fun initialize(trimmedRangeMsList: List<RangeMs>): Boolean = true

            override suspend fun selectOutputFile(
                index: Int,
                positionMs: Long
            ): IOutputMediaFile {
                return File(application.cacheDir ?: throw java.lang.IllegalStateException("no cacheDir"), "tc-split${index}").toAndroidFile().apply {
                    files[this] = positionMs
                }
            }

            override suspend fun finalize(result: IMultiSplitResult) {
                onVideoSplit(result, files)
            }
        }

        fun setSource(item: ItemEx, chapters:List<IChapter>) {
            inputMediaFileCache.release()
            playerModel.setSource(VideoSource(item))
        }

        // region Editing Params
        var prevCropParams: VisibleAreaParams = VisibleAreaParams.IDENTITY
        var savingLock = Mutex()

        fun saveEditingParams() {
            logger.debug()
            val source = videoSource ?: return
            val chapters = editorModel.chapterEditorHandler.getChapterList().chapters
            val crop = editorModel.cropHandler.maskViewModel.getParams()
            CoroutineScope(Dispatchers.IO).launch {
                internalSaveEditingParams(source, chapters, crop)   // viewModel.playerControllerModel.close()でviewModel.videoSourceがクリアされるので、そのまえに保存する。
            }
        }

        // vodeoSource
        // editorModel.chapterEditorHandler.getChapterList().chapters
        private suspend fun internalSaveEditingParams(source: VideoSource, chapters:List<IChapter>, crop: MaskCoreParams) {
            if (!savingLock.tryLock()) return
            try {
//                val source = videoSource  ?: return    // 動画コンバート成功後にcurrentSourceはリセットされるが、Chapterは保存済みのはず。
                val target = source.item.data
                if (editorModel.chapterEditorHandler.isDirty) {
                    val chapterList = chapters.run {
                        // 先頭の不要なチャプターは削除する
                        if (size == 1 && this[0].run { position == 0L && !skip && label.isEmpty() }) {
                            emptyList()
                        } else {
                            this
                        }
                    }
                    metaDb.setChaptersFor(target, chapterList)
                    editorModel.chapterEditorHandler.clearDirty()
                }

//                val crop = editorModel.cropHandler.maskViewModel.getParams()
                if (crop != prevCropParams) {
                    prevCropParams = crop
                    metaDb.saveCropParams(target.name, crop)
                }
            } catch(e:Throwable) {
                logger.error(e)
            } finally {
                savingLock.unlock()
            }
        }

        suspend fun loadEditingParams(name:String):Boolean {
            return savingLock.withLock {
                val item = metaDb.itemExOf(name) ?: throw IllegalStateException("no item")
                val chapters = metaDb.getChaptersFor(item.data)
                if (item.cloud.loadFromCloud) {
                    if (Authentication.authAndMessage() == null) return@withLock false
                }
                setSource(item, chapters)
                val crop = metaDb.loadCropParams(name)
                prevCropParams = crop
                editorModel.cropHandler.maskViewModel.setParams(crop)
                true
            }
        }
        // endregion

//        private val resetableInputFile: UtLazyResetableValue<IInputMediaFile> = UtLazyResetableValue {
//            if(targetItem.cloud.isFileInLocal) {
//                targetFile.toAndroidFile()
//            } else {
//                HttpInputFile(application, OkHttpStreamSource(metaDb.urlOf(targetItem))).apply {
//                    addRef()
//                }
//            }
//        }
//
//        private fun resetInputFile() {
//            resetableInputFile.reset {
//                if(it is HttpInputFile) {
//                    it.release()
//                }
//            }
//        }

        val playingBeforeBlocked = MutableStateFlow(false)
        val blocking = MutableStateFlow(false)

        private fun onSnapshot(pos:Long, bitmap: RefBitmap) {
            val source = (playerModel.currentSource.value as? VideoSource)?.item ?: return
//            if(!source.cloud.isFileInLocal) return
            // bitmap は誰も参照を保持していないことがあるので、保存が終わるまで参照を保持する
            bitmap.addRef()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    PlayerActivity.PlayerViewModel.saveSnapshot(metaDb, source.data, pos, bitmap)
                } catch (e: Throwable) {
                    logger.error(e)
                } finally {
                    bitmap.release()
                }
            }
        }

        override fun onCleared() {
            super.onCleared()
            logger.debug()
            inputMediaFileCache.release()
            playerControllerModel.close()
            HttpInputFile.deleteAllTempFile(getApplication())
        }

        inner class VideoSource(val item: ItemEx) : IMediaSourceWithMutableChapterList, IMediaMetadataRetrieverSource, IMediaSourcePreparer {
            override val name:String
                get() = item.name
//            private val file: File = item.file
            override val id: String
                get() = name
            override val uri: String
                get() = metaDb.urlOf(item) { Authentication.currentHost }
            override val trimming: Range = Range.empty
            override val type: String
                get() = name.substringAfterLast(".", "")
            override var startPosition = AtomicLong()
            val chapterList: IMutableChapterList = MutableChapterList(item.chapterList ?: emptyList())
            override suspend fun getChapterList(): IMutableChapterList {
                return chapterList
            }

            override suspend fun <T> withMediaMetadataRetriever(fn:suspend (MediaMetadataRetriever) -> T): T {
                return getInputMediaFile(uri).openMetadataRetriever().useObj {
                    fn(it)
                }
            }

            // region IMediaSourcePreparer
            override suspend fun onSourceLoading(): Boolean {
                if (item.cloud.loadFromCloud) {
                    if (Authentication.authAndMessage()==null) return false
                }
                return true
            }

            override suspend fun onSourceLoaded() {
                // nothing to do.
            }
            // endregion
        }

        companion object {
            val logger = UtLog("VM", EditorActivity.logger)
        }
    }

    private val viewModel by viewModels<EditorViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        logger.debug()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON  // スリープしない
              or WindowManager.LayoutParams.FLAG_SECURE)         // タスクマネージャに表示させない、キャプチャー禁止
        window.hideSystemBars()

        setContent {
            AppScreen {
                BackHandler { setResultAndFinish(updated = false) }
                EditorScreen(viewModel) { window.setSecureMode() }
            }
        }

        viewModel.load(intent.extras?.getString(KEY_FILE_NAME))
        lifecycleScope.launch {
            viewModel.loadingState.first { it == EditorViewModel.LoadingState.FAILED }
            setResultAndFinish(updated = false)
        }
        lifecycleScope.launch {
            val item = viewModel.finishEditing.filterNotNull().first()
            setResultAndFinish(updated = true, item)
        }
    }

    private fun setResultAndFinish(updated:Boolean, item:ItemEx?=null) {
        setResult(if(updated) RESULT_OK else RESULT_CANCELED, Intent().apply {
            putExtra(KEY_FILE_NAME, (item?:viewModel.targetItem)?.name ?: this@EditorActivity.intent.extras?.getString(KEY_FILE_NAME) ?: "")
        })
        finish()
    }

    private fun formatTime(time:Long, duration:Long) : String {
        val v = TimeSpan(time/1000)
        val t = TimeSpan(duration/1000)
        return when {
            t.hours>0 -> v.formatH()
            t.minutes>0 -> v.formatM()
            else -> v.formatS()
        }
    }

//    private fun IProgress.format():String {
//        val remaining = if(remainingTime>0) {
//            val r = TimeSpan(remainingTime)
//            when {
//                r.hours>0 -> r.formatH()
//                r.minutes>0 -> r.formatM()
//                else -> "${remainingTime/1000}\""
//            }
//        } else null
//
//        fun formatPercent(permillage:Int):String {
//            return "${permillage/10}.${permillage%10} %"
//        }
//        return if(remaining!=null) {
//            "${formatPercent(permillage)} (${formatTime(current, total)}/${formatTime(total,total)}) -- $remaining left."
//        } else "${formatPercent(permillage)} (${formatTime(current, total)}/${formatTime(total,total)})"
//    }

    private fun sourceVideoProperties(uri:String): Summary {
        val inFile = viewModel.getInputMediaFile(uri)
        return Analyzer.analyze(inFile)
    }
    private fun showVideoProperties():Boolean {
        val videoSource = viewModel.videoSource?: return false
        ReportTextDialog.show(videoSource.name, sourceVideoProperties(videoSource.uri).toString())
        return true
    }

    private var periodicalSaveJob: Job? = null
    private var passwordCanceller: PasswordDialog.IPasswordCanceller? = null

    override fun onPause() {
        logger.debug()
        super.onPause()
        passwordCanceller?.cancel()
        passwordCanceller = null
        periodicalSaveJob?.cancel()
        viewModel.playingBeforeBlocked.value = viewModel.playerControllerModel.playerModel.isPlaying.value
        viewModel.blocking.value = true
        viewModel.playerControllerModel.playerModel.pause()
        // 編集状態を保存
        viewModel.saveEditingParams()
        if(isFinishing) {
            EditorViewModel.logger.debug("finishing")
//            viewModel.playerControllerModel.close() // ViewModel#onCleared()でクローズされるので不要かも？
        }
    }

    override fun onResume() {
        logger.debug()
        super.onResume()
        if(viewModel.blocking.value) {
            lifecycleScope.launch {
                passwordCanceller?.cancel()
                passwordCanceller = PasswordDialog.createCanceller()
                if(PasswordDialog.checkPassword("Editor", passwordCanceller, SlotSettings.currentSlotIndex)) {
                    viewModel.blocking.value = false
                    if(viewModel.playingBeforeBlocked.value) {
                        viewModel.playingBeforeBlocked.value = false
                        viewModel.playerControllerModel.playerModel.play()
                    }
                } else {
                    logger.error("Incorrect Password")
                    setResultAndFinish(updated = false)
                }
                passwordCanceller = null
            }
        }
        periodicalSaveJob = lifecycleScope.launch {
            while (isActive) {
                delay(30.seconds)
                viewModel.saveEditingParams()
            }
        }
    }

    override fun onDestroy() {
        logger.debug()
        super.onDestroy()
    }

    class Contract:ActivityResultContract<String,String?>() {
        override fun createIntent(context: Context, input: String): Intent {
            return Intent(context.applicationContext, EditorActivity::class.java).apply { putExtra(KEY_FILE_NAME, input) }
        }

        override fun parseResult(resultCode: Int, intent: Intent?): String? {
            return if(resultCode == RESULT_OK) intent?.getStringExtra(KEY_FILE_NAME) else null
        }
    }

    companion object {
        const val KEY_FILE_NAME = "video_source"
        val logger = UtLog("Editor", null, this::class.java)
    }
}

@Composable
private fun EditorScreen(viewModel: EditorActivity.EditorViewModel, onLongPress: () -> Unit) {
    val editorModel = viewModel.editorModel
    val zoomState = rememberEditorZoomState()
    val cropping by editorModel.cropHandler.isCroppingNow.collectAsState(false)
    val blocking by viewModel.blocking.collectAsState()
    val loadingState by viewModel.loadingState.collectAsState()
    LaunchedEffect(cropping) {
        // 切り抜きは、全体を表示して行う
        if (cropping) zoomState.reset()
    }
    Box(Modifier.fillMaxSize()) {
        if (loadingState == EditorActivity.EditorViewModel.LoadingState.READY) {
            EditorPlayerView(
                editorModel,
                Modifier.fillMaxSize().systemBarsPadding(), // カットアウトはあえて除けない
                zoomState = zoomState,
                playerBackground = MaterialTheme.colorScheme.surfaceBright,
                panelBackground = MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),
                panelContentColor = MaterialTheme.colorScheme.tertiary,
                editorButtonColor = MaterialTheme.colorScheme.tertiary,
                controlPanelPadding = PaddingValues(start = 15.dp, end = 15.dp, bottom = 10.dp),
                onTap = { editorModel.playerModel.togglePlay() },
                onDoubleTap = { zoomState.reset() },
                onLongPress = { onLongPress() },
            )
        }
        if (blocking || loadingState != EditorActivity.EditorViewModel.LoadingState.READY) {
            SafeGuard()
        }
    }
}
