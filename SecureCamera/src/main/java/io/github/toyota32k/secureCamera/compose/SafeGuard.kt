package io.github.toyota32k.secureCamera.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput

/** 認証が済むまで、画面の内容を隠す。下にあるものへの操作も受け付けない。 */
@Composable
fun SafeGuard() {
    Box(Modifier.fillMaxSize().background(Color.White).pointerInput(Unit) { detectTapGestures { } })
}
