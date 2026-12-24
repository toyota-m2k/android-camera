package io.github.toyota32k.secureCamera

import android.app.Application
import android.util.Log
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.unit.dp
import io.github.toyota32k.boodroid.data.ActiveHostTracker
import io.github.toyota32k.compose.dialog.UtComposeDialog
import io.github.toyota32k.compose.dialog.UtComposeDialogConfig
import io.github.toyota32k.compose.dialog.UtComposeTask
import io.github.toyota32k.compose.dialog.UtComposeTaskManager
import io.github.toyota32k.compose.dialog.UtGuardColor
import io.github.toyota32k.logger.UtLog
import io.github.toyota32k.logger.UtLogConfig
import io.github.toyota32k.secureCamera.settings.Settings
import io.github.toyota32k.utils.UtLib

class SCApplication : Application() {
    companion object {
        lateinit var instance:SCApplication
            private set
        val logger = UtLog("SC", null, SCApplication::class.java)
        init {
            UtLogConfig.logLevel = if(BuildConfig.DEBUG) Log.DEBUG else Log.DEBUG
            UtComposeDialogConfig.defaultGuardColorOfCancellableDialog = UtGuardColor.DIM
            // OVERLAY 以外にすると、ダイアログを表示したときにStatusBarが表示されるため、Player/EditorActivityのサイズが変わって、スクロール位置がリセットされてしまう。
            UtComposeDialogConfig.displayMode = UtComposeDialog.DisplayMode.OVERLAY
            UtComposeDialogConfig.dialogMarginOnLandscape = PaddingValues(horizontal = 10.dp, vertical = 5.dp)
            UtComposeDialogConfig.dialogMarginOnPortrait = PaddingValues(horizontal = 5.dp, vertical = 10.dp)
            UtComposeDialogConfig.draggable = true
        }
    }

    init {
        instance = this
    }

    override fun onCreate() {
        super.onCreate()
        Settings.initialize(this)
        UtLib.initialize(this)
        UtComposeTaskManager.application = this

        UtComposeTask.launch("ActiveHostTrackerRootTask") {
            if (Settings.SecureArchive.hasPairedHost) {
                ActiveHostTracker.start()
            }
        }
    }

    override fun onTerminate() {
        ActiveHostTracker.stop()
        super.onTerminate()
    }
}