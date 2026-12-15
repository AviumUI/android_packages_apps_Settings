/*
 * Copyright (C) 2026 The AviumUI Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.avium.settings.loshalshim;

import android.app.TimePickerDialog;
import android.app.settings.SettingsEnums;
import android.content.Context;
import android.os.Bundle;
import android.text.format.DateFormat;

import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceScreen;
import androidx.preference.SeekBarPreference;
import androidx.preference.SwitchPreferenceCompat;

import com.android.settings.R;
import com.android.settings.SettingsPreferenceFragment;

import org.avium.loshalshim.health.HealthInterface;

import java.util.Locale;

public class LosChargingControlFragment extends SettingsPreferenceFragment {
    private HealthInterface mHealth;
    private ListPreference mModePref;
    private Preference mStartTimePref;
    private Preference mTargetTimePref;
    private SeekBarPreference mLimitPref;

    @Override
    public int getMetricsCategory() {
        return SettingsEnums.PAGE_UNKNOWN;
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requireActivity().setTitle(R.string.los_charging_control_title);
        final Context ctx = requireContext();
        mHealth = HealthInterface.getInstance(ctx);
        if (mHealth == null || !mHealth.isChargingControlSupported()) {
            finish();
            return;
        }

        PreferenceScreen screen = getPreferenceManager().createPreferenceScreen(ctx);
        setPreferenceScreen(screen);

        SwitchPreferenceCompat enablePref = new SwitchPreferenceCompat(ctx);
        enablePref.setKey("los_cc_enable");
        enablePref.setTitle(R.string.los_charging_control_enable_title);
        enablePref.setChecked(mHealth.getEnabled());
        enablePref.setOnPreferenceChangeListener((p, val) -> {
            boolean en = (Boolean) val;
            mHealth.setEnabled(en);
            updateVisibility(en, mHealth.getMode());
            return true;
        });
        screen.addPreference(enablePref);

        mModePref = new ListPreference(ctx);
        mModePref.setKey("los_cc_mode");
        mModePref.setTitle(R.string.los_charging_control_mode_title);
        mModePref.setEntries(new CharSequence[]{
            getString(R.string.los_charging_control_mode_auto),
            getString(R.string.los_charging_control_mode_custom),
            getString(R.string.los_charging_control_mode_limit),
        });
        mModePref.setEntryValues(new CharSequence[]{
            String.valueOf(HealthInterface.MODE_AUTO),
            String.valueOf(HealthInterface.MODE_MANUAL),
            String.valueOf(HealthInterface.MODE_LIMIT),
        });
        mModePref.setValue(String.valueOf(mHealth.getMode()));
        mModePref.setSummaryProvider(ListPreference.SimpleSummaryProvider.getInstance());
        mModePref.setOnPreferenceChangeListener((p, val) -> {
            int mode = Integer.parseInt(val.toString());
            mHealth.setMode(mode);
            updateVisibility(mHealth.getEnabled(), mode);
            return true;
        });
        screen.addPreference(mModePref);

        mStartTimePref = new Preference(ctx);
        mStartTimePref.setKey("los_cc_start_time");
        mStartTimePref.setTitle(R.string.los_charging_control_start_time_title);
        mStartTimePref.setSummary(formatSecondsOfDay(mHealth.getStartTime()));
        mStartTimePref.setOnPreferenceClickListener(p -> {
            int sec = mHealth.getStartTime();
            new TimePickerDialog(ctx, (view, h, m) -> {
                int s = (h * 3600) + (m * 60);
                mHealth.setStartTime(s);
                p.setSummary(formatSecondsOfDay(s));
            }, sec / 3600, (sec % 3600) / 60, DateFormat.is24HourFormat(ctx)).show();
            return true;
        });
        screen.addPreference(mStartTimePref);

        mTargetTimePref = new Preference(ctx);
        mTargetTimePref.setKey("los_cc_target_time");
        mTargetTimePref.setTitle(R.string.los_charging_control_target_time_title);
        mTargetTimePref.setSummary(formatSecondsOfDay(mHealth.getTargetTime()));
        mTargetTimePref.setOnPreferenceClickListener(p -> {
            int sec = mHealth.getTargetTime();
            new TimePickerDialog(ctx, (view, h, m) -> {
                int s = (h * 3600) + (m * 60);
                mHealth.setTargetTime(s);
                p.setSummary(formatSecondsOfDay(s));
            }, sec / 3600, (sec % 3600) / 60, DateFormat.is24HourFormat(ctx)).show();
            return true;
        });
        screen.addPreference(mTargetTimePref);

        mLimitPref = new SeekBarPreference(ctx);
        mLimitPref.setKey("los_cc_limit");
        mLimitPref.setTitle(R.string.los_charging_control_limit_title);
        mLimitPref.setMin(70);
        mLimitPref.setMax(100);
        int limit = Math.max(70, Math.min(100, mHealth.getLimit()));
        mLimitPref.setValue(limit);
        mLimitPref.setShowSeekBarValue(false);
        mLimitPref.setSummary(limit + "%");
        mLimitPref.setUpdatesContinuously(true);
        mLimitPref.setOnPreferenceChangeListener((p, val) -> {
            int v = (Integer) val;
            p.setSummary(v + "%");
            mHealth.setLimit(v);
            return true;
        });
        screen.addPreference(mLimitPref);

        updateVisibility(mHealth.getEnabled(), mHealth.getMode());
    }

    private void updateVisibility(boolean enabled, int mode) {
        boolean fineGrained = mHealth.allowFineGrainedSettings();
        mModePref.setVisible(fineGrained);
        mModePref.setEnabled(enabled);
        mStartTimePref.setVisible(enabled && fineGrained && mode == HealthInterface.MODE_MANUAL);
        mTargetTimePref.setVisible(enabled && fineGrained && mode == HealthInterface.MODE_MANUAL);
        mLimitPref.setVisible(enabled && (mode == HealthInterface.MODE_LIMIT || !fineGrained));
    }

    private static String formatSecondsOfDay(int sec) {
        int h = (sec / 3600) % 24;
        int m = (sec % 3600) / 60;
        return String.format(Locale.getDefault(), "%02d:%02d", h, m);
    }
}
