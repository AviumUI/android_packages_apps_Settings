/*
 * Copyright (C) 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 */

package com.android.settings.wifi.tether;

import android.content.Context;
import android.provider.Settings;

import androidx.preference.Preference;
import androidx.preference.PreferenceScreen;
import androidx.preference.SwitchPreferenceCompat;
import com.android.settings.R;
import androidx.preference.TwoStatePreference;

/** Controls whether a user-selected hotspot channel is kept across Soft AP restarts. */
public class WifiTetherFixedChannelPreferenceController extends WifiTetherBasePreferenceController {
    public static final String PREF_KEY = "wifi_tether_fixed_channel";
    public static final String SETTING = "wifi_softap_fixed_channel";

    public WifiTetherFixedChannelPreferenceController(Context context) {
        super(context, null);
    }

    @Override
    public boolean isAvailable() {
        // The preference is a user control and must remain visible even when an overlay
        // temporarily reports no tetherable interface. The framework validates the channel when
        // SoftApConfiguration is applied.
        return true;
    }

    @Override
    public void displayPreference(PreferenceScreen screen) {
        // Product XML overlays can omit the new preference entirely. Materialize the control
        // in the active screen, so visibility does not depend on an overlay's XML version.
        if (screen.findPreference(PREF_KEY) == null) {
            SwitchPreferenceCompat preference = new SwitchPreferenceCompat(screen.getContext());
            preference.setKey(PREF_KEY);
            preference.setTitle(R.string.wifi_tether_fixed_channel_title);
            preference.setSummary(R.string.wifi_tether_fixed_channel_summary);
            preference.setPersistent(false);
            screen.addPreference(preference);
        }
        super.displayPreference(screen);
    }

    @Override
    public String getPreferenceKey() {
        return PREF_KEY;
    }

    @Override
    public void updateDisplay() {
        if (mPreference instanceof TwoStatePreference) {
            ((TwoStatePreference) mPreference).setChecked(isFixedChannelEnabled());
        }
    }

    @Override
    public boolean onPreferenceChange(Preference preference, Object newValue) {
        return Settings.Global.putInt(mContext.getContentResolver(), SETTING,
                (Boolean) newValue ? 1 : 0);
    }

    private boolean isFixedChannelEnabled() {
        return Settings.Global.getInt(mContext.getContentResolver(), SETTING, 0) != 0;
    }
}
