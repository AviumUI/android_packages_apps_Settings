/*
 * Copyright (C) 2026 The AviumUI Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.avium.settings.loshalshim;

import android.content.Context;

import com.android.settings.R;
import com.android.settings.core.TogglePreferenceController;

import org.avium.loshalshim.hardware.LineageHardwareManager;

public class LosTouchFeaturePreferenceController extends TogglePreferenceController {
    private final int mFeature;

    public LosTouchFeaturePreferenceController(Context context, String key) {
        super(context, key);
        switch (key) {
            case "los_high_touch_polling_rate":
                mFeature = LineageHardwareManager.FEATURE_HIGH_TOUCH_POLLING_RATE;
                break;
            case "los_high_touch_sensitivity":
                mFeature = LineageHardwareManager.FEATURE_HIGH_TOUCH_SENSITIVITY;
                break;
            case "los_touch_hovering":
                mFeature = LineageHardwareManager.FEATURE_TOUCH_HOVERING;
                break;
            case "los_key_disabler":
                mFeature = LineageHardwareManager.FEATURE_KEY_DISABLE;
                break;
            case "los_key_swapper":
                mFeature = LineageHardwareManager.FEATURE_KEY_SWAP;
                break;
            default:
                mFeature = 0;
                break;
        }
    }

    @Override
    public int getAvailabilityStatus() {
        if (mFeature == 0) return UNSUPPORTED_ON_DEVICE;
        try {
            return LineageHardwareManager.getInstance(mContext).isSupported(mFeature)
                    ? AVAILABLE : UNSUPPORTED_ON_DEVICE;
        } catch (Throwable ignored) {
            return UNSUPPORTED_ON_DEVICE;
        }
    }

    @Override
    public boolean isChecked() {
        if (mFeature == 0) return false;
        try {
            return LineageHardwareManager.getInstance(mContext).get(mFeature);
        } catch (Throwable ignored) {
            return false;
        }
    }

    @Override
    public boolean setChecked(boolean isChecked) {
        if (mFeature == 0) return false;
        try {
            return LineageHardwareManager.getInstance(mContext).set(mFeature, isChecked);
        } catch (Throwable ignored) {
            return false;
        }
    }

    @Override
    public int getSliceHighlightMenuRes() {
        return R.string.menu_key_display;
    }
}
