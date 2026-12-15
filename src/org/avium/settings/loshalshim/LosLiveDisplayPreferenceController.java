/*
 * Copyright (C) 2026 The AviumUI Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.avium.settings.loshalshim;

import android.content.Context;

import com.android.settings.R;
import com.android.settings.core.BasePreferenceController;

import org.avium.loshalshim.hardware.LiveDisplayConfig;
import org.avium.loshalshim.hardware.LiveDisplayManager;

public class LosLiveDisplayPreferenceController extends BasePreferenceController {
    public LosLiveDisplayPreferenceController(Context context, String key) {
        super(context, key);
    }

    @Override
    public int getAvailabilityStatus() {
        try {
            LiveDisplayConfig config = LiveDisplayManager.getInstance(mContext).getConfig();
            if (config != null && config.isAvailable()) {
                return AVAILABLE;
            }
        } catch (Throwable ignored) {
        }
        return UNSUPPORTED_ON_DEVICE;
    }

    @Override
    public CharSequence getSummary() {
        try {
            int mode = LiveDisplayManager.getInstance(mContext).getMode();
            switch (mode) {
                case LiveDisplayManager.MODE_AUTO:
                    return mContext.getString(R.string.los_livedisplay_mode_auto);
                case LiveDisplayManager.MODE_DAY:
                    return mContext.getString(R.string.los_livedisplay_mode_day);
                case LiveDisplayManager.MODE_NIGHT:
                    return mContext.getString(R.string.los_livedisplay_mode_night);
                case LiveDisplayManager.MODE_OUTDOOR:
                    return mContext.getString(R.string.los_livedisplay_mode_outdoor);
                default:
                    return mContext.getString(R.string.los_livedisplay_mode_off);
            }
        } catch (Throwable ignored) {
            return mContext.getString(R.string.los_livedisplay_summary);
        }
    }
}
