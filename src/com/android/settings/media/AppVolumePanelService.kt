/*
 * Copyright (C) 2025-2026 The AviumUI Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.settings.media

import android.app.Dialog
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.hardware.display.DisplayManager
import android.media.AudioManager
import android.os.IBinder
import android.provider.Settings
import android.util.Log
import android.view.ContextThemeWrapper
import android.view.Display
import android.view.LayoutInflater
import android.view.Window
import android.view.WindowManager
import com.android.settings.R

/**
 * Displays the per-app volume bottom sheet as a system overlay [Dialog] window so foreground
 * video and media apps remain resumed and do not pause playback when adjusting per-app volumes.
 */
class AppVolumePanelService : Service() {

    private var dialog: Dialog? = null
    private var sheetController: AppVolumeSheetController? = null
    private var dismissReceiverRegistered = false
    private var currentNightMode: Int = Configuration.UI_MODE_NIGHT_UNDEFINED

    private val dismissReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            sheetController?.dismiss()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        showOrRefreshOverlay()
        return START_NOT_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val nightMode = newConfig.uiMode and Configuration.UI_MODE_NIGHT_MASK
        if (dialog?.isShowing == true && nightMode != currentNightMode) {
            cleanupOverlay()
            showOrRefreshOverlay()
            return
        }
        sheetController?.onConfigurationChanged()
    }

    override fun onDestroy() {
        cleanupOverlay()
        super.onDestroy()
    }

    private fun showOrRefreshOverlay() {
        val existingDialog = dialog
        val existingController = sheetController
        if (existingDialog != null && existingDialog.isShowing && existingController != null) {
            existingController.refresh()
            return
        }

        cleanupOverlay()
        currentNightMode = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK

        val display = getSystemService(DisplayManager::class.java)
            ?.getDisplay(Display.DEFAULT_DISPLAY)
        val windowBaseContext = if (display != null) {
            createWindowContext(
                display,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                /* options = */ null,
            )
        } else {
            this
        }
        val themedContext = ContextThemeWrapper(windowBaseContext, R.style.Theme_AppVolumePanel)
        val rootView = LayoutInflater.from(themedContext)
            .inflate(R.layout.app_volume_panel, null, false)

        val overlayDialog = object : Dialog(themedContext, R.style.Theme_AppVolumePanel) {
            @Suppress("DEPRECATION")
            override fun onBackPressed() {
                sheetController?.dismiss() ?: dismiss()
            }
        }
        overlayDialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        overlayDialog.setContentView(rootView)
        overlayDialog.setCancelable(true)
        overlayDialog.setCanceledOnTouchOutside(true)

        val window = checkNotNull(overlayDialog.window)
        window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        window.setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY)
        window.addFlags(
            WindowManager.LayoutParams.FLAG_DIM_BEHIND or
                WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS
        )
        window.attributes = window.attributes.apply {
            width = WindowManager.LayoutParams.MATCH_PARENT
            height = WindowManager.LayoutParams.MATCH_PARENT
            dimAmount = DIM_AMOUNT
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            title = "AppVolumePanel"
        }
        window.setVolumeControlStream(AudioManager.STREAM_MUSIC)

        val controller = AppVolumeSheetController(
            context = themedContext,
            rootView = rootView,
            window = window,
            onDismissComplete = {
                dismissDialogAndStop()
            },
            onOpenSoundSettings = {
                val settingsIntent = Intent(Settings.ACTION_SOUND_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(settingsIntent)
                sheetController?.dismiss()
            },
        )

        overlayDialog.setOnCancelListener {
            dismissDialogAndStop()
        }
        overlayDialog.setOnDismissListener {
            cleanupOverlay()
            stopSelf()
        }

        dialog = overlayDialog
        sheetController = controller
        registerDismissReceiver()

        // Attach before show() so edge-to-edge flags, adapter, and initial enter animation
        // state are configured before WindowManager adds the decor view.
        controller.attach()
        try {
            overlayDialog.show()
        } catch (e: WindowManager.BadTokenException) {
            Log.w(TAG, "Unable to show app volume overlay", e)
            cleanupOverlay()
            stopSelf()
            return
        }
        window.setLayout(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
        )
        controller.start()
    }

    private fun dismissDialogAndStop() {
        val currentDialog = dialog
        if (currentDialog != null && currentDialog.isShowing) {
            currentDialog.dismiss()
        } else {
            cleanupOverlay()
            stopSelf()
        }
    }

    private fun cleanupOverlay() {
        unregisterDismissReceiver()
        sheetController?.stop()
        sheetController = null
        val currentDialog = dialog
        dialog = null
        if (currentDialog != null && currentDialog.isShowing) {
            currentDialog.setOnDismissListener(null)
            currentDialog.dismiss()
        }
    }

    @Suppress("DEPRECATION")
    private fun registerDismissReceiver() {
        if (dismissReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_CLOSE_SYSTEM_DIALOGS)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        registerReceiver(dismissReceiver, filter, Context.RECEIVER_EXPORTED)
        dismissReceiverRegistered = true
    }

    private fun unregisterDismissReceiver() {
        if (!dismissReceiverRegistered) return
        dismissReceiverRegistered = false
        try {
            unregisterReceiver(dismissReceiver)
        } catch (_: IllegalArgumentException) {
            // Receiver already unregistered.
        }
    }

    companion object {
        private const val TAG = "AppVolumePanelService"
        private const val DIM_AMOUNT = 0.36f
    }
}
