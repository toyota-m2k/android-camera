package io.github.toyota32k.secureCamera.utils

import androidx.annotation.StringRes
import io.github.toyota32k.compose.dialog.UtComposeTask
import io.github.toyota32k.secureCamera.SCApplication
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * タスクを実行して結果を返す。
 * 例外が発生したとき（同じ名前のタスクが実行中のときを含む）は、ログに出して defaultValue を返す。
 */
suspend fun <T> awaitTaskCatching(name: String, defaultValue: T, allowSequential: Boolean = false, block: suspend UtComposeTask.() -> T): T {
    return try {
        UtComposeTask.awaitResult(name, allowSequential, block)
    } catch (e: Throwable) {
        currentCoroutineContext().ensureActive()    // 呼び出し元のキャンセルは握りつぶさない
        SCApplication.logger.error(e)
        defaultValue
    }
}

/** 画面のないところ（ViewModel やタスクの中など）で文字列リソースを取り出す */
fun appString(@StringRes id: Int, vararg args: Any): String = SCApplication.instance.getString(id, *args)
