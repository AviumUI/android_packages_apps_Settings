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
import android.database.ContentObserver;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.UserHandle;
import android.provider.Settings;

import androidx.preference.Preference;
import androidx.preference.PreferenceScreen;

import com.android.settings.R;
import com.android.settings.core.BasePreferenceController;
import com.android.settingslib.core.lifecycle.LifecycleObserver;
import com.android.settingslib.core.lifecycle.events.OnStart;
import com.android.settingslib.core.lifecycle.events.OnStop;

/**
 * Entry controller inside LiveNotificationsSettings showing current Status Bar Lyrics state and
 * tracking the Live Notification Island main switch.
 */
public class LiveLyricsEntryPreferenceController extends BasePreferenceController
        implements LifecycleObserver, OnStart, OnStop {

    private Preference mPreference;

    private final ContentObserver mObserver =
            new ContentObserver(new Handler(Looper.getMainLooper())) {
                @Override
                public void onChange(boolean selfChange, Uri uri) {
                    if (mPreference != null) {
                        updateState(mPreference);
                    }
                }
            };

    public LiveLyricsEntryPreferenceController(Context context, String preferenceKey) {
        super(context, preferenceKey);
    }

    @Override
    public int getAvailabilityStatus() {
        return AVAILABLE;
    }

    @Override
    public void displayPreference(PreferenceScreen screen) {
        super.displayPreference(screen);
        mPreference = screen.findPreference(getPreferenceKey());
    }

    @Override
    public void onStart() {
        final var cr = mContext.getContentResolver();
        cr.registerContentObserver(
                Settings.Secure.getUriFor(LiveNotificationsMainSwitchPreferenceController.SETTING_KEY),
                false,
                mObserver,
                UserHandle.myUserId());
        cr.registerContentObserver(
                Settings.Secure.getUriFor(LiveLyricsMainSwitchPreferenceController.SETTING_KEY),
                false,
                mObserver,
                UserHandle.myUserId());
        if (mPreference != null) {
            updateState(mPreference);
        }
    }

    @Override
    public void onStop() {
        mContext.getContentResolver().unregisterContentObserver(mObserver);
    }

    @Override
    public void updateState(Preference preference) {
        super.updateState(preference);
        final boolean islandEnabled =
                LiveNotificationsMainSwitchPreferenceController.isIslandEnabled(mContext);
        preference.setEnabled(islandEnabled);
        preference.setSummary(getSummary());
    }

    @Override
    public CharSequence getSummary() {
        if (!LiveNotificationsMainSwitchPreferenceController.isIslandEnabled(mContext)) {
            return mContext.getText(R.string.live_lyrics_summary_off);
        }
        final boolean enabled = Settings.Secure.getIntForUser(
                mContext.getContentResolver(),
                LiveLyricsMainSwitchPreferenceController.SETTING_KEY,
                1,
                UserHandle.myUserId()) == 1;
        return mContext.getText(
                enabled ? R.string.live_lyrics_summary_on : R.string.live_lyrics_summary_off);
    }
}
