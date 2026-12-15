/*
 * Copyright (C) 2026 The AviumUI Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.avium.settings.loshalshim;

import android.app.settings.SettingsEnums;
import android.content.Context;
import android.os.Bundle;

import androidx.preference.PreferenceScreen;
import androidx.preference.SeekBarPreference;
import androidx.preference.SwitchPreferenceCompat;

import com.android.settings.R;
import com.android.settings.SettingsPreferenceFragment;

import org.avium.loshalshim.powershare.PowerShareManager;

public class LosPowerShareFragment extends SettingsPreferenceFragment {
    @Override
    public int getMetricsCategory() {
        return SettingsEnums.PAGE_UNKNOWN;
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requireActivity().setTitle(R.string.los_powershare_title);
        final Context ctx = requireContext();
        final PowerShareManager ps = PowerShareManager.getInstance(ctx);
        if (!ps.isSupported()) {
            finish();
            return;
        }

        PreferenceScreen screen = getPreferenceManager().createPreferenceScreen(ctx);
        setPreferenceScreen(screen);

        SwitchPreferenceCompat enable = new SwitchPreferenceCompat(ctx);
        enable.setKey("los_ps_enable");
        enable.setTitle(R.string.los_powershare_enable_title);
        enable.setChecked(ps.isEnabled());
        enable.setOnPreferenceChangeListener((p, val) -> {
            ps.setEnabled((Boolean) val);
            return true;
        });
        screen.addPreference(enable);

        SeekBarPreference minBatt = new SeekBarPreference(ctx);
        minBatt.setKey("los_ps_min_batt");
        minBatt.setTitle(R.string.los_powershare_min_battery_title);
        minBatt.setMin(10);
        minBatt.setMax(90);
        int cur = Math.max(10, Math.min(90, ps.getMinBattery()));
        minBatt.setValue(cur);
        minBatt.setShowSeekBarValue(false);
        minBatt.setSummary(cur + "%");
        minBatt.setUpdatesContinuously(true);
        minBatt.setOnPreferenceChangeListener((p, val) -> {
            int v = (Integer) val;
            p.setSummary(v + "%");
            ps.setMinBattery(v);
            return true;
        });
        screen.addPreference(minBatt);
    }
}
