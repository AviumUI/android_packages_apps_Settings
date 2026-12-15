/*
 * Copyright (C) 2026 The AviumUI Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.avium.settings.loshalshim;

import android.content.Context;

import com.android.settings.R;
import com.android.settings.core.BasePreferenceController;

import org.avium.loshalshim.powershare.PowerShareManager;

public class LosPowerSharePreferenceController extends BasePreferenceController {
    public LosPowerSharePreferenceController(Context context, String key) {
        super(context, key);
    }

    @Override
    public int getAvailabilityStatus() {
        try {
            return PowerShareManager.getInstance(mContext).isSupported()
                    ? AVAILABLE : UNSUPPORTED_ON_DEVICE;
        } catch (Throwable ignored) {
            return UNSUPPORTED_ON_DEVICE;
        }
    }

    @Override
    public CharSequence getSummary() {
        try {
            PowerShareManager ps = PowerShareManager.getInstance(mContext);
            return ps.isEnabled()
                    ? mContext.getString(R.string.los_powershare_min_battery_title) + ": " + ps.getMinBattery() + "%"
                    : mContext.getString(R.string.los_livedisplay_mode_off);
        } catch (Throwable ignored) {
            return mContext.getString(R.string.los_powershare_summary);
        }
    }
}
