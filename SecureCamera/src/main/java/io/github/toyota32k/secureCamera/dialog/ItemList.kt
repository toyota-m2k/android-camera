package io.github.toyota32k.secureCamera.dialog

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxDefaults
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import io.github.toyota32k.lib.player.common.formatSize
import io.github.toyota32k.lib.player.common.formatTime
import io.github.toyota32k.secureCamera.R
import io.github.toyota32k.secureCamera.db.CloudStatus
import io.github.toyota32k.secureCamera.db.ItemEx
import io.github.toyota32k.secureCamera.db.Mark
import io.github.toyota32k.secureCamera.db.Rating
import kotlin.math.abs

/**
 * 写真・動画の一覧
 *
 * @param current       選択中のアイテム（反転表示する。反転表示しない一覧では null）
 * @param checkedItems  null でなければ、チェックボックスを表示する
 * @param onTap         タップ
 * @param onLongPress   長押し（onMove がある場合は、動かさずに指を離したとき）
 * @param canDelete     null でなければ、右へのスワイプで削除できる
 * @param onMove        null でなければ、長押ししてからドラッグして並べ替えできる
 */
@Composable
fun ItemList(
    items: List<ItemEx>,
    current: ItemEx?,
    onTap: (ItemEx) -> Unit,
    onLongPress: (ItemEx) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    checkedItems: List<ItemEx>? = null,
    canDelete: ((ItemEx) -> Boolean)? = null,
    onDelete: (ItemEx) -> Unit = {},
    onMove: ((from: Int, to: Int) -> Unit)? = null,
) {
    val reorder = remember(listState) { ReorderState(listState) }
    reorder.items = items
    reorder.onMove = onMove ?: { _, _ -> }
    if (reorder.draggingId != null) {
        LaunchedEffect(reorder) { reorder.autoScroll() }
    }

    LazyColumn(modifier, state = listState) {
        itemsIndexed(items, key = { _, item -> item.id }) { _, item ->
            val dragging = reorder.draggingId == item.id
            val rowModifier = if (dragging) {
                Modifier.zIndex(1f).graphicsLayer {
                    translationY = reorder.offset
                    shadowElevation = 8.dp.toPx()
                }
            } else Modifier
            val row: @Composable () -> Unit = {
                ItemRow(
                    item, item.id == current?.id, checkedItems?.any { it.id == item.id },
                    { onTap(item) }, { onLongPress(item) }, if (onMove != null) reorder else null,
                )
            }
            if (canDelete != null) {
                // 削除を取り消して戻ってきたとき、スワイプされた状態のままにならないよう、保存しない（rememberSaveable にしない）
                val threshold = SwipeToDismissBoxDefaults.positionalThreshold
                val state = remember { SwipeToDismissBoxState(SwipeToDismissBoxValue.Settled, threshold) }
                SwipeToDismissBox(
                    state = state,
                    backgroundContent = { SwipeBackground() },
                    modifier = rowModifier,
                    enableDismissFromEndToStart = false,
                    gesturesEnabled = !dragging && canDelete(item),
                    onDismiss = { onDelete(item) },
                ) { row() }
            } else {
                Box(rowModifier) { row() }
            }
        }
    }
}

@Composable
private fun SwipeBackground() {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.errorContainer).padding(start = 16.dp), contentAlignment = Alignment.CenterStart) {
        Icon(painterResource(R.drawable.ic_trash), null, tint = MaterialTheme.colorScheme.onErrorContainer)
    }
}

@Composable
private fun ItemRow(item: ItemEx, selected: Boolean, checked: Boolean?, onTap: () -> Unit, onLongPress: () -> Unit, reorder: ReorderState?) {
    val colors = MaterialTheme.colorScheme
    val textColor = if (selected) colors.onPrimary else colors.onSurface
    val subColor = if (selected) colors.onPrimary else colors.onSurfaceVariant
    val iconColor = if (selected) colors.tertiaryContainer else colors.tertiary
    val currentOnLongPress by rememberUpdatedState(onLongPress)
    Column(
        Modifier
            .fillMaxWidth()
            .background(if (selected) colors.primary else colors.surface)
            .semantics { this.selected = selected }
            .combinedClickable(onClick = onTap, onLongClick = if (reorder == null) onLongPress else null)
            // clickable より先に（内側で）イベントを受け取り、長押しした後の操作はタップにしない
            .then(
                if (reorder == null) Modifier else Modifier.pointerInput(reorder, item.id) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { reorder.start(item.id) },
                        onDragEnd = { if (!reorder.finish()) currentOnLongPress() },
                        onDragCancel = { reorder.finish() },
                        onDrag = { change, amount ->
                            change.consume()
                            reorder.dragBy(amount.y)
                        },
                    )
                }
            ),
    ) {
        Row(Modifier.padding(horizontal = 5.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (checked != null) {
                Checkbox(checked, null, Modifier.padding(horizontal = 6.dp), colors = CheckboxDefaults.colors(checkedColor = iconColor, uncheckedColor = iconColor))
            }
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ItemIcon(if (item.isVideo) R.drawable.ic_type_video else R.drawable.ic_type_photo, iconColor, stringResource(R.string.file_type))
                    Text(
                        item.nameForDisplay, Modifier.weight(1f).padding(start = 10.dp),
                        color = textColor, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    when (item.cloud) {
                        CloudStatus.Local -> {}
                        CloudStatus.Uploaded -> ItemIcon(R.drawable.ic_cloud, iconColor, stringResource(R.string.uploaded))
                        CloudStatus.Cloud -> ItemIcon(R.drawable.ic_cloud_full, iconColor, stringResource(R.string.uploaded))
                    }
                    Spacer(Modifier.width(10.dp))
                    ItemIcon(if (item.rating == Rating.RatingNone) null else item.rating.icon, iconColor, stringResource(R.string.rating_desc))
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ItemIcon(if (item.mark == Mark.None) null else item.mark.iconId, iconColor, stringResource(R.string.mark_label))
                    Text(formatSize(item.size), Modifier.weight(1f).padding(start = 10.dp), color = subColor, fontSize = 14.sp)
                    if (item.isVideo) {
                        Text(formatTime(item.duration, item.duration), color = subColor, fontSize = 14.sp)
                    }
                }
            }
        }
        HorizontalDivider()
    }
}

/** 一覧のアイコン（icon == null なら場所だけ確保する） */
@Composable
private fun ItemIcon(icon: Int?, tint: Color, description: String) {
    if (icon != null) {
        Icon(painterResource(icon), description, Modifier.size(20.dp), tint = tint)
    } else {
        Spacer(Modifier.size(20.dp))
    }
}

/** ドラッグによる並べ替えの状態 */
private class ReorderState(private val listState: LazyListState) {
    var items: List<ItemEx> = emptyList()
    var onMove: (Int, Int) -> Unit = { _, _ -> }

    var draggingId: Int? by mutableStateOf(null)
        private set
    /** ドラッグ中のアイテムの、本来の位置からのずれ */
    var offset by mutableFloatStateOf(0f)
        private set
    private var distance = 0f

    fun start(id: Int) {
        draggingId = id
        offset = 0f
        distance = 0f
    }

    /** @return 指を動かしていれば true */
    fun finish(): Boolean {
        draggingId = null
        offset = 0f
        return distance > 0f
    }

    fun dragBy(dy: Float) {
        distance += abs(dy)
        offset += dy
        moveIfNeed()
    }

    /** ドラッグ中のアイテム（並べ替えの結果がまだ画面に反映されていなければ null） */
    private fun draggingItem(): LazyListItemInfo? {
        val id = draggingId ?: return null
        return listState.layoutInfo.visibleItemsInfo.find { it.key == id }?.takeIf { items.getOrNull(it.index)?.id == id }
    }

    private fun moveIfNeed() {
        val dragging = draggingItem() ?: return
        val center = dragging.offset + offset + dragging.size / 2f
        val target = listState.layoutInfo.visibleItemsInfo.find {
            it.index != dragging.index && center >= it.offset && center < it.offset + it.size
        } ?: return
        val newOffset = if (target.index > dragging.index) target.offset + target.size - dragging.size else target.offset
        // LazyColumn は先頭のアイテムを追いかけてスクロールするので、いまの位置に留める
        listState.requestScrollToItem(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
        offset += dragging.offset - newOffset
        onMove(dragging.index, target.index)
    }

    /** 端までドラッグしたら、一覧をスクロールする */
    suspend fun autoScroll() {
        while (draggingId != null) {
            withFrameNanos { }
            val dragging = draggingItem() ?: continue
            val top = dragging.offset + offset
            val bottom = top + dragging.size
            val info = listState.layoutInfo
            val over = when {
                top < info.viewportStartOffset -> top - info.viewportStartOffset
                bottom > info.viewportEndOffset -> bottom - info.viewportEndOffset
                else -> 0f
            }
            if (over != 0f) {
                offset += listState.scrollBy((over / 5f).coerceIn(-30f, 30f))
                moveIfNeed()
            }
        }
    }
}

/** index 番目のアイテム全体が見えるように、必要なだけスクロールする（見えていれば動かさない） */
suspend fun LazyListState.scrollToShow(index: Int) {
    withFrameNanos { }  // 一覧の変更が画面に反映されるのを待つ
    if (index !in 0 until layoutInfo.totalItemsCount) return
    val info = layoutInfo
    val item = info.visibleItemsInfo.find { it.index == index }
    if (item != null && item.offset >= info.viewportStartOffset && item.offset + item.size <= info.viewportEndOffset) return
    if (index <= firstVisibleItemIndex) {
        scrollToItem(index)
    } else {
        val size = item?.size ?: info.visibleItemsInfo.lastOrNull()?.size ?: 0
        scrollToItem(index, size - (info.viewportEndOffset - info.viewportStartOffset))
    }
}
