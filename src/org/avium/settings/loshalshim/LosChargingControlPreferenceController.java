/*
 * Copyright (C) 2026 The AviumUI Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.avium.settings.loshalshim;

import android.content.Context;

import com.android.settings.R;
import com.android.settings.core.BasePreferenceController;

import org.avium.loshalshim.health.HealthInterface;

public class LosChargingControlPreferenceController extends BasePreferenceController {
    public LosChargingControlPreferenceController(Context context, String key) {
        super(context, key);
    }

    @Override
    public int getAvailabilityStatus() {
        try {
            HealthInterface hi = HealthInterface.getInstance(mContext);
            if (hi != null && hi.isChargingControlSupported()) {
                return AVAILABLE;
            }
        } catch (Throwable ignored) {
        }
        return UNSUPPORTED_ON_DEVICE;
    }

    @Override
    public CharSequence getSummary() {
        try {
            HealthInterface hi = HealthInterface.getInstance(mContext);
            if (hi != null && hi.getEnabled()) {
                int mode = hi.getMode();
                if (mode == HealthInterface.MODE_LIMIT) {
                    return mContext.getString(R.string.los_charging_control_mode_limit)
                            + " (" + hi.getLimit() + "%)";
                } else if (mode == HealthInterface.MODE_MANUAL) {
                    return mContext.getString(R.string.los_charging_control_mode_custom);
                }
                return mContext.getString(R.string.los_charging_control_mode_auto);
            }
            return mContext.getString(R.string.los_livedisplay_mode_off);
        } catch (Throwable ignored) {
            return mContext.getString(R.string.los_charging_control_summary);
        }
    }
}
