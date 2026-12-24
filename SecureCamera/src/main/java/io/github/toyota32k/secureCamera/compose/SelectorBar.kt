package io.github.toyota32k.secureCamera.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import io.github.toyota32k.secureCamera.R

/** 現在の選択内容（スロット名、ホスト名）と、それを変更するボタン */
@Composable
fun SelectorBar(
    text: String,
    buttonDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    textModifier: Modifier = Modifier,
    fontSize: TextUnit = TextUnit.Unspecified,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier.clip(RoundedCornerShape(8.dp)).background(colors.tertiary).padding(horizontal = 15.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, textModifier.padding(end = 10.dp), color = colors.onTertiary, fontSize = fontSize)
        FilledIconButton(
            onClick, Modifier.size(32.dp), enabled = enabled,
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = colors.tertiaryContainer, contentColor = colors.onTertiaryContainer),
        ) {
            Icon(painterResource(R.drawable.ic_setting), buttonDescription, Modifier.size(20.dp))
        }
    }
}
