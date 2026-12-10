/*
 * Copyright (C) 2025 AviumOS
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

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.provider.Settings
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.preference.Preference
import androidx.preference.PreferenceScreen
import com.android.settings.R
import com.android.settings.core.TogglePreferenceController

class AppVolumeDefaultExpandedPreferenceController(
    context: Context,
    key: String,
) : TogglePreferenceController(context, key),
    DefaultLifecycleObserver {

    private var preference: Preference? = null
    private var isObserverRegistered = false

    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            refreshPreference()
        }
    }

    override fun getAvailabilityStatus(): Int {
        val cr = mContext.contentResolver
        val showAppVolume = Settings.System.getIntForUser(
            cr,
            Settings.System.SHOW_APP_VOLUME,
            0,
            UserHandle.USER_CURRENT,
        ) == 1
        val uiStyle = Settings.System.getIntForUser(
            cr,
            Settings.System.APP_VOLUME_UI_STYLE,
            AppVolumeUiStylePreferenceController.STYLE_BOTTOM_SHEET,
            UserHandle.USER_CURRENT,
        )
        return if (showAppVolume && uiStyle == AppVolumeUiStylePreferenceController.STYLE_INLINE_EXPAND) {
            AVAILABLE
        } else {
            CONDITIONALLY_UNAVAILABLE
        }
    }

    override fun displayPreference(screen: PreferenceScreen) {
        super.displayPreference(screen)
        preference = screen.findPreference<Preference>(preferenceKey)?.apply {
            onPreferenceChangeListener = this@AppVolumeDefaultExpandedPreferenceController
        }
        refreshPreference()
    }

    override fun isChecked(): Boolean =
        Settings.System.getIntForUser(
            mContext.contentResolver,
            Settings.System.APP_VOLUME_DEFAULT_EXPANDED,
            0,
            UserHandle.USER_CURRENT,
        ) == 1

    override fun setChecked(isChecked: Boolean): Boolean =
        Settings.System.putIntForUser(
            mContext.contentResolver,
            Settings.System.APP_VOLUME_DEFAULT_EXPANDED,
            if (isChecked) 1 else 0,
            UserHandle.USER_CURRENT,
        )

    override fun getSliceHighlightMenuRes(): Int = R.string.menu_key_sound

    override fun onResume(owner: LifecycleOwner) {
        if (!isObserverRegistered) {
            val cr = mContext.contentResolver
            cr.registerContentObserver(
                Settings.System.getUriFor(Settings.System.SHOW_APP_VOLUME),
                false,
                observer,
                UserHandle.USER_CURRENT,
            )
            cr.registerContentObserver(
                Settings.System.getUriFor(Settings.System.APP_VOLUME_UI_STYLE),
                false,
                observer,
                UserHandle.USER_CURRENT,
            )
            cr.registerContentObserver(
                Settings.System.getUriFor(Settings.System.APP_VOLUME_DEFAULT_EXPANDED),
                false,
                observer,
                UserHandle.USER_CURRENT,
            )
            isObserverRegistered = true
        }
        refreshPreference()
    }

    override fun onPause(owner: LifecycleOwner) {
        if (isObserverRegistered) {
            mContext.contentResolver.unregisterContentObserver(observer)
            isObserverRegistered = false
        }
    }

    private fun refreshPreference() {
        val pref = preference ?: return
        val available = isAvailable
        pref.isVisible = available
        if (available) {
            updateState(pref)
        }
    }
}
