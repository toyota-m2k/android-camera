package io.github.toyota32k.secureCamera.compose

import androidx.annotation.DrawableRes
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MultiChoiceSegmentedButtonRow
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** ラベル付きチェックボックス（ラベルをタップしても切り替わる） */
@Composable
fun LabeledCheckbox(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Row(
        modifier.toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = onCheckedChange).heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled, modifier = Modifier.padding(horizontal = 8.dp))
        Text(label, Modifier.padding(end = 8.dp))
    }
}

/** ラベル付きラジオボタン（ラベルをタップしても選択される） */
@Composable
fun LabeledRadioButton(label: String, selected: Boolean, onSelect: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Row(
        modifier.selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onSelect).heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled, modifier = Modifier.padding(horizontal = 8.dp))
        Text(label, Modifier.padding(end = 8.dp))
    }
}

/** ラベル付きスイッチ（右端にスイッチ） */
@Composable
fun LabeledSwitch(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onCheckedChange).heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** 一覧から 1 つ選ぶドロップダウン */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> DropdownField(hint: String, items: List<T>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier, label: (T) -> String) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded, onExpandedChange = { expanded = it }, modifier = modifier) {
        TextField(
            value = label(selected),
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(hint) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
        )
        ExposedDropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            items.forEach { item ->
                DropdownMenuItem(
                    text = { Text(label(item)) },
                    onClick = {
                        expanded = false
                        onSelect(item)
                    },
                )
            }
        }
    }
}

private val togglePadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)

/** 横に並んだボタンから 1 つを選ぶ */
@Composable
fun <T> ToggleGroup(items: List<T>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable (T) -> Unit) {
    SingleChoiceSegmentedButtonRow(modifier) {
        items.forEachIndexed { index, item ->
            SegmentedButton(
                selected = item == selected,
                onClick = { onSelect(item) },
                shape = SegmentedButtonDefaults.itemShape(index, items.size),
                enabled = enabled,
                contentPadding = togglePadding,
                icon = {},
            ) { content(item) }
        }
    }
}

/** 横に並んだボタンから 0 個以上を選ぶ */
@Composable
fun <T> MultiToggleGroup(items: List<T>, selected: Collection<T>, onChange: (List<T>) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable (T) -> Unit) {
    MultiChoiceSegmentedButtonRow(modifier) {
        items.forEachIndexed { index, item ->
            SegmentedButton(
                checked = item in selected,
                onCheckedChange = { checked -> onChange(items.filter { if (it == item) checked else it in selected }) },
                shape = SegmentedButtonDefaults.itemShape(index, items.size),
                enabled = enabled,
                contentPadding = togglePadding,
                icon = {},
            ) { content(item) }
        }
    }
}

/**
 * 押している間、繰り返し onClick を呼ぶアイコンボタン（＋ / − 用）
 */
@Composable
fun RepeatIconButton(@DrawableRes icon: Int, contentDescription: String?, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val currentOnClick by rememberUpdatedState(onClick)
    var pressed by remember { mutableStateOf(false) }
    // 長押しで繰り返した後に指を離したときは、クリックとして数えない
    var repeated by remember { mutableStateOf(false) }
    LaunchedEffect(pressed, enabled) {
        if (pressed && enabled) {
            repeated = false
            delay(500)
            repeated = true
            while (true) {
                currentOnClick()
                delay(200)
            }
        }
    }
    OutlinedIconButton(
        onClick = { if (repeated) repeated = false else currentOnClick() },
        modifier = modifier.size(40.dp).pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                pressed = true
                try {
                    waitForUpOrCancellation(PointerEventPass.Final)
                } finally {
                    pressed = false
                }
            }
        },
        enabled = enabled,
    ) {
        Icon(painterResource(icon), contentDescription)
    }
}
