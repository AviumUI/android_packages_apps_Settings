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

import android.app.settings.SettingsEnums;
import android.content.ContentResolver;
import android.content.Context;
import android.database.ContentObserver;
import android.hardware.display.DisplayManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Display;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;

import com.android.settings.R;
import com.android.settings.dashboard.DashboardFragment;
import com.android.settings.search.BaseSearchIndexProvider;
import com.android.settingslib.search.SearchIndexable;
import com.android.settingslib.widget.SelectorWithWidgetPreference;

import org.avium.settings.display.RefreshRateHelper.RateOption;
import org.avium.settings.display.RefreshRateHelper.RefreshRateState;

import java.util.ArrayList;
import java.util.List;

/**
 * Expressive Display sub-screen for choosing Dynamic vs Fixed refresh rate and configuring bounds.
 */
@SearchIndexable
public class RefreshRateSettings extends DashboardFragment
        implements SelectorWithWidgetPreference.OnClickListener,
                Preference.OnPreferenceChangeListener {

    private static final String TAG = "RefreshRateSettings";

    private static final String KEY_MODE_CATEGORY = "refresh_rate_mode_category";
    private static final String KEY_MODE_DYNAMIC = "refresh_rate_mode_dynamic";
    private static final String KEY_MODE_FIXED = "refresh_rate_mode_fixed";
    private static final String KEY_DYNAMIC_CATEGORY = "refresh_rate_dynamic_category";
    private static final String KEY_MIN_RATE = "refresh_rate_min";
    private static final String KEY_PEAK_RATE = "refresh_rate_peak";
    private static final String KEY_FIXED_CATEGORY = "refresh_rate_fixed_category";
    private static final String KEY_FIXED_RATE_PREFIX = "refresh_rate_fixed_";

    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final List<Integer> mLastFixedRateValues = new ArrayList<>();

    @Nullable private PreferenceCategory mModeCategory;
    @Nullable private SelectorWithWidgetPreference mDynamicModePref;
    @Nullable private SelectorWithWidgetPreference mFixedModePref;
    @Nullable private PreferenceCategory mDynamicCategory;
    @Nullable private ListPreference mMinRatePref;
    @Nullable private ListPreference mPeakRatePref;
    @Nullable private PreferenceCategory mFixedCategory;
    private boolean mRegistered;

    private final ContentObserver mSettingsObserver =
            new ContentObserver(mHandler) {
                @Override
                public void onChange(boolean selfChange, @Nullable Uri uri) {
                    refreshUi();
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
                        refreshUi();
                    }
                }
            };

    @Override
    protected int getPreferenceScreenResId() {
        return R.xml.avium_refresh_rate_settings;
    }

    @Override
    public int getMetricsCategory() {
        return SettingsEnums.DISPLAY;
    }

    @Override
    protected String getLogTag() {
        return TAG;
    }

    @Override
    public void onCreate(Bundle icicle) {
        super.onCreate(icicle);

        mModeCategory = findPreference(KEY_MODE_CATEGORY);
        mDynamicModePref = findPreference(KEY_MODE_DYNAMIC);
        mFixedModePref = findPreference(KEY_MODE_FIXED);
        mDynamicCategory = findPreference(KEY_DYNAMIC_CATEGORY);
        mMinRatePref = findPreference(KEY_MIN_RATE);
        mPeakRatePref = findPreference(KEY_PEAK_RATE);
        mFixedCategory = findPreference(KEY_FIXED_CATEGORY);

        if (mDynamicModePref != null) {
            mDynamicModePref.setPersistent(false);
            mDynamicModePref.setOnClickListener(this);
        }
        if (mFixedModePref != null) {
            mFixedModePref.setPersistent(false);
            mFixedModePref.setOnClickListener(this);
        }
        if (mMinRatePref != null) {
            mMinRatePref.setPersistent(false);
            mMinRatePref.setOnPreferenceChangeListener(this);
        }
        if (mPeakRatePref != null) {
            mPeakRatePref.setPersistent(false);
            mPeakRatePref.setOnPreferenceChangeListener(this);
        }

        refreshUi();
    }

    @Override
    public void onStart() {
        super.onStart();
        final Context context = getContext();
        if (context != null && !mRegistered) {
            final ContentResolver cr = context.getContentResolver();
            cr.registerContentObserver(
                    Settings.System.getUriFor(Settings.System.MIN_REFRESH_RATE),
                    false,
                    mSettingsObserver);
            cr.registerContentObserver(
                    Settings.System.getUriFor(Settings.System.PEAK_REFRESH_RATE),
                    false,
                    mSettingsObserver);
            final DisplayManager dm = context.getSystemService(DisplayManager.class);
            if (dm != null) {
                dm.registerDisplayListener(mDisplayListener, mHandler);
            }
            mRegistered = true;
        }
        refreshUi();
    }

    @Override
    public void onStop() {
        super.onStop();
        final Context context = getContext();
        if (context != null && mRegistered) {
            context.getContentResolver().unregisterContentObserver(mSettingsObserver);
            final DisplayManager dm = context.getSystemService(DisplayManager.class);
            if (dm != null) {
                dm.unregisterDisplayListener(mDisplayListener);
            }
            mRegistered = false;
        }
    }

    @Override
    public void onRadioButtonClicked(@NonNull SelectorWithWidgetPreference emiter) {
        final Context context = getContext();
        if (context == null) {
            return;
        }
        final String key = emiter.getKey();
        if (KEY_MODE_DYNAMIC.equals(key)) {
            RefreshRateHelper.setDynamicMode(context);
            refreshUi();
        } else if (KEY_MODE_FIXED.equals(key)) {
            RefreshRateHelper.setFixedMode(context);
            refreshUi();
        } else if (key != null && key.startsWith(KEY_FIXED_RATE_PREFIX)) {
            final int hz = parseHzOrInvalid(key.substring(KEY_FIXED_RATE_PREFIX.length()));
            final RateOption option =
                    RefreshRateHelper.findByRoundedHz(
                            RefreshRateHelper.getSupportedRates(context), hz);
            if (option != null) {
                RefreshRateHelper.setFixedRate(context, option);
                refreshUi();
            }
        }
    }

    @Override
    public boolean onPreferenceChange(@NonNull Preference preference, Object newValue) {
        final Context context = getContext();
        if (context == null || newValue == null) {
            return false;
        }
        final int hz = parseHzOrInvalid(String.valueOf(newValue));
        final RateOption option =
                RefreshRateHelper.findByRoundedHz(RefreshRateHelper.getSupportedRates(context), hz);
        if (option == null) {
            return false;
        }

        final String key = preference.getKey();
        if (KEY_MIN_RATE.equals(key)) {
            RefreshRateHelper.setDynamicMinRate(context, option);
            refreshUi();
            return true;
        } else if (KEY_PEAK_RATE.equals(key)) {
            RefreshRateHelper.setDynamicPeakRate(context, option);
            refreshUi();
            return true;
        }
        return false;
    }

    private void refreshUi() {
        final Context context = getContext();
        if (context == null) {
            return;
        }

        final RefreshRateState state = RefreshRateHelper.getState(context);
        if (state == null || state.supportedRates.size() < 2) {
            if (mModeCategory != null) {
                mModeCategory.setVisible(false);
            }
            if (mDynamicCategory != null) {
                mDynamicCategory.setVisible(false);
            }
            if (mFixedCategory != null) {
                mFixedCategory.setVisible(false);
            }
            return;
        }

        if (mModeCategory != null) {
            mModeCategory.setVisible(true);
        }
        if (mDynamicModePref != null) {
            mDynamicModePref.setChecked(!state.isFixedMode);
        }
        if (mFixedModePref != null) {
            mFixedModePref.setChecked(state.isFixedMode);
        }

        final List<RateOption> rates = state.supportedRates;
        final CharSequence[] entries = new CharSequence[rates.size()];
        final CharSequence[] entryValues = new CharSequence[rates.size()];
        for (int i = 0; i < rates.size(); i++) {
            final int hz = rates.get(i).roundedHz;
            entries[i] = RefreshRateHelper.formatHz(context, hz);
            entryValues[i] = String.valueOf(hz);
        }

        if (mDynamicCategory != null) {
            mDynamicCategory.setVisible(!state.isFixedMode);
        }
        if (mMinRatePref != null) {
            mMinRatePref.setEntries(entries);
            mMinRatePref.setEntryValues(entryValues);
            mMinRatePref.setValue(String.valueOf(state.effectiveMin.roundedHz));
            mMinRatePref.setSummary(
                    RefreshRateHelper.formatHz(context, state.effectiveMin.roundedHz));
        }
        if (mPeakRatePref != null) {
            mPeakRatePref.setEntries(entries);
            mPeakRatePref.setEntryValues(entryValues);
            mPeakRatePref.setValue(String.valueOf(state.effectivePeak.roundedHz));
            mPeakRatePref.setSummary(
                    RefreshRateHelper.formatHz(context, state.effectivePeak.roundedHz));
        }

        if (mFixedCategory != null) {
            mFixedCategory.setVisible(state.isFixedMode);
            syncFixedRateOptions(context, rates, state.effectivePeak.roundedHz);
        }
    }

    private void syncFixedRateOptions(
            @NonNull Context context, @NonNull List<RateOption> rates, int selectedHz) {
        if (mFixedCategory == null) {
            return;
        }
        final List<Integer> currentHzList = new ArrayList<>(rates.size());
        for (RateOption option : rates) {
            currentHzList.add(option.roundedHz);
        }

        if (!currentHzList.equals(mLastFixedRateValues)) {
            mFixedCategory.removeAll();
            final Context prefContext = getPrefContext();
            for (RateOption option : rates) {
                final SelectorWithWidgetPreference pref =
                        new SelectorWithWidgetPreference(prefContext);
                pref.setKey(KEY_FIXED_RATE_PREFIX + option.roundedHz);
                pref.setTitle(RefreshRateHelper.formatHz(context, option.roundedHz));
                pref.setPersistent(false);
                pref.setOnClickListener(this);
                mFixedCategory.addPreference(pref);
            }
            mLastFixedRateValues.clear();
            mLastFixedRateValues.addAll(currentHzList);
        }

        for (int i = 0; i < mFixedCategory.getPreferenceCount(); i++) {
            final Preference pref = mFixedCategory.getPreference(i);
            if (pref instanceof SelectorWithWidgetPreference) {
                final String key = pref.getKey();
                final boolean checked =
                        key != null && key.equals(KEY_FIXED_RATE_PREFIX + selectedHz);
                ((SelectorWithWidgetPreference) pref).setChecked(checked);
            }
        }
    }

    private static int parseHzOrInvalid(@Nullable String value) {
        if (value == null) {
            return -1;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    public static final BaseSearchIndexProvider SEARCH_INDEX_DATA_PROVIDER =
            new BaseSearchIndexProvider(R.xml.avium_refresh_rate_settings) {
                @Override
                protected boolean isPageSearchEnabled(Context context) {
                    return RefreshRateHelper.isSupported(context);
                }
            };
}
