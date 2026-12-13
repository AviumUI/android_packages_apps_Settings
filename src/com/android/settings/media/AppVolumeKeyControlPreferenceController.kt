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
import androidx.preference.DropDownPreference
import androidx.preference.Preference
import androidx.preference.PreferenceScreen
import com.android.settings.core.BasePreferenceController

class AppVolumeKeyControlPreferenceController(
    context: Context,
    key: String,
) : BasePreferenceController(context, key),
    Preference.OnPreferenceChangeListener,
    DefaultLifecycleObserver {

    private var preference: DropDownPreference? = null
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
        preference = screen.findPreference<DropDownPreference>(preferenceKey)?.apply {
            onPreferenceChangeListener = this@AppVolumeKeyControlPreferenceController
        }
        refreshPreference()
    }

    override fun updateState(preference: Preference) {
        super.updateState(preference)
        val dropDownPref = preference as? DropDownPreference ?: return
        val mode = Settings.System.getIntForUser(
            mContext.contentResolver,
            Settings.System.APP_VOLUME_KEY_CONTROL_ACTIVE_APP,
            0,
            UserHandle.USER_CURRENT,
        )
        dropDownPref.value = mode.toString()
    }

    override fun onPreferenceChange(preference: Preference, newValue: Any?): Boolean {
        val parsed = (newValue as? String)?.toIntOrNull() ?: return false
        Settings.System.putIntForUser(
            mContext.contentResolver,
            Settings.System.APP_VOLUME_KEY_CONTROL_ACTIVE_APP,
            parsed,
            UserHandle.USER_CURRENT,
        )
        (preference as? DropDownPreference)?.value = parsed.toString()
        return true
    }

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
                Settings.System.getUriFor(Settings.System.APP_VOLUME_KEY_CONTROL_ACTIVE_APP),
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
