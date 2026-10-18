/*
 * Copyright (C) 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 */

package com.android.settings.wifi.tether;

import android.content.Context;
import android.provider.Settings;

import androidx.preference.Preference;
import androidx.preference.TwoStatePreference;

/** Controls whether a user-selected hotspot channel is kept across Soft AP restarts. */
public class WifiTetherFixedChannelPreferenceController extends WifiTetherBasePreferenceController {
    public static final String PREF_KEY = "wifi_tether_fixed_channel";
    public static final String SETTING = "wifi_softap_fixed_channel";

    public WifiTetherFixedChannelPreferenceController(Context context) {
        super(context, null);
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
        Settings.Global.putInt(mContext.getContentResolver(), SETTING,
                (Boolean) newValue ? 1 : 0);
        return true;
    }

    private boolean isFixedChannelEnabled() {
        return Settings.Global.getInt(mContext.getContentResolver(), SETTING, 0) != 0;
    }
}
