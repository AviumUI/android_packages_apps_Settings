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

import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.database.ContentObserver;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.UserHandle;
import android.provider.Settings;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceScreen;

import com.android.settings.Utils;
import com.android.settings.core.BasePreferenceController;
import com.android.settingslib.core.lifecycle.LifecycleObserver;
import com.android.settingslib.core.lifecycle.events.OnStart;
import com.android.settingslib.core.lifecycle.events.OnStop;
import com.android.settingslib.widget.AppSwitchPreference;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Displays installed music apps that are adapted for Status Bar Lyrics, each with an independent
 * toggle backed by {@link Settings.Secure}.
 */
public class LiveLyricsAdaptedAppsPreferenceController extends BasePreferenceController
        implements LifecycleObserver, OnStart, OnStop {

    public static final String DISABLED_PACKAGES_KEY =
            "avium_dynamic_island_lyric_disabled_packages";

    private static final String PREF_KEY_PREFIX = "live_lyrics_app_";
    private static final int DISABLED_ICON_ALPHA = 97; // ~38% Material 3 disabled opacity

    private static final String[] ADAPTED_PACKAGES = new String[] {
        "com.netease.cloudmusic",
        "com.tencent.qqmusic",
        "com.luna.music",
        "com.kugou.android",
        "com.kugou.android.lite",
    };

    private static final ColorMatrixColorFilter DISABLED_ICON_FILTER = createGrayscaleFilter();

    private PreferenceCategory mCategory;
    private Context mPrefContext;
    private List<String> mDisplayedPackages = new ArrayList<>();
    private Boolean mLastMainEnabled = null;

    private final ContentObserver mSettingsObserver =
            new ContentObserver(new Handler(Looper.getMainLooper())) {
                @Override
                public void onChange(boolean selfChange, Uri uri) {
                    refreshApps();
                }
            };

    public LiveLyricsAdaptedAppsPreferenceController(
            @NonNull Context context, @NonNull String preferenceKey) {
        super(context, preferenceKey);
    }

    private static ColorMatrixColorFilter createGrayscaleFilter() {
        final ColorMatrix matrix = new ColorMatrix();
        matrix.setSaturation(0f);
        return new ColorMatrixColorFilter(matrix);
    }

    @Override
    public int getAvailabilityStatus() {
        return AVAILABLE;
    }

    @Override
    public void displayPreference(@NonNull PreferenceScreen screen) {
        super.displayPreference(screen);
        mCategory = screen.findPreference(getPreferenceKey());
        mPrefContext = screen.getContext();
        refreshApps();
    }

    @Override
    public void onStart() {
        final ContentResolver cr = mContext.getContentResolver();
        cr.registerContentObserver(
                Settings.Secure.getUriFor(LiveLyricsMainSwitchPreferenceController.SETTING_KEY),
                false,
                mSettingsObserver);
        cr.registerContentObserver(
                Settings.Secure.getUriFor(DISABLED_PACKAGES_KEY),
                false,
                mSettingsObserver);
        refreshApps();
    }

    @Override
    public void onStop() {
        mContext.getContentResolver().unregisterContentObserver(mSettingsObserver);
    }

    private void refreshApps() {
        if (mCategory == null || mPrefContext == null) {
            return;
        }
        final PackageManager pm = mContext.getPackageManager();
        final List<ApplicationInfo> installed = new ArrayList<>();
        final List<String> installedPkgs = new ArrayList<>();
        for (String pkg : ADAPTED_PACKAGES) {
            try {
                final ApplicationInfo info = pm.getApplicationInfo(pkg, 0);
                installed.add(info);
                installedPkgs.add(pkg);
            } catch (PackageManager.NameNotFoundException ignored) {
                // Only show apps currently installed on this device.
            }
        }

        if (installed.isEmpty()) {
            mCategory.setVisible(false);
            mCategory.removeAll();
            mDisplayedPackages.clear();
            mLastMainEnabled = null;
            return;
        }

        mCategory.setVisible(true);
        final boolean mainEnabled = isMainLyricsEnabled();
        final Set<String> disabledPkgs = readDisabledPackages();
        final boolean enabledStateChanged =
                mLastMainEnabled == null || mLastMainEnabled != mainEnabled;

        if (installedPkgs.equals(mDisplayedPackages)) {
            for (int i = 0; i < installed.size(); i++) {
                final ApplicationInfo appInfo = installed.get(i);
                final String pkg = appInfo.packageName;
                final Preference pref = mCategory.findPreference(PREF_KEY_PREFIX + pkg);
                if (pref instanceof AppSwitchPreference) {
                    final AppSwitchPreference sw = (AppSwitchPreference) pref;
                    sw.setChecked(!disabledPkgs.contains(pkg));
                    sw.setEnabled(mainEnabled);
                    if (enabledStateChanged) {
                        sw.setIcon(buildAppIcon(appInfo, mainEnabled));
                    }
                }
            }
            mLastMainEnabled = mainEnabled;
            return;
        }

        mCategory.removeAll();
        mDisplayedPackages = installedPkgs;
        mLastMainEnabled = mainEnabled;

        for (int i = 0; i < installed.size(); i++) {
            final ApplicationInfo appInfo = installed.get(i);
            final String pkg = appInfo.packageName;

            final AppSwitchPreference pref = new AppSwitchPreference(mPrefContext);
            pref.setKey(PREF_KEY_PREFIX + pkg);
            pref.setOrder(i);
            pref.setPersistent(false);
            pref.setTitle(pm.getApplicationLabel(appInfo));
            pref.setIcon(buildAppIcon(appInfo, mainEnabled));
            pref.setChecked(!disabledPkgs.contains(pkg));
            pref.setEnabled(mainEnabled);
            pref.setOnPreferenceChangeListener(
                    (preference, newValue) -> {
                        setPackageEnabled(pkg, Boolean.TRUE.equals(newValue));
                        return true;
                    });
            mCategory.addPreference(pref);
        }
    }

    private Drawable buildAppIcon(@NonNull ApplicationInfo appInfo, boolean enabled) {
        final Drawable icon = Utils.getBadgedIcon(mContext, appInfo).mutate();
        if (enabled) {
            icon.clearColorFilter();
            icon.setAlpha(255);
        } else {
            icon.setColorFilter(DISABLED_ICON_FILTER);
            icon.setAlpha(DISABLED_ICON_ALPHA);
        }
        return icon;
    }

    private boolean isMainLyricsEnabled() {
        return Settings.Secure.getIntForUser(
                        mContext.getContentResolver(),
                        LiveLyricsMainSwitchPreferenceController.SETTING_KEY,
                        1,
                        UserHandle.myUserId())
                == 1;
    }

    private Set<String> readDisabledPackages() {
        final Set<String> set = new LinkedHashSet<>();
        final String raw =
                Settings.Secure.getStringForUser(
                        mContext.getContentResolver(),
                        DISABLED_PACKAGES_KEY,
                        UserHandle.myUserId());
        if (TextUtils.isEmpty(raw)) {
            return set;
        }
        for (String part : raw.split(",")) {
            final String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                set.add(trimmed);
            }
        }
        return set;
    }

    private void setPackageEnabled(@NonNull String pkg, boolean enabled) {
        final Set<String> disabled = readDisabledPackages();
        if (enabled) {
            disabled.remove(pkg);
        } else {
            disabled.add(pkg);
        }
        Settings.Secure.putStringForUser(
                mContext.getContentResolver(),
                DISABLED_PACKAGES_KEY,
                TextUtils.join(",", disabled),
                UserHandle.myUserId());
    }
}
