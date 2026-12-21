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
import com.android.settingslib.widget.IllustrationPreference;

/**
 * Dynamically switches the Live Notifications header illustration between the Avium Dynamic Island
 * animation (when enabled) and the default AOSP status bar live updates animation (when disabled).
 */
public class LiveNotificationsIllustrationPreferenceController extends BasePreferenceController
        implements LifecycleObserver, OnStart, OnStop {

    private IllustrationPreference mPreference;
    private Boolean mLastIslandEnabled;

    private final ContentObserver mObserver =
            new ContentObserver(new Handler(Looper.getMainLooper())) {
                @Override
                public void onChange(boolean selfChange, Uri uri) {
                    updateIllustration();
                }
            };

    public LiveNotificationsIllustrationPreferenceController(
            Context context, String preferenceKey) {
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
        updateIllustration();
    }

    @Override
    public void onStart() {
        mContext.getContentResolver().registerContentObserver(
                Settings.Secure.getUriFor(
                        LiveNotificationsMainSwitchPreferenceController.SETTING_KEY),
                false,
                mObserver,
                UserHandle.myUserId());
        updateIllustration();
    }

    @Override
    public void onStop() {
        mContext.getContentResolver().unregisterContentObserver(mObserver);
    }

    @Override
    public void updateState(Preference preference) {
        super.updateState(preference);
        updateIllustration();
    }

    private void updateIllustration() {
        if (mPreference == null) return;
        final boolean islandEnabled =
                LiveNotificationsMainSwitchPreferenceController.isIslandEnabled(mContext);
        if (mLastIslandEnabled != null && mLastIslandEnabled == islandEnabled) {
            return;
        }
        mLastIslandEnabled = islandEnabled;
        mPreference.setLottieAnimationResId(
                islandEnabled
                        ? R.raw.lottie_live_notifications
                        : R.raw.lottie_live_notifications_default);
    }
}
