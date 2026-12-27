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

package org.avium.settings.display;

import android.content.ContentResolver;
import android.content.Context;
import android.database.ContentObserver;
import android.hardware.display.DisplayManager;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Display;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.Preference;
import androidx.preference.PreferenceScreen;

import com.android.settings.core.BasePreferenceController;
import com.android.settingslib.core.lifecycle.LifecycleObserver;
import com.android.settingslib.core.lifecycle.events.OnStart;
import com.android.settingslib.core.lifecycle.events.OnStop;

/**
 * Display settings entry controller for Refresh rate selection & lock.
 *
 * <p>Automatically hides on fixed single-rate displays and observes {@link Settings.System}
 * refresh rate keys plus display mode changes so the summary stays live.
 */
public class RefreshRateEntryController extends BasePreferenceController
        implements LifecycleObserver, OnStart, OnStop {

    private final Handler mHandler = new Handler(Looper.getMainLooper());
    @Nullable private Preference mPreference;
    private boolean mRegistered;

    private final ContentObserver mSettingsObserver =
            new ContentObserver(mHandler) {
                @Override
                public void onChange(boolean selfChange, @Nullable Uri uri) {
                    updatePreferenceUi();
                }
            };

    private final DisplayManager.DisplayListener mDisplayListener =
            new DisplayManager.DisplayListener() {
                @Override
                public void onDisplayAdded(int displayId) {}

                @Override
                public void onDisplayRemoved(int displayId) {}

                @Override
                public void onDisplayChanged(int displayId) {
                    if (displayId == Display.DEFAULT_DISPLAY) {
                        updatePreferenceUi();
                    }
                }
            };

    public RefreshRateEntryController(@NonNull Context context, @NonNull String preferenceKey) {
        super(context, preferenceKey);
    }

    @Override
    public int getAvailabilityStatus() {
        return RefreshRateHelper.isSupported(mContext) ? AVAILABLE : UNSUPPORTED_ON_DEVICE;
    }

    @Override
    public void displayPreference(@NonNull PreferenceScreen screen) {
        super.displayPreference(screen);
        mPreference = screen.findPreference(getPreferenceKey());
    }

    @Override
    public CharSequence getSummary() {
        final RefreshRateHelper.RefreshRateState state = RefreshRateHelper.getState(mContext);
        if (state == null || state.supportedRates.size() < 2) {
            return "";
        }
        return RefreshRateHelper.formatEntrySummary(mContext, state);
    }

    @Override
    public void onStart() {
        if (mRegistered) {
            return;
        }
        final ContentResolver cr = mContext.getContentResolver();
        cr.registerContentObserver(
                Settings.System.getUriFor(Settings.System.MIN_REFRESH_RATE),
                false,
                mSettingsObserver);
        cr.registerContentObserver(
                Settings.System.getUriFor(Settings.System.PEAK_REFRESH_RATE),
                false,
                mSettingsObserver);
        final DisplayManager dm = mContext.getSystemService(DisplayManager.class);
        if (dm != null) {
            dm.registerDisplayListener(mDisplayListener, mHandler);
        }
        mRegistered = true;
        updatePreferenceUi();
    }

    @Override
    public void onStop() {
        if (!mRegistered) {
            return;
        }
        mContext.getContentResolver().unregisterContentObserver(mSettingsObserver);
        final DisplayManager dm = mContext.getSystemService(DisplayManager.class);
        if (dm != null) {
            dm.unregisterDisplayListener(mDisplayListener);
        }
        mRegistered = false;
    }

    private void updatePreferenceUi() {
        if (mPreference == null) {
            return;
        }
        final boolean available = isAvailable();
        mPreference.setVisible(available);
        if (available) {
            refreshSummary(mPreference);
        }
    }
}
