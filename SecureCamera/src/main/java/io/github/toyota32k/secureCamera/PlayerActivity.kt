package io.github.toyota32k.secureCamera

import android.app.Application
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.os.Bundle
import android.util.Size
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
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
import io.github.toyota32k.compose.dialog.UtComposeTaskManager
import io.github.toyota32k.compose.dialog.showConfirmMessageBox
import io.github.toyota32k.lib.media.editor.dialog.SliderPartition
import io.github.toyota32k.lib.media.editor.dialog.SliderPartitionDialog
import io.github.toyota32k.lib.media.editor.model.ChapterEditorHandler
import io.github.toyota32k.lib.media.editor.model.MaskCoreParams
import io.github.toyota32k.lib.player.TpLib
import io.github.toyota32k.lib.player.compose.PlayerZoomState
import io.github.toyota32k.lib.player.compose.VideoPlayer
import io.github.toyota32k.lib.player.model.BitmapInfo
import io.github.toyota32k.lib.player.model.IChapter
import io.github.toyota32k.lib.player.model.IChapterList
import io.github.toyota32k.lib.player.model.IMediaFeed
import io.github.toyota32k.lib.player.model.IMediaMetadataRetrieverSource
import io.github.toyota32k.lib.player.model.IMediaSource
import io.github.toyota32k.lib.player.model.IMediaSourcePreparer
import io.github.toyota32k.lib.player.model.IMediaSourceWithChapter
import io.github.toyota32k.lib.player.model.PhotoSizeOption
import io.github.toyota32k.lib.player.model.PlayerControllerModel
import io.github.toyota32k.lib.player.model.Range
import io.github.toyota32k.lib.player.model.Rotation
import io.github.toyota32k.lib.player.model.StandardPhotoLoader
import io.github.toyota32k.lib.player.model.VisibleAreaParams
import io.github.toyota32k.lib.player.model.VisibleAreaParams.Companion.IDENTITY
import io.github.toyota32k.lib.player.model.addChapter
import io.github.toyota32k.lib.player.model.chapter.ChapterEditor
import io.github.toyota32k.lib.player.model.chapter.ChapterList
import io.github.toyota32k.lib.player.model.chapter.MutableChapterList
import io.github.toyota32k.logger.UtLog
import io.github.toyota32k.media.lib.io.HttpInputFile
import io.github.toyota32k.media.lib.io.IInputMediaFile
import io.github.toyota32k.media.lib.io.toAndroidFile
import io.github.toyota32k.media.lib.processor.Analyzer
import io.github.toyota32k.media.lib.processor.ConcatOptions
import io.github.toyota32k.media.lib.processor.Processor
import io.github.toyota32k.media.lib.processor.StrategyAdjuster
import io.github.toyota32k.media.lib.strategy.PresetAudioStrategies
import io.github.toyota32k.media.lib.types.RangeMs
import io.github.toyota32k.secureCamera.client.NetClient
import io.github.toyota32k.secureCamera.client.OkHttpInputFile
import io.github.toyota32k.secureCamera.client.TcClient
import io.github.toyota32k.secureCamera.client.auth.Authentication
import io.github.toyota32k.secureCamera.compose.AppScreen
import io.github.toyota32k.secureCamera.compose.SafeGuard
import io.github.toyota32k.secureCamera.compose.ToggleGroup
import io.github.toyota32k.secureCamera.db.DBChange
import io.github.toyota32k.secureCamera.db.ItemEx
import io.github.toyota32k.secureCamera.db.MetaDB
import io.github.toyota32k.secureCamera.db.MetaData
import io.github.toyota32k.secureCamera.db.ScDB
import io.github.toyota32k.secureCamera.dialog.ItemDialog
import io.github.toyota32k.secureCamera.dialog.ItemList
import io.github.toyota32k.secureCamera.dialog.MergeVideoDialog
import io.github.toyota32k.secureCamera.dialog.PasswordDialog
import io.github.toyota32k.secureCamera.dialog.PlayListOptionsDialog
import io.github.toyota32k.secureCamera.dialog.SettingDialog
import io.github.toyota32k.secureCamera.dialog.SnapshotDialog
import io.github.toyota32k.secureCamera.dialog.scrollToShow
import io.github.toyota32k.secureCamera.settings.Settings
import io.github.toyota32k.secureCamera.settings.SlotSettings
import io.github.toyota32k.secureCamera.utils.DPDate
import io.github.toyota32k.secureCamera.utils.FileUtil
import io.github.toyota32k.secureCamera.utils.FileUtil.safeDelete
import io.github.toyota32k.secureCamera.utils.hideSystemBars
import io.github.toyota32k.secureCamera.utils.setSecureMode
import io.github.toyota32k.utils.UtSorter
import io.github.toyota32k.utils.android.FitMode
import io.github.toyota32k.utils.android.RefBitmap
import io.github.toyota32k.utils.android.RefBitmap.Companion.toRef
import io.github.toyota32k.utils.android.RefBitmapHolder
import io.github.toyota32k.utils.android.UtFitter
import io.github.toyota32k.utils.gesture.Direction
import java.io.File
import java.io.IOException
import java.util.Date
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

class PlayerActivity : ComponentActivity() {
    companion object {
        val logger = UtLog("PlayerActivity")
    }
    enum class ListMode(val key:Int) {
        ALL(0),
        PHOTO(2),
        VIDEO(1)
        ;
        companion object {
            fun valueOf(name:String?):ListMode {
                if(name==null) return ListMode.ALL
                return try {
                    java.lang.Enum.valueOf(ListMode::class.java, name)
                } catch (_:Throwable) {
                    ListMode.ALL
                }
            }
            fun fromKey(key:Int, def:ListMode=ALL): ListMode {
                return entries.find { it.key == key } ?: def
            }
        }
    }

    data class SortOptions(val key:Key,val order:Order,) {
        constructor(src: SortOptions, key: Key = src.key, order: Order = src.order) : this(
            key,
            order
        )
        // region Types

        enum class Key(val v:Int) {
            Date(0),
            Size(1),
            ;
            companion object {
                fun fromValue(v:Int, def:Key = Date):Key {
                    return entries.find { it.v == v } ?: def
                }
            }
        }

        enum class Order(val v:Boolean, val eff:Int) {
            Ascend(false, 1),
            Descend(true, -1),
            ;
            companion object {
                fun fromValue(v: Boolean, def:Order = Ascend):Order {
                    return entries.find { it.v == v } ?: def
                }
            }
        }

        // endregion

        // sort
        fun compare(a: ItemEx, b: ItemEx): Int {
            return when (key) {
                Key.Date -> a.creationDate.compareTo(b.creationDate)
                Key.Size -> a.size.compareTo(b.size)
            } * order.eff
        }

        companion object {
            val initial = SortOptions(
                key = Key.fromValue(Settings.PlayListSetting.sortKey),
                order = Order.fromValue(Settings.PlayListSetting.sortOrder),
            )
        }
    }

    data class FilterOptions(
        val enableStartDate:Boolean,
        val startDate:DPDate,
        val enableEndDate:Boolean,
        val endDate:DPDate,
        val enableRatingFilter:Boolean,
        val ratingFlags:Int,
        val enableMarkFilter:Boolean,
        val markFlags:Int,
        val offline:Boolean,
        val unbackedUp:Boolean,
        )
    {

        // filter
        fun filter(item: ItemEx):Boolean {
            if (unbackedUp) {
                if (item.cloud.isFileInCloud) return false
            }
            if (offline) {
                if (!item.cloud.isFileInLocal) return false
            }
            if (enableRatingFilter && ratingFlags!=0) {
                if ((item.rating.flag and ratingFlags) == 0) return false
            }
            if (enableMarkFilter && markFlags!=0) {
                if ((item.mark.flag and markFlags) == 0) return false
            }
            val dpDate = item.dpDate
            if(enableStartDate && startDate.isValid && dpDate<startDate) return false
            if(enableEndDate && endDate.isValid && dpDate>endDate) return false
            return true
        }

        companion object {
            val initial = FilterOptions(
                enableStartDate = Settings.PlayListSetting.enableStartDate,
                startDate = Settings.PlayListSetting.startDate,
                enableEndDate = Settings.PlayListSetting.enableEndDate,
                endDate = Settings.PlayListSetting.endDate,
                enableRatingFilter = Settings.PlayListSetting.enableRatingFilter,
                ratingFlags = Settings.PlayListSetting.ratingFlags,
                enableMarkFilter = Settings.PlayListSetting.enableMarkFilter,
                markFlags = Settings.PlayListSetting.markFlags,
                offline = Settings.PlayListSetting.onlyOfflineItems,
                unbackedUp = Settings.PlayListSetting.onlyUnBackedUpItems
            )
        }
    }

    class PlayerViewModel(application: Application): AndroidViewModel(application) {
        companion object {
//            const val KEY_CURRENT_ITEM = "CurrentItem"
            var maskParams: MaskCoreParams? = null

            suspend fun saveSnapshot(db:ScDB, item: MetaData, pos:Long, snapshot: RefBitmap):MetaData? {
                return RefBitmapHolder(snapshot).use { bitmapHolder ->
                val resolution = Settings.Player.snapshotResolution
                if (resolution!=SettingDialog.SettingViewModel.Resolution.HIGH) {
                    // 必要に応じて解像度を落とす
                    val longSide = max(snapshot.width, snapshot.height)
                    val shortSide = min(snapshot.width, snapshot.height)
                    val ratio = longSide.toFloat() / shortSide.toFloat()
                    val reqSize = if (ratio>1.4) {
                        // 19:6
                        resolution.wide.size
                    } else {
                        // 4:3
                        resolution.narrow.size
                    }
                    if (longSide>reqSize.width || shortSide>reqSize.height) {
                        val result = UtFitter(FitMode.Inside, reqSize).fit(longSide, shortSide).result
                        val size = if (snapshot.width > snapshot.height) {
                            result.asSize
                        } else {
                            Size(result.height.roundToInt(), result.width.roundToInt())
                        }
                        bitmapHolder.set(snapshot.scale(size.width, size.height))
                    }
                }
                    val result = SnapshotDialog.showBitmap(bitmapHolder.get(), maskParams = maskParams) ?: return null
                    result.use {
                        maskParams = it.maskParams
                        val ref = it.bitmap ?: return null
                        withContext(Dispatchers.IO) {
                    ref.use { bitmap ->
                        var file: File? = null
                        try {
                            val orgDate = item.date
                            val date = Date(orgDate + pos)
                            file = db.createPhotoFile(date)
                            file.outputStream().use {
                                bitmap.compress(Bitmap.CompressFormat.JPEG, 100, it)
                                it.flush()
                            }
                            db.register(file.name)
                        } catch (e: Throwable) {
                            TpLib.logger.error(e)
                            file?.safeDelete()
                            null
                        }
                    }
                        }
                    }
                }
            }
        }
        val metaDb = MetaDB[SlotSettings.currentSlotIndex]

        val playlist = Playlist()
        // ExoPlayer の HTTP/HTTPS 取得を NetClient と同じ OkHttpClient 経由にする。
        // これで自己署名 BooTube への HTTPS リクエストが NetClient の TrustManager で
        // 検証され、`Trust anchor not found` を回避できる。
        val okhttpDataSource = OkHttpDataSource.Factory(NetClient.motherClient)
        val mediaDataSourceFactory = DefaultDataSource.Factory(application, okhttpDataSource)
        val playerControllerModel = PlayerControllerModel.Builder(application, viewModelScope)
            .dataSourceFactory(mediaDataSourceFactory)
            .customOkHttpClient(NetClient.motherClient)
            .supportFullscreen()
            .supportPlaylist(playlist,autoPlay = false,continuousPlay = false)
            .supportChapter(hideChapterViewIfEmpty = true)
            .supportSnapshot(::onSnapshot)
            .snapshotSource(PlayerControllerModel.SnapshotSource.CAPTURE_PLAYER, selectable = true)
            .supportMagnifySlider { orgModel, duration->
                val sp = SliderPartitionDialog.show(SliderPartition.fromModel(orgModel, duration))
                if (sp==null) orgModel else sp.toModel()
            }
            .enableRotateRight()
            .enableRotateLeft()
            .enableSeekMedium(Settings.Player.spanOfSkipBackward, Settings.Player.spanOfSkipForward, 100)
            .enablePhotoViewer(Duration.INFINITE, photoSizeOption = PhotoSizeOption.LimitByScreen)
//            .customPhotoLoader(object: IPhotoLoader {
//                override suspend fun loadBitmap(src: IMediaSource): IBitmapInfo? {
//                    val source = src as? MediaSource ?: return null
//                    if(source.item.cloud.loadFromCloud) {
//                        val bmp = TcClient.getPhoto(metaDb, source.item)?.toRef()
//                        if (bmp==null) {
//                            return BitmapInfo.asError
//                        } else {
//                            return BitmapInfo.withBitmap(bmp)
//                        }
//                    } else {
//                        // file の sha1 hash を cacheヒントとして使う場合はこちら
////                        return BitmapInfo.useGlide(src.uri)
//                        // file のタイムスタンプをヒントとして使う場合はこちら
//                        return BitmapInfo.useGlideWithCustomHint(src.item.date)
//                    }
//                }
//            })
            .customPhotoLoader(StandardPhotoLoader { src->
                // 認証＋SSLを使うためのカスタムPhotoLoaderを設定
                // httpStreamProvider のカスタマイズだけでイケる気もするが。。。
                val source = src as? MediaSource ?: return@StandardPhotoLoader null
                if(source.item.cloud.loadFromCloud) {
                    val bmp = TcClient.getPhoto(metaDb, source.item)?.toRef()
                    if (bmp==null) {
                        BitmapInfo.asError
                    } else {
                        BitmapInfo.withBitmap(bmp)
                    }
                } else {
                    // file の sha1 hash を cacheヒントとして使う場合はこちら
//                        return BitmapInfo.useGlide(src.uri)
                    // file のタイムスタンプをヒントとして使う場合はこちら
                    BitmapInfo.useGlideWithCustomHint(src.item.date)
                }
            })
            .supportFullscreen()
            .itemErrorRecoveringHandler(::recoverItemError)
            .build()
        /** 値が変わるたびに、選択中のアイテムが見えるように一覧をスクロールする */
        val ensureVisibleRequest = MutableStateFlow(0)
        private fun ensureVisible() {
            ensureVisibleRequest.value++
        }

        /** 動画・写真の拡大とスクロール */
        val zoomState = PlayerZoomState()

        fun showPlaylistOptions() {
            viewModelScope.launch {
                data class MinMax(var min:DPDate,var max:DPDate)
                val list = metaDb.listEx(ListMode.ALL)
                val current = playlist.currentItem.value?.dpDate ?: DPDate.Today
                val mm = MinMax(current,current)
                list.fold(mm) { acc, item->
                    val dp = item.dpDate
                    if(dp<acc.min) {
                        acc.min = dp
                    }
                    if(dp>acc.max) {
                        acc.max = dp
                    }
                    acc
                }
                PlayListOptionsDialog.show(this@PlayerViewModel,mm.min, mm.max)
                allowDelete.value = Settings.PlayListSetting.allowDelete
            }
        }
        fun gotoTop() {
            val item = playlist.itemList.value.firstOrNull() ?: return
            if (playlist.currentItem.value != item) {
                playlist.currentItem.value = item
            }
        }
        fun gotoBottom() {
            val item = playlist.itemList.value.lastOrNull() ?: return
            if (playlist.currentItem.value != item) {
                playlist.currentItem.value = item
            }
        }

        val blockingAt = MutableStateFlow(System.currentTimeMillis())              // 画面ロックした時刻
        val playingBeforeBlocked = MutableStateFlow(false)  // 画面ロックされる前に再生中だった --> unlock時に再生を再開する。
        val allowDelete = MutableStateFlow(Settings.PlayListSetting.allowDelete)
        val listMode = MutableStateFlow<ListMode>(Settings.PlayListSetting.listMode)

        inner class MediaSource(val item: ItemEx) : IMediaSourceWithChapter, IMediaMetadataRetrieverSource, IMediaSourcePreparer {
            override val name:String
                get() = item.name
            override val id: String
                get() = name
            override val uri: String
                get() = metaDb.urlOf(item)
            override val trimming: Range = Range.empty
            override val type: String
                get() = name.substringAfterLast(".", "")
            override var startPosition = AtomicLong()
            override suspend fun getChapterList(): IChapterList {
                return if(item.chapterList!=null) ChapterList(item.chapterList.toMutableList()) else IChapterList.Empty
            }

            override suspend fun <T> withMediaMetadataRetriever(fn: suspend (MediaMetadataRetriever) -> T): T {
                val inFile = if(item.cloud.isFileInLocal) {
                    metaDb.fileOf(item).toAndroidFile()
                } else {
                    OkHttpInputFile(SCApplication.instance, metaDb.urlOf(item))
                }
                return inFile.openMetadataRetriever().useObj {
                    fn (it)
                }
            }

            /**
             * Playlist から選択されたメディアをプレーヤーにセットする直前に呼ばれる。
             * 認証して、
             */
            override suspend fun onSourceLoading(): Boolean {
                if (item.cloud.loadFromCloud) {
                    if (Authentication.authAndMessage()==null) return false
                }
                return true
            }

            override suspend fun onSourceLoaded() {}
        }

        inner class Playlist : IMediaFeed {
            private val sortedItems = mutableListOf<ItemEx>()   // 変更したら publish() を呼ぶこと
            val itemList = MutableStateFlow<List<ItemEx>>(emptyList())
            val currentItem = MutableStateFlow<ItemEx?>(null)
            private fun publish() {
                itemList.value = sortedItems.toList()
            }

            private var photoSelection:ItemEx? = null
            private var videoSelection:ItemEx? = null

            // region Sort/Filter

            private var mSortOptions:SortOptions = SortOptions.initial
            val sortOptions: SortOptions get() = mSortOptions
            suspend fun updateSortOptions(
                sortOptions: SortOptions
            ) {
                if (sortOptions!=mSortOptions) {
                    mSortOptions = sortOptions
                    updateList()
                }
            }

            private val sorter = UtSorter(sortedItems, actionOnDuplicate = UtSorter.ActionOnDuplicate.REPLACE ) { a,b->
                mSortOptions.compare(a,b)
            }

            private var mFilterOptions:FilterOptions = FilterOptions.initial
            val filterOptions:FilterOptions get() = mFilterOptions
            suspend fun updateFilterOptions(filterOptions: FilterOptions) {
                if (filterOptions!=mFilterOptions) {
                    mFilterOptions = filterOptions
                    updateList()
                }
            }

            fun filter(item: ItemEx):Boolean {
                if (!when(listMode.value) {
                    ListMode.ALL-> true
                    ListMode.VIDEO-> item.isVideo
                    ListMode.PHOTO-> item.isPhoto
                }) return false
                return mFilterOptions.filter(item)
            }

            suspend fun updateOptions(sortOptions: SortOptions, filterOptions: FilterOptions) {
                var modified = false
                if (sortOptions!=mSortOptions) {
                    mSortOptions = sortOptions
                    modified = true
                }
                if (filterOptions!=mFilterOptions) {
                    mFilterOptions = filterOptions
                    modified = true
                }
                if (modified) {
                    updateList()
                }
            }

            suspend fun updateList(showEmptyWarning:Boolean=false) {
                val current = currentSource.value as MediaSource?
                val listMode = listMode.value
                val rawList = metaDb.listEx(listMode)
                val newList = rawList.filter {
                    filter(it)
                }
                sorter.replace(newList)
                publish()

                val item = when (listMode) {
                    ListMode.ALL->  current?.item
                    ListMode.VIDEO -> videoSelection
                    ListMode.PHOTO -> photoSelection
                }
                currentItem.value = item
                ensureVisible()

                if (showEmptyWarning && newList.isEmpty() && rawList.isNotEmpty()) {
                    UtComposeTask.launch("emptyWarning") {
                        showConfirmMessageBox( null, "Filters cause empty list.")
                    }
                }
            }

            /** 選択中のアイテムを読み込み直す（プレーヤーが止まっている間に選択されたアイテムは、読み込まれていないため） */
            fun reloadCurrent() {
                currentItem.value?.let { currentSource.value = MediaSource(it) }
            }
            // endregion

            // region IMediaFeed implementation

            override val currentSource = MutableStateFlow<IMediaSource?>(null)
            override val hasNext = MutableStateFlow(false)
            override val hasPrevious = MutableStateFlow(false)
            override fun next() {
                val itemList = itemList.value
                if(itemList.isEmpty()) return
                val current = currentItem.value
                val item = if(current!=null) {
                    itemList[(itemList.indexOf(current)+1).coerceIn(0, itemList.size-1)]
                } else itemList.first()
                if (currentItem.value != item) {
                    currentItem.value = item
                }
            }

            override fun previous() {
                val itemList = itemList.value
                if(itemList.isEmpty()) return
                val current = currentItem.value
                val item = if(current!=null) {
                    itemList[(itemList.indexOf(current)-1).coerceIn(0, itemList.size-1)]
                } else itemList.last()
                if (currentItem.value != item) {
                    currentItem.value = item
                }
            }

            // endregion

            // region Add/Remove/Replace

            fun addItem(item:ItemEx) {
                if (filter(item)) {
                    sorter.add(item)
                    publish()
                    currentItem.value = item
                }
            }
            fun addItemNotSelect(item:ItemEx) {
                if (filter(item)) {
                    sorter.add(item)
                    publish()
                }
            }

            fun removeItem(itemId:Int) {
                if (sortedItems.removeAll { it.id == itemId }) {
                    publish()
                }
            }

            fun replaceItem(item:ItemEx) {
                val index = sortedItems.indexOfFirst { it.id == item.id }
                if (index>=0) {
                    sortedItems[index] = item
                    publish()
                    if (currentItem.value==null || currentItem.value?.id == item.id) {
                        currentItem.value = item
                    }
                } else {
                    addItem(item)
                }
            }

            fun updateCurrentPhoto(photoBitmap: RefBitmap) {
                // 保存が終わる前に呼び出し元が release() しても recycle() されないよう、launch する前に参照を確保する
                photoBitmap.addRef()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val item = currentItem.value ?: return@launch
                        currentItem.value = null
                        val file = metaDb.fileOf(item)
                        file.outputStream().use {
                            photoBitmap.bitmap.compress(Bitmap.CompressFormat.JPEG, 100, it)
                            it.flush()
                        }
                        metaDb.updateFile(item, null)
                    } finally {
                        photoBitmap.release()
                    }
                }
            }
            // endregion

            // region Delete/Undo

            /** 一覧から外したが、まだ削除していない（取り消せる）アイテム */
            inner class PendingDeletion(val item: ItemEx, private val index: Int) {
                fun commit() {
                    logger.debug("deleted $item")
                    viewModelScope.launch {
                        try {
                            metaDb.deleteFile(item)
                        } catch (e: Throwable) {
                            logger.error(e)
                        }
                    }
                }

                fun rollback() {
                    if (sortedItems.none { it.id == item.id }) {
                        sortedItems.add(index.coerceIn(0, sortedItems.size), item)
                        publish()
                    }
                    currentItem.value = item
                }
            }
            val pendingDeletion = MutableStateFlow<PendingDeletion?>(null)

            /** 一覧から外す。実際の削除は、取り消しの受付が終わってから（PendingDeletion.commit）行う。 */
            fun deleteItem(item: ItemEx) {
                val index = sortedItems.indexOfFirst { it.id == item.id }
                if (index < 0) return
                if (item.id == currentItem.value?.id) {
                    currentItem.value = null
                }
                sortedItems.removeAt(index)
                publish()
                pendingDeletion.value = PendingDeletion(item, index)
            }

            // endregion

            init {
                currentItem.onEach { item->
                    val itemList = itemList.value
                    val index = if(item!=null) itemList.indexOfFirst { it.id == item.id } else -1
                    val item = if (index>=0) item else null
                    if(item!=null) {
                        playerControllerModel.playerModel.rotate(Rotation.NONE)
                        if(item.isVideo) {
                            videoSelection = item
                        } else if (item.isPhoto) {
                            photoSelection = item
                        }
                        currentSource.value = MediaSource(item)
                        hasPrevious.value = index>0
                        hasNext.value = index<itemList.size-1
                        ensureVisible()
                    } else {
                        currentSource.value = null
                        hasNext.value = false
                        hasPrevious.value = false
                    }
                }.launchIn(viewModelScope)

            }
        }

        private suspend fun recoverItemError(e:Throwable, item: IMediaSource): IMediaSource? {
            val cause = e.cause ?: return null
            if (cause is HttpDataSource.InvalidResponseCodeException) {
                if (cause.responseCode == 401) {
                    return item
                }
            }
            return null
        }

        /**
         * bitmap は誰も参照を保持していないことがあるので、使い終わるまで参照を保持する。
         */
        private fun onSnapshot(pos:Long, bitmap: RefBitmap) {
            val source = playlist.currentItem.value ?: return
            if (source.isPhoto) {
                editPhoto(bitmap)
                return
            }
            bitmap.addRef()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val newMetaData = saveSnapshot(metaDb, source.data, pos, bitmap) ?: return@launch
                    val newItem = ItemEx(newMetaData,metaDb.slotIndex.index,null)
                    withContext(Dispatchers.Main) {
                        playlist.addItemNotSelect(newItem)
                    }
                } catch (e: Throwable) {
                    logger.error(e)
                } finally {
                    bitmap.release()
                }
            }
        }

        fun saveCurrentSelection() {
            val currentItem = playlist.currentItem.value

            // launchしているうちに、onCleared で metaDb.close() されるので、
            // metaDB を open して参照カウンタを上げておく。--> use (close) で参照カウンタを下げる。
            metaDb.open()
            CoroutineScope(Dispatchers.IO).launch {
                metaDb.use { _ ->
                    if (currentItem != null) {
                        metaDb.KV.put(ScDB.KVKey.CURRENT_ITEM, currentItem.name)
                    }
                }
            }
        }

        suspend fun restoreCurrentSelection(): ItemEx? {
            val name = metaDb.KV.get(ScDB.KVKey.CURRENT_ITEM) ?: return null
            val item = metaDb.itemExOf(name) ?: return null
            if (item!=playlist.currentItem.value) {
                playlist.currentItem.value = item
            }
            return item
        }

        private suspend fun onDataChanged(c:DBChange) {
            when(c.type) {
                DBChange.Type.Add -> {
                    val item = metaDb.itemExAt(c.itemId) ?: return
                    playlist.addItem(item)
                }
                DBChange.Type.Update -> {
                    val item = metaDb.itemExAt(c.itemId) ?: return
                    playlist.replaceItem(item)
                }
                DBChange.Type.Delete -> {
                    playlist.removeItem(c.itemId)
                }
                DBChange.Type.Refresh -> {
                    playlist.updateList()
                }
            }
        }

        /**
         * EditorActivity から戻ってきたときにアイテムを選択する
         */
        private suspend fun ensureSelectItem(name:String, update:Boolean=false) {
            logger.debug("name=$name update=$update")
            val item = metaDb.itemExOf(name)
            if (item==null) {
                logger.warn("item not found: $name")
                return
            }
            if(update) {
                playlist.replaceItem(item)
            }
            playlist.currentItem.value = item
        }

        fun startEditing(item:ItemEx) {
            UtComposeTask.launch("dealItem") {
                playerControllerModel.playerModel.stop()
                val vm = createViewModel<ItemDialog.ItemViewModel>().apply { initFor(item) }
                if(showDialog(ItemDialog(vm)).status.ok) {
                    vm.saveIfNeed()
                    val item2 = vm.item.value
                    when (vm.nextAction) {
                        ItemDialog.ItemViewModel.NextAction.EditItem -> editItem(item2)
                        ItemDialog.ItemViewModel.NextAction.PurgeLocal -> metaDb.purgeLocalFile(item2)
                        ItemDialog.ItemViewModel.NextAction.RestoreLocal -> {
                            playlist.currentItem.value = null
                            val host = Authentication.authAndMessage()
                            if (host != null) {
                                metaDb.restoreFromCloud(item2, host)
                            }
                        }
                        ItemDialog.ItemViewModel.NextAction.Repair -> {
                            val host = Authentication.authAndMessage()
                            if (host != null) {
                                metaDb.recoverFromCloud(item2, host)
                            }
                        }

                        ItemDialog.ItemViewModel.NextAction.Delete -> {
                            // Item Dialog で確認済み
                            metaDb.deleteFile(item)
                        }

                        ItemDialog.ItemViewModel.NextAction.Merge -> {
                            val videoList = playlist.itemList.value.filter { it.isVideo }
                            val selected = MergeVideoDialog.show(metaDb, mediaDataSourceFactory,item2, videoList)
                            if (selected != null && selected.size>1) {
                                mergeVideos(selected)
                            }
                        }
                        else -> {}
                    }
                }
            }
        }

        private fun mergeVideos(items:List<ItemEx>) {
            fun getMediaInputFile(item:ItemEx) : IInputMediaFile {
                val url = metaDb.urlOf(item)
                return url.toUri().run {
                    when (scheme?.lowercase()) {
                        "http", "https" -> HttpInputFile(application, url)
                        else -> toAndroidFile(application)
                    }
                }
            }

            suspend fun replaceVideoFile(outFile: File, replacingItem:ItemEx, newChapterList:List<IChapter>) {
                val targetFile = metaDb.fileOf(replacingItem)
                if (!FileUtil.safeOverwrite(outFile, targetFile, application.cacheDir)) {
                    throw IOException("Cannot overwrite the video file. The original files are left unchanged.")
                }
                // DBを更新
                metaDb.updateFile(replacingItem, newChapterList)
                logger.debug("overwritten.")
            }

            if (items.size<2) return
            UtComposeTask.launch("mergeVideosRootTask") {
                val processor = Processor()
                val sink = io.github.toyota32k.lib.media.editor.dialog.ProgressDialog.showProgressDialog("Marging", processor)
                val message = withContext(Dispatchers.IO) {
                    val tempFile = File.createTempFile("SCW", ".mp4", application.cacheDir)
                    try {
                        val strategy = StrategyAdjuster.nearestVideoStrategy(Analyzer.analyze(getMediaInputFile(items.first())))
                        val options = ConcatOptions.Builder()
                            .apply {
                                items.forEach { item->
                                    addInput(getMediaInputFile(item)) {
                                        addRangesMs(ChapterEditor(MutableChapterList(item.chapterList?:emptyList())).enabledRanges().map {
                                                RangeMs(it.start, it.actualEnd(item.duration))
                                        })
                                    }
                                }
                            }
                            .output(tempFile)
                            .audioStrategy(PresetAudioStrategies.AACDefault)
                            .videoStrategy(strategy)
                            .optimize(application, true)
                            .build()
                        processor.concat(options, sink::onProgress).apply {
                            if (succeeded) {
                                // 結合成功
                                // 先頭ファイルを置き換える
                                val newChapters = MutableChapterList()
                                if (subResults.size == items.size) {
                                    val count = items.size
                                    for (i in 0 until count) {
                                        val s = subResults[i]
                                        val item = items[i]
                                        val sm = s.soughtMap ?: continue
                                        val cl = item.chapterList ?: continue
                                        val newChapter = ChapterEditorHandler.correctChapterList(sm, ChapterList(cl))
                                        newChapter.forEach { newChapters.addChapter(it) }
                                    }
                                }
                                replaceVideoFile(tempFile, items.first(), newChapters.chapters)
                                // それ以外のファイルは削除する（置き換えに失敗したら例外が投げられ、ここには来ない）
                                items.drop(1).forEach { metaDb.deleteFile(it) }
                            } else {
                                throw exception ?: CancellationException()
                            }
                        }
                        null
                    } catch(e:Throwable) {
                        if (e is CancellationException) {
                            null
                        } else {
                            logger.error(e)
                            e.message?.takeIf { it.isNotBlank() } ?: "Cannot merge the video files. (${e.javaClass.simpleName})"
                        }
                    } finally {
                        sink.complete()
                        tempFile.safeDelete()
                    }
                }
                if (message != null) {
                    showConfirmMessageBox("Error", message)
                }
            }
        }

        private fun editPhoto(bitmap:RefBitmap, visibleAreaParams: VisibleAreaParams = zoomState.visibleAreaParams) {
            // 実行中なら launch しても何も行われず、参照を解放できないので、先に調べる
            if (UtComposeTaskManager.isRunning("editPhoto")) return
            // launch が始まる前に呼び出し元が release() しても recycle() されないよう、先に参照を確保する
            bitmap.addRef()
            UtComposeTask.launch("editPhoto") {
                try {
                    SnapshotDialog.showBitmap(bitmap, visibleAreaParams)?.use { cropped ->
                        val bmp = cropped.bitmap?.takeIf { it.hasBitmap } ?: return@use
                        maskParams = cropped.maskParams
                        playlist.updateCurrentPhoto(bmp)
                    }
                } finally {
                    bitmap.release()
                }
            }
        }

        private suspend fun UtComposeTask.editItem(item:ItemEx) {
            if (item.isVideo) {
                saveCurrentSelection()
                playlist.currentItem.value = null
                playerControllerModel.playerModel.killPlayer()
                val name = launchForResult(EditorActivity.Contract(), item.name)
                logger.debug("returned from EditorActivity, name=$name")
                ensureSelectItem(item.name, name != null)
            } else {
                val bitmap = playerControllerModel.playerModel.shownBitmap.value?.takeIf { it.hasBitmap } ?: return
                editPhoto(bitmap, maskParams ?: IDENTITY)
            }
        }

        init {
            DBChange.observable.onEach(::onDataChanged).launchIn(viewModelScope)
            // アイテムを切り替えたり、回転したりしたら、拡大とスクロールを元に戻す
            playlist.currentItem.onEach { zoomState.reset() }.launchIn(viewModelScope)
            playerControllerModel.playerModel.rotation.onEach { zoomState.reset() }.launchIn(viewModelScope)
            playerControllerModel.windowMode.onEach { mode ->
                logger.debug("windowMode=$mode")
                playerControllerModel.showControlPanel.value = mode != PlayerControllerModel.WindowMode.FULLSCREEN
            }.launchIn(viewModelScope)
            listMode.onEach {
                if (Settings.PlayListSetting.listMode != it) {
                    Settings.PlayListSetting.listMode = it
                    playlist.updateList()
                }
            }.launchIn(viewModelScope)
            viewModelScope.launch {
                playlist.updateList(true)
                restoreCurrentSelection()
            }
        }

        override fun onCleared() {
            super.onCleared()
            saveCurrentSelection()
            metaDb.close()
            playerControllerModel.close()
        }
    }

    private val viewModel by viewModels<PlayerViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON  // スリープしない
            or WindowManager.LayoutParams.FLAG_SECURE  // キャプチャーを禁止（タスクマネージャで見えないようにする）
        )
        window.hideSystemBars()
        setContent {
            AppScreen {
                // Back Key の動作をカスタマイズ
                BackHandler {
                    if (viewModel.playerControllerModel.windowMode.value == PlayerControllerModel.WindowMode.FULLSCREEN) {
                        viewModel.playerControllerModel.setWindowMode(PlayerControllerModel.WindowMode.NORMAL)
                    } else {
                        finish()
                    }
                }
                PlayerScreen(viewModel) { window.setSecureMode() }
            }
        }
    }

    private var passwordCanceller: PasswordDialog.IPasswordCanceller? = null

    override fun onPause() {
        passwordCanceller?.cancel()
        passwordCanceller = null
        viewModel.saveCurrentSelection()
        viewModel.playingBeforeBlocked.value = viewModel.playerControllerModel.playerModel.isPlaying.value
        viewModel.blockingAt.value = System.currentTimeMillis()
        viewModel.playerControllerModel.playerModel.pause()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        suspend fun afterUnblocked() {
            viewModel.blockingAt.value = 0
            if (viewModel.playerControllerModel.playerModel.revivePlayer()) {
                viewModel.playlist.updateList()
                viewModel.playlist.reloadCurrent()
            } else if (viewModel.playingBeforeBlocked.value) {
                viewModel.playingBeforeBlocked.value = false
                viewModel.playerControllerModel.playerModel.play()
            }
        }

        lifecycleScope.launch {
            if (System.currentTimeMillis() - viewModel.blockingAt.value > 3000) {
                passwordCanceller?.cancel()
                val canceller = PasswordDialog.createCanceller()
                passwordCanceller = canceller
                if (PasswordDialog.checkPassword("Player", canceller, SlotSettings.currentSlotIndex)) {
                    afterUnblocked()
                } else {
                    logger.error("Incorrect Password")
                    finish()
                }
                passwordCanceller = null
            } else {
                afterUnblocked()
            }
        }
    }
}

@Composable
private fun PlayerScreen(viewModel: PlayerActivity.PlayerViewModel, onLongPress: () -> Unit) {
    val controllerModel = viewModel.playerControllerModel
    val windowMode by controllerModel.windowMode.collectAsState()
    val blockingAt by viewModel.blockingAt.collectAsState()
    val currentSource by viewModel.playlist.currentSource.collectAsState()
    val colors = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize().background(colors.outline)) {
        Row(Modifier.fillMaxSize().systemBarsPadding()) {
            if (windowMode != PlayerControllerModel.WindowMode.FULLSCREEN) {
                PlayListPanel(viewModel, Modifier.width(340.dp).fillMaxHeight().background(colors.surface))
                Spacer(Modifier.width(1.dp))
            }
            // 表示するものがなくなったら（選択中のアイテムを削除したときなど）、作り直して、前の動画の画像が残らないようにする
            key(currentSource == null) {
                VideoPlayer(
                    controllerModel,
                    Modifier.weight(1f).fillMaxHeight(),
                    zoomState = viewModel.zoomState,
                    playerBackground = colors.surfaceBright,
                    panelBackground = colors.surface.copy(alpha = 0.5f),
                    panelContentColor = colors.tertiary,
                    onTap = { controllerModel.playerModel.togglePlay() },
                    onDoubleTap = { viewModel.zoomState.reset() },
                    onLongPress = { onLongPress() },
                    onFlickVertical = {
                        if (controllerModel.windowMode.value == PlayerControllerModel.WindowMode.FULLSCREEN) {
                            controllerModel.showControlPanel.value = it == Direction.Start
                        }
                    },
                    // 左へのフリックで次、右へのフリックで前のアイテムへ
                    onFlickHorizontal = {
                        when (it) {
                            Direction.Start -> if (viewModel.playlist.hasNext.value) viewModel.playlist.next()
                            Direction.End -> if (viewModel.playlist.hasPrevious.value) viewModel.playlist.previous()
                        }
                    },
                )
            }
        }
        if (blockingAt > 0) {
            SafeGuard()
        }
    }
}

@Composable
private fun PlayListPanel(viewModel: PlayerActivity.PlayerViewModel, modifier: Modifier) {
    val playlist = viewModel.playlist
    val listMode by viewModel.listMode.collectAsState()
    val items by playlist.itemList.collectAsState()
    val current by playlist.currentItem.collectAsState()
    val allowDelete by viewModel.allowDelete.collectAsState()
    val ensureVisibleRequest by viewModel.ensureVisibleRequest.collectAsState()
    val pendingDeletion by playlist.pendingDeletion.collectAsState()
    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(ensureVisibleRequest) {
        val item = playlist.currentItem.value ?: return@LaunchedEffect
        listState.scrollToShow(playlist.itemList.value.indexOfFirst { it.id == item.id })
    }
    LaunchedEffect(pendingDeletion) {
        val deletion = pendingDeletion ?: return@LaunchedEffect
        var undo = false
        try {
            // 次のアイテムを削除したときや、画面を閉じたときは、キャンセルされる
            withTimeoutOrNull(UNDO_DURATION) {
                undo = snackbarHostState.showSnackbar(deletion.item.name, "Undo", duration = SnackbarDuration.Indefinite) == SnackbarResult.ActionPerformed
            }
        } finally {
            playlist.pendingDeletion.compareAndSet(deletion, null)
            if (undo) deletion.rollback() else deletion.commit()
        }
    }

    Box(modifier) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                ToggleGroup(
                    listOf(PlayerActivity.ListMode.ALL, PlayerActivity.ListMode.VIDEO, PlayerActivity.ListMode.PHOTO),
                    listMode, { viewModel.listMode.value = it }, Modifier.weight(1f),
                ) {
                    when (it) {
                        PlayerActivity.ListMode.ALL -> Icon(painterResource(R.drawable.ic_media_all), stringResource(R.string.list_all))
                        PlayerActivity.ListMode.VIDEO -> Icon(painterResource(R.drawable.ic_media_video), stringResource(R.string.list_videos))
                        PlayerActivity.ListMode.PHOTO -> Icon(painterResource(R.drawable.ic_media_photo), stringResource(R.string.list_photos))
                    }
                }
                HeaderButton(R.drawable.ic_up, R.string.top, MaterialTheme.colorScheme.secondary, viewModel::gotoTop)
                HeaderButton(R.drawable.ic_down, R.string.bottom, MaterialTheme.colorScheme.secondary, viewModel::gotoBottom)
                HeaderButton(R.drawable.ic_sort, R.string.playlist_option_title, MaterialTheme.colorScheme.primary, viewModel::showPlaylistOptions)
            }
            ItemList(
                items, current,
                onTap = {
                    // 選択中のアイテムをもう一度タップすると、アイテムの操作を選ぶダイアログを開く
                    if (playlist.currentItem.value == it) viewModel.startEditing(it) else playlist.currentItem.value = it
                },
                onLongPress = {
                    playlist.currentItem.value = it
                    viewModel.startEditing(it)
                },
                modifier = Modifier.fillMaxWidth().weight(1f),
                listState = listState,
                canDelete = { allowDelete },
                onDelete = playlist::deleteItem,
            )
        }
        SnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter)) { data ->
            // タップすると、待たずに削除を確定する
            Snackbar(data, Modifier.clickable { data.dismiss() })
        }
    }
}

/** 削除を取り消せる時間 */
private const val UNDO_DURATION = 2750L

@Composable
private fun HeaderButton(@DrawableRes icon: Int, @StringRes description: Int, tint: Color, onClick: () -> Unit) {
    IconButton(onClick, Modifier.size(40.dp)) {
        Icon(painterResource(icon), stringResource(description), tint = tint)
    }
}
