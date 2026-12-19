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

import android.content.Intent
import android.content.res.Configuration
import android.media.AudioManager
import android.os.Bundle
import android.provider.Settings
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import com.android.settings.R
import com.android.settingslib.core.lifecycle.HideNonSystemOverlayMixin

/**
 * Fallback Activity host for [Settings.Panel.ACTION_APP_VOLUME] intents launched via startActivity.
 * Normal volume dialog invocations use [AppVolumePanelService] so foreground video apps do not pause.
 */
class AppVolumePanelActivity : AppCompatActivity() {

    private lateinit var sheetController: AppVolumeSheetController
    private var wasStopped = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        volumeControlStream = AudioManager.STREAM_MUSIC
        lifecycle.addObserver(HideNonSystemOverlayMixin(this))

        setContentView(R.layout.app_volume_panel)
        val rootView = findViewById<android.view.View>(R.id.app_volume_root)

        sheetController = AppVolumeSheetController(
            context = this,
            rootView = rootView,
            window = window,
            onDismissComplete = ::finishWithoutTransition,
            onOpenSoundSettings = {
                val intent = Intent(Settings.ACTION_SOUND_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(intent)
                sheetController.dismiss()
            },
        )
        sheetController.attach()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                sheetController.dismiss()
            }
        })
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (wasStopped) {
            wasStopped = false
            sheetController.resetSession()
        }
        sheetController.refresh()
    }

    override fun onStart() {
        super.onStart()
        if (wasStopped) {
            wasStopped = false
            sheetController.resetSession()
        }
        sheetController.start()
    }

    override fun onStop() {
        super.onStop()
        wasStopped = true
        sheetController.stop()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        sheetController.onConfigurationChanged()
    }

    @Suppress("DEPRECATION")
    private fun finishWithoutTransition() {
        finish()
        overridePendingTransition(0, 0)
    }
}
