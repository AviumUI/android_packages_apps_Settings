/*
 * Copyright (C) 2026 The AviumUI Project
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

package com.android.settings.notification;

import android.content.Context;
import android.os.UserHandle;
import android.provider.Settings;

import com.android.settings.R;
import com.android.settings.core.TogglePreferenceController;

/**
 * MainSwitchPreference controller for enabling/disabling the Dynamic Island live notification UI.
 * Enabled by default; when turned off, ongoing activities fall back to the default AOSP status bar
 * chips and heads-up notifications.
 */
public class LiveNotificationsMainSwitchPreferenceController extends TogglePreferenceController {

    public static final String SETTING_KEY = "avium_dynamic_island_enabled";

    public LiveNotificationsMainSwitchPreferenceController(
            Context context, String preferenceKey) {
        super(context, preferenceKey);
    }

    @Override
    public int getAvailabilityStatus() {
        return AVAILABLE;
    }

    @Override
    public boolean isChecked() {
        return isIslandEnabled(mContext);
    }

    @Override
    public boolean setChecked(boolean isChecked) {
        return Settings.Secure.putIntForUser(
                mContext.getContentResolver(),
                SETTING_KEY,
                isChecked ? 1 : 0,
                UserHandle.myUserId());
    }

    @Override
    public int getSliceHighlightMenuRes() {
        return R.string.menu_key_notifications;
    }

    public static boolean isIslandEnabled(Context context) {
        return Settings.Secure.getIntForUser(
                context.getContentResolver(),
                SETTING_KEY,
                1,
                UserHandle.myUserId()) == 1;
    }
}
