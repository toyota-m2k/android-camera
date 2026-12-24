package io.github.toyota32k.secureCamera.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.toyota32k.compose.dialog.UtComposeDialog
import io.github.toyota32k.compose.dialog.UtComposeTask
import io.github.toyota32k.secureCamera.PlayerActivity
import io.github.toyota32k.secureCamera.R
import io.github.toyota32k.secureCamera.compose.InlineDatePicker
import io.github.toyota32k.secureCamera.compose.LabeledCheckbox
import io.github.toyota32k.secureCamera.compose.MultiToggleGroup
import io.github.toyota32k.secureCamera.compose.ToggleGroup
import io.github.toyota32k.secureCamera.db.Mark
import io.github.toyota32k.secureCamera.db.Mark.Companion.toBitFlags
import io.github.toyota32k.secureCamera.db.Rating
import io.github.toyota32k.secureCamera.db.Rating.Companion.toBitFlags
import io.github.toyota32k.secureCamera.settings.Settings
import io.github.toyota32k.secureCamera.utils.DPDate
import io.github.toyota32k.secureCamera.utils.appString
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn

class PlayListOptionsDialog(private val viewModel: PlayListOptionsViewModel) : UtComposeDialog() {
    class PlayListOptionsViewModel : ViewModel() {
        enum class EditingMode {
            None, EditingStart, EditingEnd,
        }
        var minDate: DPDate = DPDate.Invalid
        var maxDate: DPDate = DPDate.Today
        val sortOrder = MutableStateFlow( PlayerActivity.SortOptions.Order.Ascend)
        val sortKey = MutableStateFlow(PlayerActivity.SortOptions.Key.Date)
        val enableStartDate = MutableStateFlow(false)
        val enableEndDate = MutableStateFlow(false)
        val startDate = MutableStateFlow(DPDate.Today)
        val endDate = MutableStateFlow(DPDate.Today)
        val enableRatingFilter = MutableStateFlow(false)
        val enableMarkFilter = MutableStateFlow(false)
        val ratingsList = MutableStateFlow<List<Rating>>(listOf())
        val marksList = MutableStateFlow<List<Mark>>(listOf())
        val onlyUnBackedUpItems = MutableStateFlow(false)
        val onlyOfflineItems = MutableStateFlow(false)
        val editingMode = MutableStateFlow(EditingMode.None)
        val cloudTestMode = MutableStateFlow(false)
        val allowDelete = MutableStateFlow(false)

        fun toggleEditingMode(mode: EditingMode) {
            editingMode.value = if (editingMode.value == mode) EditingMode.None else mode
        }

        private fun normalizeDateRange() {
            if(startDate.value.isValid && endDate.value.isValid && startDate.value>endDate.value) {
                val d = startDate.value
                startDate.value = endDate.value
                endDate.value = d
            }
        }
        lateinit var orgSortOption :PlayerActivity.SortOptions
        lateinit var orgFilterOption :PlayerActivity.FilterOptions

        fun load(playerViewModel: PlayerActivity.PlayerViewModel, minDate: DPDate, maxDate: DPDate) {
            val sortOptions = playerViewModel.playlist.sortOptions
            val filterOptions = playerViewModel.playlist.filterOptions
            this.minDate = minDate
            this.maxDate = maxDate
            orgSortOption = sortOptions
            orgFilterOption = filterOptions

            sortOrder.value = sortOptions.order
            sortKey.value = sortOptions.key

            enableStartDate.value = filterOptions.enableStartDate
            enableEndDate.value = filterOptions.enableEndDate
            startDate.value = filterOptions.startDate.coerceIn(minDate,maxDate)
            endDate.value = filterOptions.endDate.coerceIn(minDate, maxDate)
            normalizeDateRange()


            enableRatingFilter.value = filterOptions.enableRatingFilter
            enableMarkFilter.value = filterOptions.enableMarkFilter
            ratingsList.value = Rating.fromBitFlags(filterOptions.ratingFlags)
            marksList.value = Mark.fromBitFlags(filterOptions.markFlags)

            onlyOfflineItems.value = Settings.PlayListSetting.onlyOfflineItems
            onlyUnBackedUpItems.value = Settings.PlayListSetting.onlyUnBackedUpItems
            cloudTestMode.value = Settings.PlayListSetting.cloudTestMode
            allowDelete.value = Settings.PlayListSetting.allowDelete

            sortOptionsFlow.onEach {
                playerViewModel.playlist.updateSortOptions(it)
            }.launchIn(viewModelScope)
            filterOptionsFlow.onEach {
                playerViewModel.playlist.updateFilterOptions(it)
            }.launchIn(viewModelScope)
        }

        val sortOptionsFlow: StateFlow<PlayerActivity.SortOptions> by lazy {
            combine(sortOrder, sortKey) { order, key ->
                PlayerActivity.SortOptions(key, order)
            }.stateIn(viewModelScope, SharingStarted.Lazily, orgSortOption)
        }
        @Suppress("UNCHECKED_CAST")
        val filterOptionsFlow: StateFlow<PlayerActivity.FilterOptions> by lazy {
            combine(
                enableStartDate, startDate, enableEndDate, endDate, // 0-3
                enableRatingFilter, ratingsList, enableMarkFilter, marksList, // 4-7
                onlyOfflineItems, onlyUnBackedUpItems
            ) { // 8-9
                    args ->
                PlayerActivity.FilterOptions(
                    args[0] as Boolean,
                    args[1] as DPDate,
                    args[2] as Boolean,
                    args[3] as DPDate,
                    args[4] as Boolean,
                    (args[5] as List<Rating>).toBitFlags(),
                    args[6] as Boolean,
                    (args[7] as List<Mark>).toBitFlags(),
                    args[8] as Boolean,
                    args[9] as Boolean
                )
            }.stateIn(viewModelScope, SharingStarted.Lazily, orgFilterOption)
        }

        fun save() {
            normalizeDateRange()
            Settings.PlayListSetting.set(
                sortKey.value,
                sortOrder.value,
                enableStartDate.value,
                enableEndDate.value,
                startDate.value,
                endDate.value,
                enableRatingFilter.value,
                ratingsList.value.toBitFlags(),
                enableMarkFilter.value,
                marksList.value.toBitFlags(),
                onlyOfflineItems.value,
                onlyUnBackedUpItems.value,
                allowDelete.value,
                cloudTestMode.value,
            )
        }

    }

    init {
        leftButtonType = ButtonType.CANCEL
        rightButtonType = ButtonType.DONE
        gravityOption = GravityOption.CENTER
        widthOption = WidthOption.LIMIT(400)
        heightOption = HeightOption.AUTO_SCROLL
        title = appString(R.string.playlist_option_title)
    }

    @Composable
    override fun Content() {
        val sortKey by viewModel.sortKey.collectAsState()
        val sortOrder by viewModel.sortOrder.collectAsState()
        val enableRating by viewModel.enableRatingFilter.collectAsState()
        val ratings by viewModel.ratingsList.collectAsState()
        val enableMark by viewModel.enableMarkFilter.collectAsState()
        val marks by viewModel.marksList.collectAsState()
        val offline by viewModel.onlyOfflineItems.collectAsState()
        val unBackedUp by viewModel.onlyUnBackedUpItems.collectAsState()
        val allowDelete by viewModel.allowDelete.collectAsState()
        val cloudTestMode by viewModel.cloudTestMode.collectAsState()

        Column(Modifier.fillMaxWidth()) {
            Heading(stringResource(R.string.sort))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.sort_by), Modifier.width(80.dp))
                ToggleGroup(PlayerActivity.SortOptions.Key.entries, sortKey, { viewModel.sortKey.value = it }, Modifier.weight(1f)) {
                    Text(stringResource(if (it == PlayerActivity.SortOptions.Key.Date) R.string.sort_by_date else R.string.sort_by_size))
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.sort_order), Modifier.width(80.dp))
                ToggleGroup(PlayerActivity.SortOptions.Order.entries, sortOrder, { viewModel.sortOrder.value = it }, Modifier.weight(1f)) {
                    Text(stringResource(if (it == PlayerActivity.SortOptions.Order.Ascend) R.string.sort_ascend else R.string.sort_descend))
                }
            }

            Heading(stringResource(R.string.filter))
            LabeledCheckbox(stringResource(R.string.rating_label), enableRating, { viewModel.enableRatingFilter.value = it })
            MultiToggleGroup(Rating.entries, ratings, { viewModel.ratingsList.value = it }, Modifier.fillMaxWidth(), enabled = enableRating) {
                Icon(painterResource(if (it == Rating.RatingNone) R.drawable.ic_minus else it.icon), it.name)
            }
            LabeledCheckbox(stringResource(R.string.mark_label), enableMark, { viewModel.enableMarkFilter.value = it })
            MultiToggleGroup(Mark.entries, marks, { viewModel.marksList.value = it }, Modifier.fillMaxWidth(), enabled = enableMark) {
                Icon(painterResource(if (it == Mark.None) R.drawable.ic_minus else it.iconId), it.name)
            }
            LabeledCheckbox(stringResource(R.string.offline_items), offline, { viewModel.onlyOfflineItems.value = it })
            LabeledCheckbox(stringResource(R.string.only_unbacked_up_items), unBackedUp, { viewModel.onlyUnBackedUpItems.value = it })
            DateItem(stringResource(R.string.start_date), viewModel.enableStartDate, viewModel.startDate, PlayListOptionsViewModel.EditingMode.EditingStart)
            DateItem(stringResource(R.string.end_date), viewModel.enableEndDate, viewModel.endDate, PlayListOptionsViewModel.EditingMode.EditingEnd)

            Heading(stringResource(R.string.other_options))
            LabeledCheckbox(stringResource(R.string.allow_delete), allowDelete, { viewModel.allowDelete.value = it })
            LabeledCheckbox(stringResource(R.string.cloud_test_mode), cloudTestMode, { viewModel.cloudTestMode.value = it })
        }
    }

    @Composable
    private fun Heading(text: String) {
        Text(text, Modifier.padding(top = 10.dp), color = MaterialTheme.colorScheme.primary, fontSize = 22.sp)
    }

    @Composable
    private fun DateItem(label: String, enableFlow: MutableStateFlow<Boolean>, dateFlow: MutableStateFlow<DPDate>, mode: PlayListOptionsViewModel.EditingMode) {
        val enabled by enableFlow.collectAsState()
        val date by dateFlow.collectAsState()
        val editing by viewModel.editingMode.collectAsState()
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            LabeledCheckbox(label, enabled, { enableFlow.value = it })
            OutlinedButton({ viewModel.toggleEditingMode(mode) }, enabled = enabled) { Text(date.toString()) }
        }
        if (enabled && editing == mode) {
            InlineDatePicker(date, {
                dateFlow.value = it
                viewModel.editingMode.value = PlayListOptionsViewModel.EditingMode.None
            })
        }
    }

    companion object {
        suspend fun show(playerViewModel: PlayerActivity.PlayerViewModel, minDate: DPDate, maxDate: DPDate) {
            UtComposeTask.awaitResult("playListOptionsDialog.show") {
                val vm = createViewModel<PlayListOptionsViewModel>().apply { load(playerViewModel, minDate, maxDate) }
                if (showDialog(PlayListOptionsDialog(vm)).status.ok) {
                    vm.save()
                } else {
                    // キャンセルされたら元に戻す
                    playerViewModel.playlist.updateOptions(vm.orgSortOption, vm.orgFilterOption)
                }
            }
        }
    }
}
