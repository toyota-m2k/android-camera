package io.github.toyota32k.secureCamera.dialog

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.datasource.DataSource
import io.github.toyota32k.compose.dialog.UtComposeDialog
import io.github.toyota32k.compose.dialog.UtComposeTaskViewModel
import io.github.toyota32k.lib.media.editor.dialog.VideoPreviewDialog
import io.github.toyota32k.secureCamera.R
import io.github.toyota32k.secureCamera.db.ItemEx
import io.github.toyota32k.secureCamera.db.ScDB
import io.github.toyota32k.secureCamera.utils.awaitTaskCatching
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

class MergeVideoDialog(private val viewModel: MergeVideoViewModel) : UtComposeDialog() {
    class MergeVideoViewModel : UtComposeTaskViewModel() {
        lateinit var metaDb: ScDB
        lateinit var dataSourceFactory: DataSource.Factory
        /** 結合する動画（結合する順） */
        val targetItems = MutableStateFlow<List<ItemEx>>(emptyList())
        val currentTarget = MutableStateFlow<ItemEx?>(null)
        val sources = MutableStateFlow<List<ItemEx>>(emptyList())
        /** 結合先の動画（対象から外せない） */
        var selectedForever: ItemEx? = null

        fun toggleSource(item: ItemEx) {
            if (item == selectedForever) return
            if (item in targetItems.value) {
                removeTarget(item)
            } else {
                targetItems.update { it + item }
                currentTarget.value = item
            }
        }

        fun removeTarget(item: ItemEx) {
            targetItems.update { it - item }
        }

        fun preview(item: ItemEx) {
            launchSubTask {
                VideoPreviewDialog.show(metaDb.urlOf(item), item.name, item.chapterList) { builder->
                    builder.dataSourceFactory(dataSourceFactory)
                }
            }
        }

        fun tapTarget(item: ItemEx) {
            if (currentTarget.value == item) {
                preview(item)
            } else {
                currentTarget.value = item
            }
        }
    }

    init {
        draggable = false
        widthOption = WidthOption.FULL
        heightOption = HeightOption.FULL
        gravityOption = GravityOption.CENTER
        noHeader = true
        leftButtonType = ButtonType.CANCEL
        rightButtonType = ButtonType.OK
        rightButtonEnabled = false
    }

    @Composable
    override fun Content() {
        val sources by viewModel.sources.collectAsState()
        val targets by viewModel.targetItems.collectAsState()
        val currentTarget by viewModel.currentTarget.collectAsState()
        val okEnabled = targets.size > 1
        SideEffect { rightButtonEnabled = okEnabled }

        val sourceListState = rememberLazyListState(viewModel.sources.value.indexOf(viewModel.selectedForever).coerceAtLeast(0))
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Panel(R.string.source_text, Modifier.weight(1f)) {
                ItemList(
                    sources, null, viewModel::toggleSource, {}, Modifier.fillMaxSize(),
                    listState = sourceListState,
                    checkedItems = targets,
                    onMove = { from, to -> viewModel.sources.update { it.moved(from, to) } },
                )
            }
            Panel(R.string.destination_text, Modifier.weight(1f)) {
                ItemList(
                    targets, currentTarget, viewModel::tapTarget,
                    {
                        viewModel.currentTarget.value = it
                        viewModel.preview(it)
                    },
                    Modifier.fillMaxSize(),
                    canDelete = { it != viewModel.selectedForever },
                    onDelete = viewModel::removeTarget,
                    onMove = { from, to -> viewModel.targetItems.update { it.moved(from, to) } },
                )
            }
        }
    }

    @Composable
    private fun Panel(@StringRes title: Int, modifier: Modifier, content: @Composable () -> Unit) {
        val colors = MaterialTheme.colorScheme
        Column(modifier.fillMaxHeight().background(colors.secondaryContainer)) {
            Text(stringResource(title), color = colors.onSecondaryContainer, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Column(Modifier.weight(1f).background(colors.surfaceVariant)) { content() }
        }
    }

    companion object {
        private fun <T> List<T>.moved(from: Int, to: Int): List<T> = toMutableList().apply { add(to, removeAt(from)) }

        suspend fun show(db:ScDB, dataSourceFactory: DataSource.Factory, target:ItemEx, videoList:List<ItemEx>): List<ItemEx>? {
            return awaitTaskCatching("MergeVideoDialog", null) {
                val vm = createViewModel<MergeVideoViewModel>().apply {
                    sources.value = videoList
                    selectedForever = target
                    targetItems.value = listOf(target)
                    metaDb = db
                    this.dataSourceFactory = dataSourceFactory
                }
                if (showDialog(MergeVideoDialog(vm)).status.ok) {
                    vm.targetItems.value
                } else null
            }
        }
    }
}
