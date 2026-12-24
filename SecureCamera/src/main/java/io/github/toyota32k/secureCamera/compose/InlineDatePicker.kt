package io.github.toyota32k.secureCamera.compose

import androidx.compose.material3.DatePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import io.github.toyota32k.secureCamera.utils.DPDate
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import java.util.Calendar
import java.util.TimeZone

// DatePicker は、日付を UTC の 0 時の時刻で扱う
private val utc = TimeZone.getTimeZone("UTC")

private fun DPDate.toUtcMillis(): Long = Calendar.getInstance(utc).run {
    clear()
    set(year, month, day)
    timeInMillis
}

private fun Long.toDPDate(): DPDate = Calendar.getInstance(utc).run {
    timeInMillis = this@toDPDate
    DPDate(get(Calendar.YEAR), get(Calendar.MONTH), get(Calendar.DAY_OF_MONTH))
}

/** ダイアログの中に埋め込むカレンダー */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InlineDatePicker(date: DPDate, onSelected: (DPDate) -> Unit, modifier: Modifier = Modifier) {
    val state = rememberDatePickerState(initialSelectedDateMillis = (if (date.isValid) date else DPDate.Today).toUtcMillis())
    val currentOnSelected by rememberUpdatedState(onSelected)
    LaunchedEffect(state) {
        snapshotFlow { state.selectedDateMillis }.drop(1).filterNotNull().collect { currentOnSelected(it.toDPDate()) }
    }
    DatePicker(state, modifier, title = null, headline = null, showModeToggle = false)
}
